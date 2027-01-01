package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.tutor.LlmClient.LlmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Shares one free Gemini key between all students (app.ai.free-tier.*, off with a paid key).
 *
 * <ul>
 *   <li>Every request is counted per model and day (database) and per minute (memory, so this
 *       assumes one server). Short bursts wait for a free slot; beyond the limits nothing is sent.
 *   <li>Each student may use a fair share of the day, which shrinks when more students are active.
 *   <li>Google does not publish its free limits. If it answers 429 earlier than configured, the
 *       model is paused for 1 minute, then 2, 4… up to an hour, instead of being hammered.
 * </ul>
 */
@Component
public class GeminiQuota {
  private static final Logger log = LoggerFactory.getLogger(GeminiQuota.class);
  /** Google resets daily quotas at midnight Pacific time. */
  static final ZoneId PROVIDER_ZONE = ZoneId.of("America/Los_Angeles");
  static final int MIN_SHARE = 3;
  /** The share is never computed for fewer students than this, so a quiet morning is not drained. */
  static final int MIN_STUDENTS = 15;
  private static final long MINUTE = 60_000;

  /** Nothing was sent: the shared limit is used up, for today ({@code dayFull}) or for the moment. */
  public static class QuotaExhausted extends LlmException {
    private final boolean dayFull;

    QuotaExhausted(String message, boolean dayFull) {
      super(message, true, null); // retryable: another model may still have room
      this.dayFull = dayFull;
    }

    public boolean dayFull() {
      return dayFull;
    }
  }

  private static final class Window {
    final Deque<Long> slots = new ArrayDeque<>();
    long blockedUntil;
    long pause = MINUTE;
  }

  private final AiProperties.FreeTier cfg;
  private final String mainModel;
  private final String lightModel;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final Clock clock;
  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

  @Autowired
  public GeminiQuota(AiProperties props, JdbcTemplate jdbc, PlatformTransactionManager txManager, Clock clock) {
    this.cfg = props.freeTier();
    this.mainModel = props.gemini().model();
    this.lightModel = props.gemini().lightModel();
    this.jdbc = jdbc;
    this.tx = new TransactionTemplate(txManager);
    this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  private GeminiQuota() {
    this.cfg = new AiProperties.FreeTier(false, 1, 1, 1, 1, Duration.ZERO);
    this.mainModel = "";
    this.lightModel = "";
    this.jdbc = null;
    this.tx = null;
    this.clock = Clock.systemUTC();
  }

  /** No shared limit (unit tests). */
  public static GeminiQuota unlimited() {
    return new GeminiQuota();
  }

  public boolean enabled() {
    return cfg.enabled();
  }

  private boolean regular(String model) {
    return model.equals(mainModel) || model.equals(lightModel);
  }

  int perDay(String model) {
    return regular(model) ? cfg.requestsPerDay() : cfg.strongRequestsPerDay();
  }

  // ------------------------------------------------------------------ every request ----

  /**
   * Takes one request from the shared allowance, waiting for a slot of the minute when allowed.
   *
   * @throws QuotaExhausted when there is no room; the caller must not contact the provider
   */
  public void acquire(String model, boolean mayWait) {
    if (!cfg.enabled()) return;
    // A caller's transaction holds a database connection: never sleep while keeping one.
    boolean wait = mayWait && !TransactionSynchronizationManager.isActualTransactionActive();
    long sleep = takeSlot(model, wait ? cfg.maxWait().toMillis() : 0);
    Integer used = tx.execute(s -> jdbc.query(
            """
            insert into ai_provider_daily (day, model, requests) values (?, ?, 1)
            on conflict (day, model) do update set requests = ai_provider_daily.requests + 1
              where ai_provider_daily.requests < ?
            returning requests
            """,
            (rs, i) -> rs.getInt(1), providerDay(), model, perDay(model))
        .stream().findFirst().orElse(null));
    if (used == null) throw new QuotaExhausted("Free daily allowance used up for " + model, true);
    if (sleep > 0) {
      try {
        Thread.sleep(sleep);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new LlmException("Interrupted", false, e);
      }
    }
  }

  /** Reserves the next slot of the rolling minute; returns how long to wait for it. */
  private long takeSlot(String model, long maxWait) {
    int perMinute = regular(model) ? cfg.requestsPerMinute() : cfg.strongRequestsPerMinute();
    Window w = windows.computeIfAbsent(model, m -> new Window());
    synchronized (w) {
      long now = clock.millis();
      if (now < w.blockedUntil) throw new QuotaExhausted("Provider asked to slow down: " + model, false);
      while (!w.slots.isEmpty() && w.slots.peekFirst() <= now - MINUTE) w.slots.removeFirst();
      long at = now;
      if (w.slots.size() >= perMinute) {
        Long[] s = w.slots.toArray(Long[]::new);
        at = Math.max(now, s[s.length - perMinute] + MINUTE);
      }
      if (at - now > maxWait) throw new QuotaExhausted("Free per-minute allowance used up for " + model, false);
      w.slots.addLast(at);
      return at - now;
    }
  }

  /** The provider answered 429 although we counted room: pause this model, longer each time. */
  public void throttled(String model) {
    if (!cfg.enabled()) return;
    Window w = windows.computeIfAbsent(model, m -> new Window());
    synchronized (w) {
      long now = clock.millis();
      if (now < w.blockedUntil) return; // parallel requests report the same event once
      w.blockedUntil = now + w.pause;
      log.warn("Gemini refused {} (429); pausing it for {} min", model, w.pause / MINUTE);
      w.pause = Math.min(w.pause * 2, 60 * MINUTE);
    }
  }

  public void succeeded(String model) {
    Window w = windows.get(model);
    if (w == null) return;
    synchronized (w) {
      w.pause = MINUTE;
    }
  }

  // ------------------------------------------------------------------ fair share -------

  /** What a student can still ask today; {@code dayFull} when the whole school has used the day. */
  public record Share(int left, boolean dayFull) {}

  /**
   * @param light short-answer grading, which runs on its own model and allowance
   * @param day the school day (Africa/Tunis) used by the per-student counters
   */
  public Share share(UUID userId, LocalDate day, boolean light) {
    if (!cfg.enabled()) return new Share(Integer.MAX_VALUE, false);
    String source = light
        ? "select user_id, usage_date, requests n from ai_usage_daily where usage_date >= ? and feature = 'GRADING' and requests > 0"
        : """
          select user_id, usage_date, requests n from ai_usage_daily where usage_date >= ? and feature <> 'GRADING' and requests > 0
          union all
          select user_id, usage_date, messages from tutor_usage_daily where usage_date >= ? and messages > 0
          """;
    LocalDate week = day.minusDays(6);
    Object[] args = light ? new Object[] {week, userId, day} : new Object[] {week, week, userId, day};
    // Busiest day of the last week = how many students to keep room for today.
    int[] r = jdbc.queryForObject(
        "with u as (" + source + ") select"
            + " coalesce((select sum(n) from u where user_id = ? and usage_date = ?), 0),"
            + " coalesce((select max(c) from (select count(distinct user_id) c from u group by usage_date) d), 0)",
        (rs, i) -> new int[] {rs.getInt(1), rs.getInt(2)}, args);
    String model = light ? lightModel : mainModel;
    int dayLeft = Math.max(0, perDay(model) - usedToday(model));
    int share = Math.max(MIN_SHARE, perDay(model) * 9 / 10 / Math.max(MIN_STUDENTS, r[1]));
    return new Share(Math.min(dayLeft, Math.max(0, share - r[0])), dayLeft == 0);
  }

  private int usedToday(String model) {
    return jdbc.query("select requests from ai_provider_daily where day = ? and model = ?",
        (rs, i) -> rs.getInt(1), providerDay(), model).stream().findFirst().orElse(0);
  }

  public record ModelUsage(String model, int used, int limit) {}

  /** Today's shared allowance per model, for the admin page. Empty with a paid key. */
  public List<ModelUsage> today() {
    if (!cfg.enabled()) return List.of();
    List<ModelUsage> rows = new java.util.ArrayList<>(jdbc.query(
        "select model, requests from ai_provider_daily where day = ? order by model",
        (rs, i) -> new ModelUsage(rs.getString(1), rs.getInt(2), perDay(rs.getString(1))), providerDay()));
    for (String m : List.of(mainModel, lightModel)) {
      if (rows.stream().noneMatch(r -> r.model().equals(m))) rows.add(new ModelUsage(m, 0, perDay(m)));
    }
    return rows;
  }

  private LocalDate providerDay() {
    return LocalDate.ofInstant(Instant.now(clock), PROVIDER_ZONE);
  }
}

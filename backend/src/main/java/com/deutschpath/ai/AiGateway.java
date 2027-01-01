package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.tutor.LlmClient.LlmException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The single entry point for structured AI calls. In order:
 *
 * <ol>
 *   <li>availability (503 AI_UNAVAILABLE),
 *   <li>platform monthly budget, the student's daily tokens, the feature's daily quota (429),
 *   <li>the provider call, outside any database transaction,
 *   <li>JSON validation; one retry if the output is invalid,
 *   <li>token accounting (also for failed validations: the tokens were billed).
 * </ol>
 *
 * A failed call gives the reserved request back, so students never lose quota to an outage.
 */
@Service
public class AiGateway {
  private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
  public static final ZoneId ZONE = ZoneId.of("Africa/Tunis");

  private final StructuredAi ai;
  private final AiUsageRepository usage;
  private final AiProperties props;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final TransactionTemplate tx;
  private final Clock clock;
  private final com.deutschpath.billing.BillingService billing;
  private final GeminiQuota quota;

  public AiGateway(
      StructuredAi ai,
      AiUsageRepository usage,
      AiProperties props,
      JdbcTemplate jdbc,
      ObjectMapper json,
      PlatformTransactionManager txManager,
      Clock clock,
      com.deutschpath.billing.BillingService billing,
      GeminiQuota quota) {
    this.quota = quota;
    this.billing = billing;
    this.ai = ai;
    this.usage = usage;
    this.props = props;
    this.jdbc = jdbc;
    this.json = json;
    // Own transaction: quota bookkeeping commits even when called from a caller's transaction.
    this.tx = new TransactionTemplate(txManager);
    this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /** Thrown by validators when the model's JSON does not satisfy the feature's rules. */
  public static class InvalidOutput extends RuntimeException {
    public InvalidOutput(String message) {
      super(message);
    }
  }

  public record Outcome<T>(T value, String provider, String model, long inputTokens, long outputTokens) {}

  public boolean available() {
    return props.enabled() && ai.available();
  }

  /**
   * @param audioSeconds seconds of recorded audio in the request (0 for text), checked against the
   *     daily speaking allowance
   * @param validator maps the JSON to the feature's value; throws {@link InvalidOutput} if invalid
   */
  public <T> Outcome<T> call(
      UUID userId, AiFeature feature, StructuredAi.Request request, int audioSeconds, Function<JsonNode, T> validator) {
    if (!available()) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", "AI features are not available on this server.");
    }
    billing.requireAccess(userId);
    LocalDate day = today();
    reserve(userId, day, feature, audioSeconds);

    long in = 0;
    long out = 0;
    String model = ai.model(request.tier());
    try {
      for (int attempt = 0; ; attempt++) {
        StructuredAi.Result r = ai.generate(request);
        in += r.inputTokens();
        out += r.outputTokens();
        model = r.model();
        try {
          if (r.json() == null) throw new InvalidOutput(r.truncated() ? "truncated output" : "not JSON");
          T value = validator.apply(r.json());
          record(userId, day, feature, in, out);
          return new Outcome<>(value, r.provider(), model, in, out);
        } catch (InvalidOutput | IllegalArgumentException e) {
          log.warn("AI {} output rejected (attempt {}): {}", feature, attempt + 1, e.getMessage());
          if (attempt >= 1) throw new InvalidOutput(e.getMessage());
        }
      }
    } catch (InvalidOutput e) {
      record(userId, day, feature, in, out);
      release(userId, day, feature, audioSeconds);
      throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_INVALID_OUTPUT", "The AI answer could not be used. Please try again.");
    } catch (LlmException e) {
      record(userId, day, feature, in, out);
      release(userId, day, feature, audioSeconds);
      log.warn("AI {} call failed: {}", feature, e.getMessage());
      if (e instanceof GeminiQuota.QuotaExhausted q && q.dayFull()) throw dayFull();
      throw new ApiException(
          e.retryable() ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY,
          "AI_FAILED", "The AI could not answer right now. Please try again later.");
    }
  }

  // ------------------------------------------------------------------ quotas -----------

  private void reserve(UUID userId, LocalDate day, AiFeature feature, int audioSeconds) {
    AiProperties.Limits l = props.limits();
    if (usage.platformTokensSince(day.withDayOfMonth(1)) >= l.monthlyTokenBudget()) {
      log.warn("Monthly AI token budget reached; AI features paused until next month");
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_BUDGET_EXHAUSTED", "AI features have reached this month's limit.");
    }
    if (usage.tokensOn(userId, day) >= l.dailyTokensPerStudent()) {
      throw quotaExceeded();
    }
    if (audioSeconds > 0 && usage.audioSecondsOn(userId, day) + audioSeconds > l.speakingSecondsPerDay()) {
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_AUDIO_QUOTA_EXCEEDED", "Daily speaking time used up. Come back tomorrow.");
    }
    GeminiQuota.Share share = share(userId, day, feature);
    if (share.dayFull()) throw dayFull();
    if (share.left() <= 0) throw quotaExceeded();
    int used = tx.execute(s -> usage.reserve(userId, day, feature, audioSeconds));
    if (used > feature.dailyLimit(l)) {
      release(userId, day, feature, audioSeconds);
      throw quotaExceeded();
    }
  }

  /** The student's part of the shared free allowance (unlimited with a paid key or another provider). */
  private GeminiQuota.Share share(UUID userId, LocalDate day, AiFeature feature) {
    if (!"gemini".equals(ai.provider())) return new GeminiQuota.Share(Integer.MAX_VALUE, false);
    return quota.share(userId, day, feature == AiFeature.GRADING);
  }

  private static ApiException dayFull() {
    return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_DAY_FULL", "The AI has reached today's limit for everyone. Come back tomorrow.");
  }

  private static ApiException quotaExceeded() {
    return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_QUOTA_EXCEEDED", "Daily limit reached. Come back tomorrow.");
  }

  private void release(UUID userId, LocalDate day, AiFeature feature, int audioSeconds) {
    tx.executeWithoutResult(s -> usage.release(userId, day, feature, audioSeconds));
  }

  private void record(UUID userId, LocalDate day, AiFeature feature, long in, long out) {
    if (in == 0 && out == 0) return;
    tx.executeWithoutResult(s -> usage.addTokens(userId, day, feature, in, out));
  }

  public record Remaining(AiFeature feature, int limit, int used, int remaining) {}

  public java.util.List<Remaining> remaining(UUID userId) {
    LocalDate day = today();
    GeminiQuota.Share main = share(userId, day, AiFeature.WRITING);
    GeminiQuota.Share light = share(userId, day, AiFeature.GRADING);
    return java.util.Arrays.stream(AiFeature.values())
        .map(f -> {
          int limit = f.dailyLimit(props.limits());
          int used = usage.requestsOn(userId, day, f);
          return new Remaining(f, limit, used, Math.max(0, Math.min(limit - used, (f == AiFeature.GRADING ? light : main).left())));
        })
        .toList();
  }

  public int speakingSecondsLeft(UUID userId) {
    return Math.max(0, props.limits().speakingSecondsPerDay() - usage.audioSecondsOn(userId, today()));
  }

  // ------------------------------------------------------------------ cache ------------

  /** SHA-256 of the parts, used as a cache key (raw student text is not the key). */
  public static String cacheKey(String... parts) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      for (String p : parts) {
        md.update((p == null ? "\u0000" : p).getBytes(StandardCharsets.UTF_8));
        md.update((byte) 0x1f);
      }
      return HexFormat.of().formatHex(md.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public Optional<JsonNode> cached(String key, Duration maxAge) {
    Instant since = Instant.now(clock).minus(maxAge);
    return jdbc.query(
            "select response::text from ai_response_cache where cache_key = ? and created_at >= ?",
            (rs, n) -> rs.getString(1), key, java.sql.Timestamp.from(since))
        .stream()
        .findFirst()
        .map(s -> {
          try {
            return json.readTree(s);
          } catch (Exception e) {
            return null;
          }
        });
  }

  public void cache(String key, AiFeature feature, Object value) {
    try {
      String body = json.writeValueAsString(value);
      tx.executeWithoutResult(s -> jdbc.update(
          """
          insert into ai_response_cache (cache_key, feature, response, created_at) values (?, ?, ?::jsonb, ?)
          on conflict (cache_key) do update set response = excluded.response, created_at = excluded.created_at
          """,
          key, feature.name(), body, java.sql.Timestamp.from(Instant.now(clock))));
    } catch (Exception e) {
      log.warn("Could not cache AI response: {}", e.getMessage());
    }
  }

  /** Daily retention purge: cached answers and old writing submissions. */
  @Scheduled(cron = "0 30 3 * * *", zone = "Africa/Tunis")
  public void purge() {
    Instant cutoff = Instant.now(clock).minus(Duration.ofDays(props.retentionDays()));
    int c = jdbc.update("delete from ai_response_cache where created_at < ?", java.sql.Timestamp.from(cutoff));
    int w = jdbc.update("delete from ai_writing_submissions where created_at < ?", java.sql.Timestamp.from(cutoff));
    if (c + w > 0) log.info("AI retention purge: {} cached answers, {} writing submissions", c, w);
  }

  public LocalDate today() {
    return LocalDate.now(clock.withZone(ZONE));
  }
}

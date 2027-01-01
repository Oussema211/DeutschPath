package com.deutschpath.tutor;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * The teacher's long-term memory of a student: a few lines of notes (level, recurring mistakes,
 * what was practised, interests, what to do next) carried into every new conversation, text or
 * voice. Notes are refreshed in the background from the turns exchanged since the last refresh,
 * so a long history costs one short call now and then instead of being re-sent with every message.
 */
@Service
public class TutorMemoryService {
  private static final Logger log = LoggerFactory.getLogger(TutorMemoryService.class);
  static final int MAX_NOTES_CHARS = 1500;
  /** New messages (student + teacher) needed before a background refresh. */
  static final int REFRESH_AFTER_MESSAGES = 8;
  /** Same, while one free key is shared: notes must not eat the students' requests. */
  static final int REFRESH_AFTER_MESSAGES_FREE = 20;
  private static final int MAX_TURNS_PER_REFRESH = 60;

  static final String INSTRUCTIONS =
      """
      You maintain the private notes a German teacher keeps about ONE student of DeutschPath (a German \
      school for Tunisian learners). You receive the current notes and the latest conversation turns. \
      Return the updated notes only: plain English, at most 12 short lines starting with "- ", at most \
      1200 characters, no greeting, no Markdown headings.
      Keep what helps teaching: real level shown in conversation, strengths, recurring mistakes (with a \
      short German example), topics and words already practised, how they like to learn (language, pace, \
      voice or text), goal and interests useful for examples, and what to practise next.
      Merge with the existing notes, drop outdated or repeated points, never invent facts. Do not record \
      sensitive personal data (health, religion, politics, exact address, phone, passwords) or anything \
      unrelated to learning German.
      """;

  private final JdbcTemplate jdbc;
  private final LlmClient llm;
  private final Clock clock;
  private final boolean enabled;
  private final int refreshAfter;
  private final ConcurrentHashMap<UUID, Boolean> running = new ConcurrentHashMap<>();
  private final ThreadPoolExecutor executor =
      new ThreadPoolExecutor(1, 2, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(200),
          r -> {
            Thread t = new Thread(r, "tutor-memory");
            t.setDaemon(true);
            return t;
          },
          new ThreadPoolExecutor.DiscardPolicy());

  public TutorMemoryService(
      JdbcTemplate jdbc,
      LlmClient llm,
      Clock clock,
      com.deutschpath.ai.GeminiQuota quota,
      @org.springframework.beans.factory.annotation.Value("${app.tutor.memory-enabled:true}") boolean enabled) {
    this.enabled = enabled;
    this.refreshAfter = quota.enabled() ? REFRESH_AFTER_MESSAGES_FREE : REFRESH_AFTER_MESSAGES;
    this.jdbc = jdbc;
    this.llm = llm;
    this.clock = clock;
  }

  @PreDestroy
  void shutdown() {
    executor.shutdownNow();
  }

  /** Current notes, if the teacher has any yet. */
  public Optional<String> notes(UUID userId) {
    return jdbc.query("select notes from tutor_memory where user_id = ?", (rs, i) -> rs.getString(1), userId)
        .stream().findFirst().filter(s -> !s.isBlank());
  }

  /** Schedules a refresh when enough new turns have accumulated (or always when {@code force}). */
  public void refreshSoon(UUID userId, boolean force) {
    if (!enabled || !llm.available()) return;
    if (running.putIfAbsent(userId, Boolean.TRUE) != null) return;
    try {
      executor.execute(() -> {
        try {
          refresh(userId, force);
        } catch (RuntimeException e) {
          log.warn("Tutor memory refresh failed: {}", e.getMessage());
        } finally {
          running.remove(userId);
        }
      });
    } catch (RuntimeException e) {
      running.remove(userId);
    }
  }

  /** Synchronous refresh; returns true when the notes were updated. */
  boolean refresh(UUID userId, boolean force) {
    Instant since = jdbc.query("select summarized_until from tutor_memory where user_id = ?",
            (rs, i) -> rs.getTimestamp(1).toInstant(), userId)
        .stream().findFirst().orElse(Instant.EPOCH);
    List<String[]> turns = jdbc.query(
        """
        select m.role, m.content, m.created_at from tutor_messages m
        join tutor_conversations c on c.id = m.conversation_id
        where c.user_id = ? and m.status = 'OK' and m.created_at > ?
        order by m.created_at desc limit ?
        """,
        (rs, i) -> new String[] {rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant().toString()},
        userId, Timestamp.from(since), MAX_TURNS_PER_REFRESH);
    if (turns.isEmpty() || (!force && turns.size() < refreshAfter)) return false;
    java.util.Collections.reverse(turns);
    Instant until = Instant.parse(turns.get(turns.size() - 1)[2]);

    StringBuilder transcript = new StringBuilder();
    for (String[] t : turns) {
      String text = t[1].length() > 800 ? t[1].substring(0, 800) + " …" : t[1];
      transcript.append("STUDENT".equals(t[0]) ? "Student: " : "Teacher: ").append(text).append('\n');
    }
    String current = notes(userId).orElse("(no notes yet)");
    List<LlmClient.Turn> input = new ArrayList<>();
    input.add(new LlmClient.Turn(LlmClient.Role.USER,
        "CURRENT NOTES:\n" + current + "\n\nLATEST TURNS:\n" + transcript + "\nReturn the updated notes."));
    LlmClient.Result r = llm.complete(new LlmClient.Request(INSTRUCTIONS, "", input, 600));
    String notes = clean(r.text());
    if (notes.isEmpty()) return false;
    LocalDate day = LocalDate.now(clock.withZone(TutorService.ZONE));
    // Counts toward the monthly budget, never toward the student's message quota.
    jdbc.update(
        """
        insert into tutor_usage_daily (user_id, usage_date, messages, input_tokens, output_tokens) values (?, ?, 0, ?, ?)
        on conflict (user_id, usage_date) do update set input_tokens = tutor_usage_daily.input_tokens + excluded.input_tokens,
          output_tokens = tutor_usage_daily.output_tokens + excluded.output_tokens
        """,
        userId, day, r.inputTokens() + r.cacheReadTokens() + r.cacheWriteTokens(), r.outputTokens());
    jdbc.update(
        """
        insert into tutor_memory (user_id, notes, summarized_until, updated_at) values (?, ?, ?, now())
        on conflict (user_id) do update set notes = excluded.notes,
          summarized_until = excluded.summarized_until, updated_at = now()
        """,
        userId, notes, Timestamp.from(until));
    return true;
  }

  static String clean(String text) {
    if (text == null) return "";
    String t = text.strip().replaceAll("(?m)^#+\\s*", "");
    return t.length() > MAX_NOTES_CHARS ? t.substring(0, MAX_NOTES_CHARS) : t;
  }
}

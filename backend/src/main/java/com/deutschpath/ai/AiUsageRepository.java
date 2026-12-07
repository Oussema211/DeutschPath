package com.deutschpath.ai;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Daily AI usage counters. Native upserts keep quota checks atomic under concurrency (two tabs
 * cannot both take the last request of the day).
 */
@Repository
class AiUsageRepository {
  private final JdbcTemplate jdbc;

  AiUsageRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Increments today's request counter for the feature and returns the new value. */
  int reserve(UUID userId, LocalDate day, AiFeature feature, int audioSeconds) {
    return jdbc.queryForObject(
        """
        insert into ai_usage_daily (user_id, usage_date, feature, requests, audio_seconds)
        values (?, ?, ?, 1, ?)
        on conflict (user_id, usage_date, feature) do update
          set requests = ai_usage_daily.requests + 1,
              audio_seconds = ai_usage_daily.audio_seconds + excluded.audio_seconds
        returning requests
        """,
        Integer.class, userId, day, feature.name(), audioSeconds);
  }

  void release(UUID userId, LocalDate day, AiFeature feature, int audioSeconds) {
    jdbc.update(
        """
        update ai_usage_daily set requests = greatest(requests - 1, 0),
               audio_seconds = greatest(audio_seconds - ?, 0)
        where user_id = ? and usage_date = ? and feature = ?
        """,
        audioSeconds, userId, day, feature.name());
  }

  void addTokens(UUID userId, LocalDate day, AiFeature feature, long in, long out) {
    jdbc.update(
        """
        insert into ai_usage_daily (user_id, usage_date, feature, requests, input_tokens, output_tokens)
        values (?, ?, ?, 0, ?, ?)
        on conflict (user_id, usage_date, feature) do update
          set input_tokens = ai_usage_daily.input_tokens + excluded.input_tokens,
              output_tokens = ai_usage_daily.output_tokens + excluded.output_tokens
        """,
        userId, day, feature.name(), in, out);
  }

  int requestsOn(UUID userId, LocalDate day, AiFeature feature) {
    Integer n = jdbc.queryForObject(
        "select coalesce(max(requests), 0) from ai_usage_daily where user_id = ? and usage_date = ? and feature = ?",
        Integer.class, userId, day, feature.name());
    return n == null ? 0 : n;
  }

  int audioSecondsOn(UUID userId, LocalDate day) {
    Integer n = jdbc.queryForObject(
        "select coalesce(sum(audio_seconds), 0) from ai_usage_daily where user_id = ? and usage_date = ?",
        Integer.class, userId, day);
    return n == null ? 0 : n;
  }

  long tokensOn(UUID userId, LocalDate day) {
    Long n = jdbc.queryForObject(
        "select coalesce(sum(input_tokens + output_tokens), 0) from ai_usage_daily where user_id = ? and usage_date = ?",
        Long.class, userId, day);
    return n == null ? 0 : n;
  }

  /** Every AI token of the platform since {@code from}: these features plus the tutor. */
  long platformTokensSince(LocalDate from) {
    Long n = jdbc.queryForObject(
        """
        select coalesce((select sum(input_tokens + output_tokens) from ai_usage_daily where usage_date >= ?), 0)
             + coalesce((select sum(input_tokens + output_tokens) from tutor_usage_daily where usage_date >= ?), 0)
        """,
        Long.class, from, from);
    return n == null ? 0 : n;
  }

  record FeatureTotal(
      String feature, long requests, long inputTokens, long outputTokens, long audioSeconds, long characters, long students) {}

  List<FeatureTotal> totalsSince(LocalDate from) {
    List<FeatureTotal> rows = new java.util.ArrayList<>(jdbc.query(
        """
        select feature, sum(requests) r, sum(input_tokens) i, sum(output_tokens) o, sum(audio_seconds) a,
               count(distinct user_id) s
        from ai_usage_daily where usage_date >= ? group by feature order by feature
        """,
        (rs, n) -> new FeatureTotal(rs.getString("feature"), rs.getLong("r"), rs.getLong("i"), rs.getLong("o"),
            rs.getLong("a"), 0, rs.getLong("s")),
        from));
    rows.addAll(jdbc.query(
        """
        select 'TUTOR' feature, coalesce(sum(messages),0) r, coalesce(sum(input_tokens),0) i,
               coalesce(sum(output_tokens),0) o, 0 a, count(distinct user_id) s
        from tutor_usage_daily where usage_date >= ?
        """,
        (rs, n) -> new FeatureTotal("TUTOR", rs.getLong("r"), rs.getLong("i"), rs.getLong("o"), 0, 0, rs.getLong("s")),
        from));
    // The teacher's server voice: characters spoken.
    rows.addAll(jdbc.query(
        """
        select coalesce(sum(requests),0) r, coalesce(sum(characters),0) c, count(distinct user_id) s
        from tutor_voice_usage_daily where usage_date >= ?
        """,
        (rs, n) -> new FeatureTotal("VOICE", rs.getLong("r"), 0, 0, 0, rs.getLong("c"), rs.getLong("s")),
        from));
    // Live voice calls: seconds used (still-open calls count with their reservation, as the quota does).
    rows.addAll(jdbc.query(
        """
        select count(*) r, coalesce(sum(coalesce(used_seconds, reserved_seconds)),0) a, count(distinct user_id) s
        from tutor_live_sessions where usage_date >= ?
        """,
        (rs, n) -> new FeatureTotal("LIVE", rs.getLong("r"), 0, 0, rs.getLong("a"), 0, rs.getLong("s")),
        from));
    return rows;
  }

  long activeStudentsSince(LocalDate from) {
    Long n = jdbc.queryForObject(
        """
        select count(distinct user_id) from (
          select user_id from ai_usage_daily where usage_date >= ?
          union select user_id from tutor_usage_daily where usage_date >= ?
          union select user_id from tutor_voice_usage_daily where usage_date >= ?
          union select user_id from tutor_live_sessions where usage_date >= ?) u
        """,
        Long.class, from, from, from, from);
    return n == null ? 0 : n;
  }
}

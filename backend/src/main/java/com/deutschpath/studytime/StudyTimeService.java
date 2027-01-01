package com.deutschpath.studytime;

import com.deutschpath.user.ProfileService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Measured study time: credits active slices and reports today, the last 7 days and the total. */
@Service
public class StudyTimeService {
  /** Same day boundaries as streaks. */
  static final ZoneId ZONE = ZoneId.of("Africa/Tunis");
  /** Longest slice one report may claim. */
  static final int MAX_SLICE_SECONDS = 60;
  private static final int DAYS = 7;

  private final JdbcTemplate jdbc;
  private final ProfileService profiles;
  private final Clock clock;

  StudyTimeService(JdbcTemplate jdbc, ProfileService profiles, Clock clock) {
    this.jdbc = jdbc;
    this.profiles = profiles;
    this.clock = clock;
  }

  public record Day(LocalDate date, int seconds) {}

  /** {@code week} holds the last 7 days, oldest first, today last. */
  public record StudyTime(int todaySeconds, int goalMinutes, int weekSeconds, long totalSeconds, List<Day> week) {}

  @Transactional
  public StudyTime record(UUID userId, int seconds) {
    credit(userId, seconds, Instant.now(clock));
    return summary(userId);
  }

  /**
   * Adds a slice, limited to the whole seconds really elapsed since the last credited moment. When
   * the limit applies, the sub-second remainder is carried over to the next report.
   */
  void credit(UUID userId, int seconds, Instant now) {
    int slice = Math.max(0, Math.min(seconds, MAX_SLICE_SECONDS));
    jdbc.update(
        """
        insert into study_time_daily as t (user_id, study_date, seconds, last_ping_at) values (?, ?, ?, ?)
        on conflict (user_id, study_date) do update set
          seconds = least(86400, t.seconds + least(excluded.seconds,
            greatest(0, floor(extract(epoch from excluded.last_ping_at - t.last_ping_at)))::int)),
          last_ping_at = case
            when excluded.last_ping_at <= t.last_ping_at then t.last_ping_at
            when extract(epoch from excluded.last_ping_at - t.last_ping_at) > excluded.seconds then excluded.last_ping_at
            else t.last_ping_at + make_interval(secs => floor(extract(epoch from excluded.last_ping_at - t.last_ping_at)))
          end
        """,
        userId, LocalDate.ofInstant(now, ZONE), slice, Timestamp.from(now));
  }

  @Transactional(readOnly = true)
  public StudyTime summary(UUID userId) {
    LocalDate today = LocalDate.now(clock.withZone(ZONE));
    LocalDate from = today.minusDays(DAYS - 1);
    Map<LocalDate, Integer> byDay = new HashMap<>();
    jdbc.query(
        "select study_date, seconds from study_time_daily where user_id = ? and study_date >= ?",
        rs -> {
          byDay.put(rs.getObject("study_date", LocalDate.class), rs.getInt("seconds"));
        },
        userId, from);
    List<Day> week = IntStream.range(0, DAYS)
        .mapToObj(from::plusDays)
        .map(d -> new Day(d, byDay.getOrDefault(d, 0)))
        .toList();
    Long total = jdbc.queryForObject(
        "select coalesce(sum(seconds), 0) from study_time_daily where user_id = ?", Long.class, userId);
    Integer goal = profiles.get(userId).dailyMinutes();
    return new StudyTime(
        byDay.getOrDefault(today, 0),
        goal == null ? 0 : goal,
        week.stream().mapToInt(Day::seconds).sum(),
        total == null ? 0 : total,
        week);
  }
}

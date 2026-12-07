package com.deutschpath.tutor;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Per-student daily server-voice usage (characters spoken). Reservation is atomic in the database, so
 * the daily budget holds across restarts and API instances.
 */
interface VoiceUsage {

  /** Adds one request of {@code chars} characters and returns the day's total characters after it. */
  int reserve(UUID userId, LocalDate day, int chars);

  /** Gives a reservation back (over budget, or the provider failed). */
  void release(UUID userId, LocalDate day, int chars);

  @Component
  class Jdbc implements VoiceUsage {
    private final JdbcTemplate jdbc;

    Jdbc(JdbcTemplate jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public int reserve(UUID userId, LocalDate day, int chars) {
      Integer total = jdbc.queryForObject(
          """
          insert into tutor_voice_usage_daily (user_id, usage_date, requests, characters) values (?, ?, 1, ?)
          on conflict (user_id, usage_date) do update
            set requests = tutor_voice_usage_daily.requests + 1,
                characters = tutor_voice_usage_daily.characters + excluded.characters
          returning characters
          """,
          Integer.class, userId, day, chars);
      return total == null ? chars : total;
    }

    @Override
    public void release(UUID userId, LocalDate day, int chars) {
      jdbc.update(
          """
          update tutor_voice_usage_daily
             set requests = greatest(requests - 1, 0), characters = greatest(characters - ?, 0)
           where user_id = ? and usage_date = ?
          """,
          chars, userId, day);
    }
  }
}

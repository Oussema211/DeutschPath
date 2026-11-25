package com.deutschpath.tutor;

import com.deutschpath.common.config.AiProperties;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Data minimisation: tutor conversations untouched for longer than the AI retention period
 * (app.ai.retention-days) are deleted with their messages. Usage counters (no content) are kept.
 */
@Component
class TutorRetention {
  private static final Logger log = LoggerFactory.getLogger(TutorRetention.class);

  private final JdbcTemplate jdbc;
  private final AiProperties props;
  private final Clock clock;

  TutorRetention(JdbcTemplate jdbc, AiProperties props, Clock clock) {
    this.jdbc = jdbc;
    this.props = props;
    this.clock = clock;
  }

  @Scheduled(cron = "0 45 3 * * *", zone = "Africa/Tunis")
  int purge() {
    Timestamp cutoff = Timestamp.from(Instant.now(clock).minus(Duration.ofDays(props.retentionDays())));
    jdbc.update(
        "delete from tutor_messages where conversation_id in (select id from tutor_conversations where updated_at < ?)", cutoff);
    int n = jdbc.update("delete from tutor_conversations where updated_at < ?", cutoff);
    if (n > 0) log.info("Tutor retention purge: {} old conversations deleted", n);
    return n;
  }
}

package com.deutschpath.vocabulary;

import static org.assertj.core.api.Assertions.assertThat;

import com.deutschpath.vocabulary.Sm2Scheduler.Rating;
import com.deutschpath.vocabulary.Sm2Scheduler.State;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class Sm2SchedulerTest {
  final Instant now = Instant.parse("2026-11-17T10:00:00Z");

  @Test
  void goodProgressionIsOneThenThreeThenIntervalTimesEase() {
    var n1 = Sm2Scheduler.schedule(State.fresh(), Rating.GOOD, now);
    assertThat(n1.state().intervalDays()).isEqualTo(1);
    var n2 = Sm2Scheduler.schedule(n1.state(), Rating.GOOD, now);
    assertThat(n2.state().intervalDays()).isEqualTo(3);
    var n3 = Sm2Scheduler.schedule(n2.state(), Rating.GOOD, now);
    assertThat(n3.state().intervalDays()).isEqualTo(8); // round(3 × 2.5)
    assertThat(n3.dueAt()).isEqualTo(now.plus(Duration.ofDays(8)));
  }

  @Test
  void againResetsRepetitionsCountsLapseAndRelearnsSoon() {
    var learned = new State(2.5, 20, 4, 0);
    var n = Sm2Scheduler.schedule(learned, Rating.AGAIN, now);
    assertThat(n.state().repetitions()).isZero();
    assertThat(n.state().lapses()).isEqualTo(1);
    assertThat(n.state().ease()).isEqualTo(2.3);
    assertThat(n.dueAt()).isEqualTo(now.plus(Duration.ofMinutes(10)));
  }

  @Test
  void easeNeverDropsBelowMinimumAndIntervalIsCapped() {
    var s = new State(1.3, 300, 10, 5);
    assertThat(Sm2Scheduler.schedule(s, Rating.HARD, now).state().ease()).isEqualTo(Sm2Scheduler.MIN_EASE);
    assertThat(Sm2Scheduler.schedule(new State(5.0, 300, 10, 0), Rating.EASY, now).state().intervalDays())
        .isEqualTo(Sm2Scheduler.MAX_INTERVAL_DAYS);
  }

  @Test
  void easyFirstReviewSchedulesThreeDays() {
    assertThat(Sm2Scheduler.schedule(State.fresh(), Rating.EASY, now).state().intervalDays()).isEqualTo(3);
  }
}

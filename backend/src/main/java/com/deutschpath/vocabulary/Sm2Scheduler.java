package com.deutschpath.vocabulary;

import java.time.Duration;
import java.time.Instant;

/**
 * SM-2 style spaced repetition (as popularised by Anki) with four ratings. Pure and deterministic.
 *
 * <ul>
 *   <li>AGAIN: relearn in 10 minutes, repetitions reset, ease −0.20, lapse counted.
 *   <li>HARD: interval ×1.2 (min 1 day), ease −0.15.
 *   <li>GOOD: 1 day, then 3 days, then interval × ease.
 *   <li>EASY: 3 days first time, then interval × ease × 1.3, ease +0.15.
 * </ul>
 */
public final class Sm2Scheduler {
  public static final double MIN_EASE = 1.30;
  public static final double MAX_EASE = 5.00;
  public static final int MAX_INTERVAL_DAYS = 365;
  /** An item counts as "learned" once its interval reaches a week. */
  public static final int LEARNED_INTERVAL_DAYS = 7;

  private Sm2Scheduler() {}

  public enum Rating {
    AGAIN,
    HARD,
    GOOD,
    EASY
  }

  public record State(double ease, int intervalDays, int repetitions, int lapses) {
    public static State fresh() {
      return new State(2.5, 0, 0, 0);
    }
  }

  public record Next(State state, Instant dueAt) {}

  public static Next schedule(State s, Rating rating, Instant now) {
    double ease = s.ease();
    int interval;
    int reps = s.repetitions();
    int lapses = s.lapses();
    switch (rating) {
      case AGAIN -> {
        ease -= 0.20;
        lapses++;
        reps = 0;
        State st = new State(clamp(ease), 0, reps, lapses);
        return new Next(st, now.plus(Duration.ofMinutes(10)));
      }
      case HARD -> {
        ease -= 0.15;
        interval = Math.max(1, (int) Math.round(Math.max(1, s.intervalDays()) * 1.2));
        reps++;
      }
      case GOOD -> {
        interval = reps == 0 ? 1 : reps == 1 ? 3 : (int) Math.round(s.intervalDays() * ease);
        reps++;
      }
      case EASY -> {
        interval = reps == 0 ? 3 : (int) Math.round(Math.max(1, s.intervalDays()) * ease * 1.3);
        ease += 0.15;
        reps++;
      }
      default -> throw new IllegalArgumentException("rating");
    }
    interval = Math.min(MAX_INTERVAL_DAYS, Math.max(1, interval));
    return new Next(new State(clamp(ease), interval, reps, lapses), now.plus(Duration.ofDays(interval)));
  }

  private static double clamp(double ease) {
    return Math.round(Math.max(MIN_EASE, Math.min(MAX_EASE, ease)) * 100) / 100.0;
  }
}

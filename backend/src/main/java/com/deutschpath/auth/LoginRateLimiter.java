package com.deutschpath.auth;

import com.deutschpath.common.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sliding-window limiter for failed logins, keyed by email and by client IP separately.
 * In-memory: correct for a single API instance; move to the database or Redis if the API is ever
 * scaled horizontally.
 */
@Component
public class LoginRateLimiter {
  static final int MAX_FAILURES_PER_EMAIL = 5;
  static final int MAX_FAILURES_PER_IP = 20;
  static final Duration WINDOW = Duration.ofMinutes(15);

  private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
  private final Clock clock;

  public LoginRateLimiter(Clock clock) {
    this.clock = clock;
  }

  public void checkAllowed(String email, String ip) {
    if (count("e:" + email) >= MAX_FAILURES_PER_EMAIL || count("ip:" + ip) >= MAX_FAILURES_PER_IP) {
      throw new ApiException(
          HttpStatus.TOO_MANY_REQUESTS,
          "TOO_MANY_ATTEMPTS",
          "Too many failed attempts. Try again in a few minutes.");
    }
  }

  /**
   * Generic budget: allows at most {@code max} calls per window for the key, counting this one.
   * Used for endpoints that send email, keyed by client IP.
   */
  public void acquire(String key, int max) {
    if (count("b:" + key) >= max) {
      throw new ApiException(
          HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", "Too many requests. Try again in a few minutes.");
    }
    add("b:" + key, Instant.now(clock));
  }

  public void recordFailure(String email, String ip) {
    Instant now = Instant.now(clock);
    add("e:" + email, now);
    add("ip:" + ip, now);
  }

  public void recordSuccess(String email) {
    failures.remove("e:" + email);
  }

  private int count(String key) {
    Deque<Instant> q = failures.get(key);
    if (q == null) return 0;
    synchronized (q) {
      prune(q);
      return q.size();
    }
  }

  private void add(String key, Instant at) {
    Deque<Instant> q = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
    synchronized (q) {
      prune(q);
      q.addLast(at);
    }
  }

  private void prune(Deque<Instant> q) {
    Instant cutoff = Instant.now(clock).minus(WINDOW);
    while (!q.isEmpty() && q.peekFirst().isBefore(cutoff)) q.removeFirst();
  }

  @Scheduled(fixedDelay = 600_000)
  void evictIdle() {
    failures.entrySet().removeIf(e -> {
      synchronized (e.getValue()) {
        prune(e.getValue());
        return e.getValue().isEmpty();
      }
    });
  }
}

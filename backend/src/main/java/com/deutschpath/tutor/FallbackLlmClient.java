package com.deutschpath.tutor;

import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tries a stronger tutor model first and falls back to the regular one when it is busy or failing
 * (free-tier models can answer "high demand" for a while). A streamed reply only falls back if the
 * primary failed before sending any text, so the student never sees two half-answers.
 */
final class FallbackLlmClient implements LlmClient {
  private static final Logger log = LoggerFactory.getLogger(FallbackLlmClient.class);

  /** After a failure the primary is skipped for this long (a busy model rarely recovers in seconds). */
  static final java.time.Duration COOL_DOWN = java.time.Duration.ofMinutes(5);

  private final LlmClient primary;
  private final LlmClient fallback;
  private final java.time.Clock clock;
  private volatile java.time.Instant skipUntil = java.time.Instant.MIN;

  FallbackLlmClient(LlmClient primary, LlmClient fallback, java.time.Clock clock) {
    this.primary = primary;
    this.fallback = fallback;
    this.clock = clock;
  }

  private boolean primaryCoolingDown() {
    return java.time.Instant.now(clock).isBefore(skipUntil);
  }

  private void trip(LlmException e) {
    skipUntil = java.time.Instant.now(clock).plus(COOL_DOWN);
    log.info("Tutor model {} unavailable ({}); using {} for {} min", primary.model(), e.getMessage(),
        fallback.model(), COOL_DOWN.toMinutes());
  }

  @Override
  public boolean available() {
    return primary.available() || fallback.available();
  }

  @Override
  public String provider() {
    return primary.provider();
  }

  @Override
  public String model() {
    return primary.model();
  }

  @Override
  public Result complete(Request request) {
    if (primaryCoolingDown()) return fallback.complete(request);
    try {
      return primary.complete(request);
    } catch (LlmException e) {
      if (!e.retryable()) throw e;
      trip(e);
      return fallback.complete(request);
    }
  }

  @Override
  public Result stream(Request request, Consumer<String> onText) {
    if (primaryCoolingDown()) return fallback.stream(request, onText);
    boolean[] started = {false};
    try {
      return primary.stream(request, t -> {
        started[0] = true;
        onText.accept(t);
      });
    } catch (LlmException e) {
      if (!e.retryable() || started[0]) throw e;
      trip(e);
      return fallback.stream(request, onText);
    }
  }
}

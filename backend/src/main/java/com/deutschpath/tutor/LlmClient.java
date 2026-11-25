package com.deutschpath.tutor;

import java.util.List;

/**
 * Provider-independent language-model port. The tutor never talks to a vendor SDK directly, so the
 * provider can be swapped by adding another implementation and changing TUTOR_PROVIDER.
 */
public interface LlmClient {

  enum Role {
    USER,
    ASSISTANT
  }

  record Turn(Role role, String text) {}

  /**
   * @param stableInstructions identical for every request (cacheable prefix)
   * @param studentContext per-student, per-conversation context retrieved from the database
   */
  record Request(String stableInstructions, String studentContext, List<Turn> turns, int maxOutputTokens) {}

  enum Finish {
    COMPLETE,
    TRUNCATED,
    REFUSED,
    OTHER
  }

  record Result(
      String text,
      Finish finish,
      String provider,
      String model,
      long inputTokens,
      long outputTokens,
      long cacheReadTokens,
      long cacheWriteTokens) {}

  boolean available();

  String provider();

  String model();

  /** @throws LlmException on provider/network failure */
  Result complete(Request request);

  /**
   * Like {@link #complete} but reports text as it is generated, so the client can render and speak
   * the reply before it is finished. Adapters without native streaming emit the whole text once.
   *
   * @throws LlmException on provider/network failure
   */
  default Result stream(Request request, java.util.function.Consumer<String> onText) {
    Result r = complete(request);
    if (!r.text().isEmpty()) onText.accept(r.text());
    return r;
  }

  /** Provider failure; {@code retryable} distinguishes rate limits / outages from bad requests. */
  class LlmException extends RuntimeException {
    private final boolean retryable;

    public LlmException(String message, boolean retryable, Throwable cause) {
      super(message, cause);
      this.retryable = retryable;
    }

    public boolean retryable() {
      return retryable;
    }
  }
}

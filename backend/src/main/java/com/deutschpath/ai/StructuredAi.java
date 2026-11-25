package com.deutschpath.ai;

import com.deutschpath.tutor.LlmClient.LlmException;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/**
 * Provider-independent port for AI calls that must answer with JSON matching a schema (grading,
 * writing and speaking feedback, practice generation). Features never talk to a vendor API
 * directly, so the provider or model can change by adding another implementation.
 *
 * <p>Implementations throw {@link LlmException} on provider failure (retryable or not).
 */
public interface StructuredAi {

  /** STANDARD for quality-sensitive work, LIGHT for cheap high-volume work. */
  enum Tier {
    STANDARD,
    LIGHT
  }

  /** Inline media (e.g. a WAV recording). Never persisted. */
  record Media(String mimeType, byte[] data) {}

  /**
   * @param instructions stable task instructions (identical across students: cache-friendly prefix)
   * @param input the per-request content (student text, rubric, context)
   * @param schema JSON Schema (subset) the answer must follow
   */
  record Request(
      Tier tier, String instructions, String input, List<Media> media, Map<String, Object> schema, int maxOutputTokens) {
    public Request {
      media = media == null ? List.of() : List.copyOf(media);
    }
  }

  /** {@code json} is already parsed; {@code truncated} means the output hit the token limit. */
  record Result(JsonNode json, String provider, String model, long inputTokens, long outputTokens, boolean truncated) {}

  boolean available();

  String provider();

  String model(Tier tier);

  Result generate(Request request);

  /** Null object used when no provider is configured. */
  final class Unavailable implements StructuredAi {
    @Override
    public boolean available() {
      return false;
    }

    @Override
    public String provider() {
      return "none";
    }

    @Override
    public String model(Tier tier) {
      return null;
    }

    @Override
    public Result generate(Request request) {
      throw new LlmException("AI is not configured", false, null);
    }
  }
}

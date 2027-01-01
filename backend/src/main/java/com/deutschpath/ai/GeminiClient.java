package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.tutor.LlmClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Google Gemini adapter over the Interactions API (REST, no SDK).
 *
 * <ul>
 *   <li>{@code store: false} on every request: Google keeps no copy for later retrieval.
 *   <li>Implements both the tutor chat port ({@link LlmClient}, with SSE streaming) and the
 *       structured JSON port ({@link StructuredAi}, with {@code response_format} + JSON Schema).
 *   <li>Retries 429 / 5xx / network failures a bounded number of times with backoff; never
 *       retries 4xx request or key errors.
 *   <li>Prompts, student text and the API key are never logged.
 * </ul>
 */
public class GeminiClient implements LlmClient, StructuredAi {
  private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

  private final AiProperties.Gemini cfg;
  private final ObjectMapper json;
  private final HttpClient http;
  private final URI endpoint;
  private final URI streamEndpoint;
  private final long backoffMillis;
  private final GeminiQuota quota;

  public GeminiClient(AiProperties.Gemini cfg, ObjectMapper json) {
    this(cfg, json, 500, GeminiQuota.unlimited());
  }

  public GeminiClient(AiProperties.Gemini cfg, ObjectMapper json, GeminiQuota quota) {
    this(cfg, json, 500, quota);
  }

  GeminiClient(AiProperties.Gemini cfg, ObjectMapper json, long backoffMillis) {
    this(cfg, json, backoffMillis, GeminiQuota.unlimited());
  }

  GeminiClient(AiProperties.Gemini cfg, ObjectMapper json, long backoffMillis, GeminiQuota quota) {
    this.quota = quota;
    this.cfg = cfg;
    this.json = json;
    this.backoffMillis = backoffMillis;
    this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    String base = cfg.baseUrl().endsWith("/") ? cfg.baseUrl().substring(0, cfg.baseUrl().length() - 1) : cfg.baseUrl();
    this.endpoint = URI.create(base + "/interactions");
    this.streamEndpoint = URI.create(base + "/interactions?alt=sse");
  }

  // ------------------------------------------------------------------ identity ---------

  @Override
  public boolean available() {
    return true;
  }

  @Override
  public String provider() {
    return "gemini";
  }

  @Override
  public String model() {
    return cfg.model();
  }

  @Override
  public String model(Tier tier) {
    return tier == Tier.LIGHT ? cfg.lightModel() : cfg.model();
  }

  // ------------------------------------------------------------------ chat (tutor) -----

  @Override
  public LlmClient.Result complete(LlmClient.Request request) {
    JsonNode res = postWithRetry(chatBody(request, false));
    return chatResult(res);
  }

  /**
   * Streams the reply. A retryable provider failure is retried (bounded by {@code maxRetries}) as
   * long as no text has reached the student yet, so they never see a half answer repeated.
   */
  @Override
  public LlmClient.Result stream(LlmClient.Request request, Consumer<String> onText) {
    ObjectNode body = chatBody(request, true);
    int attempt = 0;
    while (true) {
      StreamState st = new StreamState();
      try {
        return streamOnce(body, st, onText);
      } catch (LlmException e) {
        if (!e.retryable() || e instanceof GeminiQuota.QuotaExhausted || st.text.length() > 0 || attempt >= cfg.maxRetries()) throw e;
        attempt++;
        log.info("Gemini stream failed before any text ({}); retry {}", e.getMessage(), attempt);
        sleep(backoffMillis * attempt * attempt);
      }
    }
  }

  private LlmClient.Result streamOnce(ObjectNode body, StreamState st, Consumer<String> onText) {
    HttpResponse<Stream<String>> res = send(streamEndpoint, body, true);
    try (Stream<String> lines = res.body()) {
      Iterator<String> it = lines.iterator();
      while (true) {
        String line;
        // Only reading from Google counts as a provider failure. An IOException thrown by onText
        // (the student's connection closed) must propagate as-is, not be mistaken for one.
        try {
          if (!it.hasNext()) break;
          line = it.next();
        } catch (java.io.UncheckedIOException e) {
          throw new LlmException("Provider stream interrupted", true, e);
        }
        if (!line.startsWith("data:")) continue;
        String data = line.substring(5).trim();
        if (data.isEmpty() || "[DONE]".equals(data)) continue;
        handleEvent(parse(data), st, onText);
      }
    }
    if (st.interaction == null) throw new LlmException("Provider stream ended early", true, null);
    String text = st.text.toString().trim();
    return toChatResult(text, st.interaction);
  }

  private static final class StreamState {
    final Map<Integer, String> stepTypes = new HashMap<>();
    final StringBuilder text = new StringBuilder();
    JsonNode interaction;
  }

  private void handleEvent(JsonNode ev, StreamState st, Consumer<String> onText) {
    String type = ev.path("event_type").asText();
    switch (type) {
      case "step.start" -> st.stepTypes.put(ev.path("index").asInt(), ev.path("step").path("type").asText());
      case "step.delta" -> {
        JsonNode delta = ev.path("delta");
        boolean output = "model_output".equals(st.stepTypes.getOrDefault(ev.path("index").asInt(), "model_output"));
        if (output && "text".equals(delta.path("type").asText())) {
          String t = delta.path("text").asText("");
          if (!t.isEmpty()) {
            st.text.append(t);
            onText.accept(t);
          }
        }
      }
      case "interaction.completed" -> st.interaction = ev.path("interaction");
      case "error" -> {
        String code = ev.path("error").path("code").asText("unknown");
        log.warn("Gemini stream error: {}", code);
        throw new LlmException("Provider error " + code, isRetryableCode(code), null);
      }
      default -> {}
    }
  }

  private ObjectNode chatBody(LlmClient.Request request, boolean stream) {
    ObjectNode body = baseBody(cfg.model(), request.maxOutputTokens());
    body.put("system_instruction", request.stableInstructions() + "\n\n" + request.studentContext());
    ArrayNode input = body.putArray("input");
    for (Turn t : request.turns()) {
      ObjectNode step = input.addObject();
      if (t.role() == Role.USER) {
        step.put("type", "user_input");
        step.put("content", t.text());
      } else {
        step.put("type", "model_output");
        step.putArray("content").addObject().put("type", "text").put("text", t.text());
      }
    }
    if (stream) body.put("stream", true);
    return body;
  }

  private LlmClient.Result chatResult(JsonNode interaction) {
    return toChatResult(outputText(interaction), interaction);
  }

  private LlmClient.Result toChatResult(String text, JsonNode interaction) {
    String status = interaction.path("status").asText();
    Finish finish =
        switch (status) {
          case "completed" -> text.isBlank() ? Finish.REFUSED : Finish.COMPLETE;
          case "incomplete" -> Finish.TRUNCATED;
          case "failed", "cancelled" -> Finish.REFUSED;
          default -> Finish.OTHER;
        };
    Usage u = usage(interaction);
    return new LlmClient.Result(text, finish, provider(), interaction.path("model").asText(cfg.model()),
        u.input() - u.cached(), u.output(), u.cached(), 0);
  }

  // ------------------------------------------------------------------ structured -------

  @Override
  public StructuredAi.Result generate(StructuredAi.Request request) {
    String model = model(request.tier());
    ObjectNode body = baseBody(model, request.maxOutputTokens());
    body.put("system_instruction", request.instructions());
    ArrayNode input = body.putArray("input");
    input.addObject().put("type", "text").put("text", request.input());
    for (Media m : request.media()) {
      input.addObject()
          .put("type", mediaType(m.mimeType()))
          .put("data", Base64.getEncoder().encodeToString(m.data()))
          .put("mime_type", m.mimeType());
    }
    ObjectNode format = body.putObject("response_format");
    format.put("type", "text");
    format.put("mime_type", "application/json");
    format.set("schema", json.valueToTree(request.schema()));

    JsonNode interaction = postWithRetry(body);
    String status = interaction.path("status").asText();
    if ("failed".equals(status) || "cancelled".equals(status)) {
      throw new LlmException("Provider declined the request", false, null);
    }
    String text = outputText(interaction);
    Usage u = usage(interaction);
    JsonNode parsed = parseJsonOutput(text);
    return new StructuredAi.Result(parsed, provider(), interaction.path("model").asText(model),
        u.input(), u.output(), "incomplete".equals(status));
  }

  private static String mediaType(String mime) {
    if (mime.startsWith("audio/")) return "audio";
    if (mime.startsWith("image/")) return "image";
    throw new IllegalArgumentException("Unsupported media type");
  }

  /** Parses the model's JSON text; tolerates a Markdown fence. Returns null if it is not JSON. */
  JsonNode parseJsonOutput(String text) {
    String t = text == null ? "" : text.strip();
    if (t.startsWith("```")) {
      int nl = t.indexOf('\n');
      int end = t.lastIndexOf("```");
      if (nl > 0 && end > nl) t = t.substring(nl + 1, end).strip();
    }
    if (t.isEmpty()) return null;
    try {
      return json.readTree(t);
    } catch (JsonProcessingException e) {
      return null;
    }
  }

  // ------------------------------------------------------------------ HTTP -------------

  private ObjectNode baseBody(String model, int maxOutputTokens) {
    ObjectNode body = json.createObjectNode();
    body.put("model", model);
    body.put("store", false);
    ObjectNode gen = body.putObject("generation_config");
    gen.put("max_output_tokens", maxOutputTokens);
    if (cfg.thinkingLevel() != null && !cfg.thinkingLevel().isBlank()) gen.put("thinking_level", cfg.thinkingLevel());
    return body;
  }

  private JsonNode postWithRetry(ObjectNode body) {
    int attempt = 0;
    while (true) {
      try {
        HttpResponse<Stream<String>> res = send(endpoint, body, false);
        StringBuilder sb = new StringBuilder();
        try (Stream<String> lines = res.body()) {
          lines.forEach(l -> sb.append(l).append('\n'));
        }
        return parse(sb.toString());
      } catch (LlmException e) {
        if (!e.retryable() || e instanceof GeminiQuota.QuotaExhausted || attempt >= cfg.maxRetries()) throw e;
        attempt++;
        sleep(backoffMillis * attempt * attempt);
      }
    }
  }

  /** Sends one request; non-2xx statuses become {@link LlmException}. */
  private HttpResponse<Stream<String>> send(URI uri, ObjectNode body, boolean stream) {
    byte[] payload;
    try {
      payload = json.writeValueAsBytes(body);
    } catch (JsonProcessingException e) {
      throw new LlmException("Could not encode request", false, e);
    }
    HttpRequest.Builder req =
        HttpRequest.newBuilder(uri)
            .timeout(cfg.requestTimeout())
            .header("Content-Type", "application/json")
            .header("Accept", stream ? "text/event-stream" : "application/json")
            .header("x-goog-api-key", cfg.apiKey())
            .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
    if (cfg.apiRevision() != null && !cfg.apiRevision().isBlank()) req.header("Api-Revision", cfg.apiRevision());
    String model = body.path("model").asText();
    // A client without retries has a fallback model: use that instead of waiting for a slot.
    quota.acquire(model, cfg.maxRetries() > 0);
    HttpResponse<Stream<String>> res;
    try {
      res = http.send(req.build(), HttpResponse.BodyHandlers.ofLines());
    } catch (java.net.http.HttpTimeoutException e) {
      throw new LlmException("Provider timeout", true, e);
    } catch (IOException e) {
      throw new LlmException("Provider unreachable", true, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new LlmException("Interrupted", false, e);
    }
    int code = res.statusCode();
    if (code / 100 == 2) {
      quota.succeeded(model);
      return res;
    }
    String errorStatus = errorStatus(res);
    if (code == 401 || code == 403) {
      log.error("Gemini rejected the API key (HTTP {}). Check GEMINI_API_KEY.", code);
      throw new LlmException("Provider authentication failed", false, null);
    }
    if (code == 429) {
      quota.throttled(model);
      log.warn("Gemini rate limit or quota reached ({})", errorStatus);
      throw new LlmException("Provider rate limit", true, null);
    }
    if (code >= 500) {
      log.warn("Gemini server error HTTP {} ({})", code, errorStatus);
      throw new LlmException("Provider error " + code, true, null);
    }
    log.error("Gemini rejected the request: HTTP {} ({})", code, errorStatus);
    throw new LlmException("Provider rejected the request", false, null);
  }

  /** Google error envelope status, e.g. INVALID_ARGUMENT. The message is not logged (may echo input). */
  private String errorStatus(HttpResponse<Stream<String>> res) {
    try (Stream<String> lines = res.body()) {
      String body = String.join("\n", (Iterable<String>) lines.limit(200)::iterator);
      JsonNode n = json.readTree(body);
      return n.path("error").path("status").asText(n.path("error").path("code").asText("unknown"));
    } catch (Exception e) {
      return "unknown";
    }
  }

  private JsonNode parse(String body) {
    try {
      return json.readTree(body);
    } catch (JsonProcessingException e) {
      throw new LlmException("Unreadable provider response", true, e);
    }
  }

  private static boolean isRetryableCode(String code) {
    return switch (code) {
      case "gateway_timeout", "unavailable", "internal", "resource_exhausted", "deadline_exceeded" -> true;
      default -> false;
    };
  }

  private static void sleep(long ms) {
    try {
      Thread.sleep(Math.min(ms, 5000));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new LlmException("Interrupted", false, e);
    }
  }

  // ------------------------------------------------------------------ response ---------

  /** Concatenated text of the model_output steps (thought steps are ignored). */
  static String outputText(JsonNode interaction) {
    StringBuilder sb = new StringBuilder();
    for (JsonNode step : interaction.path("steps")) {
      if (!"model_output".equals(step.path("type").asText())) continue;
      for (JsonNode c : step.path("content")) {
        if ("text".equals(c.path("type").asText())) sb.append(c.path("text").asText(""));
      }
    }
    return sb.toString().trim();
  }

  record Usage(long input, long output, long cached) {}

  /** Thought tokens are billed as output, so they are counted as output here. */
  static Usage usage(JsonNode interaction) {
    JsonNode u = interaction.path("usage");
    return new Usage(
        u.path("total_input_tokens").asLong(0),
        u.path("total_output_tokens").asLong(0) + u.path("total_thought_tokens").asLong(0),
        u.path("total_cached_tokens").asLong(0));
  }
}

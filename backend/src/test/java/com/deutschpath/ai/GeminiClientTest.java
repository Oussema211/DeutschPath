package com.deutschpath.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.tutor.LlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The Gemini adapter against a local fake Interactions API (no network, no key). */
class GeminiClientTest {
  final ObjectMapper json = new ObjectMapper();
  HttpServer server;
  final List<JsonNode> bodies = new CopyOnWriteArrayList<>();
  final List<String> keys = new CopyOnWriteArrayList<>();
  final List<String> paths = new CopyOnWriteArrayList<>();
  final ConcurrentLinkedDeque<Object[]> replies = new ConcurrentLinkedDeque<>(); // {status, contentType, body}
  GeminiClient client;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1beta/interactions", ex -> {
      bodies.add(json.readTree(ex.getRequestBody()));
      keys.add(ex.getRequestHeaders().getFirst("x-goog-api-key"));
      paths.add(ex.getRequestURI().toString());
      Object[] r = replies.isEmpty() ? new Object[] {500, "application/json", "{}"} : replies.poll();
      byte[] b = ((String) r[2]).getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", (String) r[1]);
      ex.sendResponseHeaders((int) r[0], b.length);
      try (OutputStream os = ex.getResponseBody()) {
        os.write(b);
      }
    });
    server.start();
    AiProperties.Gemini cfg = new AiProperties.Gemini("test-key",
        "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta", "2026-05-20",
        "gemini-main", "gemini-light", "", Duration.ofSeconds(5), 2);
    client = new GeminiClient(cfg, json, 1);
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  void reply(int status, String body) {
    replies.add(new Object[] {status, "application/json", body});
  }

  static String interaction(String text, String status) {
    return """
        {"id":"v1_x","model":"gemini-main","status":"%s","steps":[
          {"type":"thought","content":[{"type":"text","text":"hidden reasoning"}]},
          {"type":"model_output","content":[{"type":"text","text":%s}]}],
         "usage":{"total_input_tokens":120,"total_output_tokens":30,"total_thought_tokens":10,"total_cached_tokens":20}}
        """.formatted(status, new ObjectMapper().valueToTree(text).toString());
  }

  StructuredAi.Request jsonRequest() {
    return new StructuredAi.Request(StructuredAi.Tier.STANDARD, "instructions", "input text", List.of(),
        Schema.object(Schema.props("german", Schema.string("x"))), 200);
  }

  @Test
  void structuredRequestIsPrivateTypedAndParsed() {
    reply(200, interaction("{\"german\":\"danke\"}", "completed"));
    StructuredAi.Result r = client.generate(jsonRequest());

    assertThat(r.json().get("german").asText()).isEqualTo("danke");
    assertThat(r.inputTokens()).isEqualTo(120);
    assertThat(r.outputTokens()).isEqualTo(40); // thinking tokens are billed as output
    assertThat(r.truncated()).isFalse();
    JsonNode body = bodies.get(0);
    assertThat(body.get("store").asBoolean()).isFalse();
    assertThat(body.get("model").asText()).isEqualTo("gemini-main");
    assertThat(body.get("system_instruction").asText()).isEqualTo("instructions");
    assertThat(body.at("/response_format/mime_type").asText()).isEqualTo("application/json");
    assertThat(body.at("/response_format/schema/properties/german/type").asText()).isEqualTo("string");
    assertThat(body.at("/generation_config/max_output_tokens").asInt()).isEqualTo(200);
    assertThat(body.at("/generation_config/thinking_level").isMissingNode()).isTrue();
    assertThat(keys.get(0)).isEqualTo("test-key");
  }

  @Test
  void lightTierUsesTheLightModelAndAudioIsSentInline() {
    reply(200, interaction("{\"german\":\"x\"}", "completed"));
    client.generate(new StructuredAi.Request(StructuredAi.Tier.LIGHT, "i", "t",
        List.of(new StructuredAi.Media("audio/wav", new byte[] {1, 2, 3})), Map.of("type", "object"), 50));
    JsonNode body = bodies.get(0);
    assertThat(body.get("model").asText()).isEqualTo("gemini-light");
    assertThat(body.at("/input/1/type").asText()).isEqualTo("audio");
    assertThat(body.at("/input/1/mime_type").asText()).isEqualTo("audio/wav");
    assertThat(body.at("/input/1/data").asText()).isEqualTo("AQID");
  }

  @Test
  void nonJsonOrFencedOutputIsHandled() {
    reply(200, interaction("```json\n{\"german\":\"bitte\"}\n```", "completed"));
    assertThat(client.generate(jsonRequest()).json().get("german").asText()).isEqualTo("bitte");
    reply(200, interaction("sorry, no json", "incomplete"));
    StructuredAi.Result r = client.generate(jsonRequest());
    assertThat(r.json()).isNull();
    assertThat(r.truncated()).isTrue();
  }

  @Test
  void rateLimitsAndServerErrorsAreRetriedWithinTheLimit() {
    reply(429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}");
    reply(503, "{\"error\":{\"status\":\"UNAVAILABLE\"}}");
    reply(200, interaction("{\"german\":\"ok\"}", "completed"));
    assertThat(client.generate(jsonRequest()).json().get("german").asText()).isEqualTo("ok");
    assertThat(bodies).hasSize(3);
  }

  @Test
  void retriesStopAfterMaxRetries() {
    for (int i = 0; i < 5; i++) reply(503, "{}");
    assertThatThrownBy(() -> client.generate(jsonRequest()))
        .isInstanceOf(LlmClient.LlmException.class)
        .satisfies(e -> assertThat(((LlmClient.LlmException) e).retryable()).isTrue());
    assertThat(bodies).hasSize(3); // 1 + 2 retries
  }

  @Test
  void badRequestsAndKeyErrorsAreNotRetried() {
    reply(400, "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"message\":\"echo of student text\"}}");
    assertThatThrownBy(() -> client.generate(jsonRequest()))
        .satisfies(e -> assertThat(((LlmClient.LlmException) e).retryable()).isFalse());
    reply(401, "{}");
    assertThatThrownBy(() -> client.generate(jsonRequest()))
        .satisfies(e -> assertThat(((LlmClient.LlmException) e).retryable()).isFalse());
    assertThat(bodies).hasSize(2);
  }

  @Test
  void failedInteractionIsReportedAsDeclined() {
    reply(200, interaction("", "failed"));
    assertThatThrownBy(() -> client.generate(jsonRequest())).isInstanceOf(LlmClient.LlmException.class);
  }

  @Test
  void chatSendsHistoryAsStepsAndMapsStatus() {
    reply(200, interaction("Mrigel! ⟦Hallo⟧", "completed"));
    LlmClient.Result r = client.complete(new LlmClient.Request("stable", "context",
        List.of(new LlmClient.Turn(LlmClient.Role.USER, "Salam"),
            new LlmClient.Turn(LlmClient.Role.ASSISTANT, "Ahla"),
            new LlmClient.Turn(LlmClient.Role.USER, "kifech ngoul hello?")), 300));
    assertThat(r.text()).isEqualTo("Mrigel! ⟦Hallo⟧");
    assertThat(r.finish()).isEqualTo(LlmClient.Finish.COMPLETE);
    assertThat(r.inputTokens() + r.cacheReadTokens()).isEqualTo(120);
    JsonNode body = bodies.get(0);
    assertThat(body.get("store").asBoolean()).isFalse();
    assertThat(body.get("system_instruction").asText()).isEqualTo("stable\n\ncontext");
    assertThat(body.at("/input/0/type").asText()).isEqualTo("user_input");
    assertThat(body.at("/input/1/type").asText()).isEqualTo("model_output");
    assertThat(body.at("/input/1/content/0/text").asText()).isEqualTo("Ahla");
    assertThat(body.at("/input/2/content").asText()).isEqualTo("kifech ngoul hello?");

    reply(200, interaction("cut", "incomplete"));
    assertThat(client.complete(new LlmClient.Request("s", "c", List.of(new LlmClient.Turn(LlmClient.Role.USER, "x")), 10)).finish())
        .isEqualTo(LlmClient.Finish.TRUNCATED);
  }

  @Test
  void streamingForwardsOnlyModelOutputText() {
    String sse = String.join("\n",
        "event: interaction.created",
        "data: {\"interaction\":{\"id\":\"v1\",\"status\":\"in_progress\"},\"event_type\":\"interaction.created\"}",
        "",
        "data: {\"index\":0,\"step\":{\"type\":\"thought\"},\"event_type\":\"step.start\"}",
        "data: {\"index\":0,\"delta\":{\"type\":\"text\",\"text\":\"SECRET THOUGHT\"},\"event_type\":\"step.delta\"}",
        "data: {\"index\":0,\"event_type\":\"step.stop\"}",
        "data: {\"index\":1,\"step\":{\"type\":\"model_output\"},\"event_type\":\"step.start\"}",
        "data: {\"index\":1,\"delta\":{\"type\":\"text\",\"text\":\"Guten \"},\"event_type\":\"step.delta\"}",
        "data: {\"index\":1,\"delta\":{\"type\":\"text\",\"text\":\"Tag\"},\"event_type\":\"step.delta\"}",
        "data: {\"interaction\":{\"status\":\"completed\",\"model\":\"gemini-main\",\"usage\":{\"total_input_tokens\":50,\"total_output_tokens\":5}},\"event_type\":\"interaction.completed\"}",
        "data: [DONE]", "");
    replies.add(new Object[] {200, "text/event-stream", sse});
    List<String> deltas = new ArrayList<>();
    LlmClient.Result r = client.stream(new LlmClient.Request("s", "c",
        List.of(new LlmClient.Turn(LlmClient.Role.USER, "hi")), 100), deltas::add);
    assertThat(deltas).containsExactly("Guten ", "Tag");
    assertThat(r.text()).isEqualTo("Guten Tag");
    assertThat(r.outputTokens()).isEqualTo(5);
    assertThat(paths.get(0)).endsWith("?alt=sse");
    assertThat(bodies.get(0).get("stream").asBoolean()).isTrue();
  }

  @Test
  void streamErrorEventBecomesAnException() {
    String sse = "data: {\"error\":{\"code\":\"gateway_timeout\",\"message\":\"x\"},\"event_type\":\"error\"}\n\n";
    replies.add(new Object[] {200, "text/event-stream", sse});
    assertThatThrownBy(() -> client.stream(new LlmClient.Request("s", "c",
        List.of(new LlmClient.Turn(LlmClient.Role.USER, "hi")), 100), t -> {}))
        .isInstanceOf(LlmClient.LlmException.class)
        .satisfies(e -> assertThat(((LlmClient.LlmException) e).retryable()).isTrue());
  }

  static final String GOOD_SSE = String.join("\n",
      "data: {\"index\":0,\"step\":{\"type\":\"model_output\"},\"event_type\":\"step.start\"}",
      "data: {\"index\":0,\"delta\":{\"type\":\"text\",\"text\":\"Hallo\"},\"event_type\":\"step.delta\"}",
      "data: {\"interaction\":{\"status\":\"completed\",\"model\":\"gemini-main\",\"usage\":{\"total_input_tokens\":5,\"total_output_tokens\":1}},\"event_type\":\"interaction.completed\"}",
      "");

  LlmClient.Request chat() {
    return new LlmClient.Request("s", "c", List.of(new LlmClient.Turn(LlmClient.Role.USER, "hi")), 100);
  }

  @Test
  void streamIsRetriedWhenTheProviderFailsBeforeAnyText() {
    reply(503, "{\"error\":{\"status\":\"UNAVAILABLE\"}}");
    replies.add(new Object[] {200, "text/event-stream",
        "data: {\"error\":{\"code\":\"gateway_timeout\"},\"event_type\":\"error\"}\n\n"});
    replies.add(new Object[] {200, "text/event-stream", GOOD_SSE});
    List<String> deltas = new ArrayList<>();
    assertThat(client.stream(chat(), deltas::add).text()).isEqualTo("Hallo");
    assertThat(deltas).containsExactly("Hallo");
    assertThat(bodies).hasSize(3);
  }

  @Test
  void streamIsNotRetriedOnceTextReachedTheStudent() {
    String cut = String.join("\n",
        "data: {\"index\":0,\"step\":{\"type\":\"model_output\"},\"event_type\":\"step.start\"}",
        "data: {\"index\":0,\"delta\":{\"type\":\"text\",\"text\":\"Hal\"},\"event_type\":\"step.delta\"}",
        "data: {\"error\":{\"code\":\"gateway_timeout\"},\"event_type\":\"error\"}", "");
    replies.add(new Object[] {200, "text/event-stream", cut});
    replies.add(new Object[] {200, "text/event-stream", GOOD_SSE});
    List<String> deltas = new ArrayList<>();
    assertThatThrownBy(() -> client.stream(chat(), deltas::add)).isInstanceOf(LlmClient.LlmException.class);
    assertThat(deltas).containsExactly("Hal"); // never a second, duplicated answer
    assertThat(bodies).hasSize(1);
  }

  @Test
  void studentDisconnectIsNotReportedAsAProviderFailure() {
    replies.add(new Object[] {200, "text/event-stream", GOOD_SSE});
    assertThatThrownBy(() -> client.stream(chat(), t -> {
          throw new java.io.UncheckedIOException(new IOException("Broken pipe"));
        }))
        .isInstanceOf(java.io.UncheckedIOException.class)
        .isNotInstanceOf(LlmClient.LlmException.class);
    assertThat(bodies).hasSize(1);
  }
}

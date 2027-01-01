package com.deutschpath.tutor;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gemini text-to-speech through the Interactions API, with the same GEMINI_API_KEY as the rest of
 * the AI features. One multilingual voice reads Derja (Arabic script), French, English and German
 * in the same sentence, so the spoken reply no longer depends on which voices the student's browser
 * has installed. Returns WAV (24 kHz mono 16-bit PCM). Keys and text are never logged.
 */
final class GeminiSpeechClient implements SpeechClient {
  private static final Logger log = LoggerFactory.getLogger(GeminiSpeechClient.class);
  static final String DEFAULT_MODEL = "gemini-3.8-flash-lite-tts";
  static final String DEFAULT_VOICE = "Sulafat";
  /** Delivery only (tone, pace, pronunciation); the transcript itself is read verbatim. */
  static final String STYLE =
      "Warm, patient and encouraging teacher talking to a learner. Arabic text is Tunisian Derja: read it "
          + "with a natural Tunisian accent. Read French and English naturally. Pronounce every German word "
          + "and sentence in clear, native standard German, a little slower so the learner can repeat it.";

  private final ObjectMapper json;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private final URI endpoint;
  private final String apiKey;
  private final String apiRevision;
  private final String model;
  private final String voice;
  private final com.deutschpath.ai.GeminiQuota quota;

  GeminiSpeechClient(AiProperties.Gemini gemini, AppProperties.Voice voiceCfg, ObjectMapper json) {
    this(gemini, voiceCfg, json, com.deutschpath.ai.GeminiQuota.unlimited());
  }

  GeminiSpeechClient(AiProperties.Gemini gemini, AppProperties.Voice voiceCfg, ObjectMapper json,
      com.deutschpath.ai.GeminiQuota quota) {
    this.quota = quota;
    this.json = json;
    String base = gemini.baseUrl().endsWith("/") ? gemini.baseUrl().substring(0, gemini.baseUrl().length() - 1) : gemini.baseUrl();
    this.endpoint = URI.create(base + "/interactions");
    this.apiKey = gemini.apiKey();
    this.apiRevision = gemini.apiRevision();
    this.model = voiceCfg == null || blank(voiceCfg.model()) ? DEFAULT_MODEL : voiceCfg.model();
    this.voice = voiceCfg == null || blank(voiceCfg.voiceId()) ? DEFAULT_VOICE : voiceCfg.voiceId();
  }

  @Override
  public boolean available() {
    return true;
  }

  @Override
  public String provider() {
    return "gemini";
  }

  @Override
  public String mimeType() {
    return "audio/wav";
  }

  String model() {
    return model;
  }

  @Override
  public byte[] synthesize(String text) {
    try {
      quota.acquire(model, false); // no room: the browser's own voice reads the text
    } catch (LlmClient.LlmException e) {
      throw new SpeechException(e.getMessage(), e);
    }
    try {
      HttpRequest.Builder req = HttpRequest.newBuilder(endpoint)
          .timeout(Duration.ofSeconds(30))
          .header("Content-Type", "application/json")
          .header("x-goog-api-key", apiKey);
      if (!blank(apiRevision)) req.header("Api-Revision", apiRevision);
      HttpResponse<byte[]> res = http.send(
          req.POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body(text)))).build(),
          HttpResponse.BodyHandlers.ofByteArray());
      if (res.statusCode() / 100 != 2) {
        if (res.statusCode() == 429) quota.throttled(model);
        if (res.statusCode() == 401 || res.statusCode() == 403) {
          log.error("Gemini speech rejected the API key (check GEMINI_API_KEY)");
        } else {
          log.warn("Gemini speech answered HTTP {} (model={})", res.statusCode(), model);
        }
        throw new SpeechException("Speech provider error " + res.statusCode(), null);
      }
      quota.succeeded(model);
      return audio(json.readTree(res.body()));
    } catch (IOException e) {
      throw new SpeechException("Speech provider unreachable", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new SpeechException("Interrupted", e);
    }
  }

  Map<String, Object> body(String text) {
    Map<String, Object> part = new LinkedHashMap<>();
    part.put("type", "text");
    part.put("text", SpeechClient.speakable(text));
    part.put("annotations", List.of(Map.of("type", "speech_metadata", "style", STYLE)));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("model", model);
    body.put("input", List.of(Map.of("type", "user_input", "content", List.of(part))));
    body.put("response_format", Map.of("type", "audio"));
    body.put("generation_config", Map.of("speech_config", List.of(Map.of("voice", voice))));
    body.put("store", false);
    return body;
  }

  /** Last audio part of the model output; raw PCM (no RIFF header) is wrapped into a WAV file. */
  static byte[] audio(JsonNode root) {
    String data = null;
    for (JsonNode step : root.path("steps")) {
      for (JsonNode c : step.path("content")) {
        if ("audio".equals(c.path("type").asText()) && c.hasNonNull("data")) data = c.get("data").asText();
      }
    }
    if (data == null && root.path("output_audio").hasNonNull("data")) data = root.path("output_audio").get("data").asText();
    if (data == null || data.isEmpty()) throw new SpeechException("Speech provider returned no audio", null);
    byte[] bytes = Base64.getDecoder().decode(data);
    boolean riff = bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F';
    return riff ? bytes : wav(bytes, 24000);
  }

  /** 44-byte RIFF header around mono 16-bit little-endian PCM. */
  static byte[] wav(byte[] pcm, int sampleRate) {
    ByteBuffer b = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
    b.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(36 + pcm.length)
        .put("WAVE".getBytes(java.nio.charset.StandardCharsets.US_ASCII))
        .put("fmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(16)
        .putShort((short) 1).putShort((short) 1).putInt(sampleRate).putInt(sampleRate * 2)
        .putShort((short) 2).putShort((short) 16)
        .put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(pcm.length).put(pcm);
    return b.array();
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }
}

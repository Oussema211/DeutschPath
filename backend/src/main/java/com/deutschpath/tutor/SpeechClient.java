package com.deutschpath.tutor;

import com.deutschpath.common.config.AppProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Provider-independent text-to-speech port for the AI teacher's spoken replies (MP3, or WAV for Gemini).
 * Without a configured provider the frontend falls back to the browser's built-in voices.
 */
public interface SpeechClient {

  boolean available();

  String provider();

  /** @throws SpeechException on provider/network failure */
  byte[] synthesize(String text);

  /** Media type of {@link #synthesize} output. */
  default String mimeType() {
    return "audio/mpeg";
  }

  class SpeechException extends RuntimeException {
    public SpeechException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  /**
   * The tutor marks German as ⟦…⟧. Speech engines must not read the brackets; German stays inline so
   * multilingual voices switch pronunciation from context.
   */
  static String speakable(String text) {
    return text.replace("⟦", "").replace("⟧", "").replaceAll("\\s+", " ").strip();
  }

  /** Null object: the browser speaks instead. */
  final class Unavailable implements SpeechClient {
    @Override
    public boolean available() {
      return false;
    }

    @Override
    public String provider() {
      return "browser";
    }

    @Override
    public byte[] synthesize(String text) {
      throw new SpeechException("No speech provider configured", null);
    }
  }

  /** Shared HTTP plumbing for the REST-based providers. Keys and text are never logged. */
  abstract class HttpSpeechClient implements SpeechClient {
    private static final Logger log = LoggerFactory.getLogger(HttpSpeechClient.class);
    protected static final ObjectMapper JSON = new ObjectMapper();
    protected final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    protected final AppProperties.Voice cfg;

    protected HttpSpeechClient(AppProperties.Voice cfg) {
      this.cfg = cfg;
    }

    @Override
    public boolean available() {
      return true;
    }

    protected byte[] post(HttpRequest.Builder request, Map<String, Object> body) {
      try {
        HttpResponse<byte[]> res =
            http.send(
                request
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .header("Accept", "audio/mpeg")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body)))
                    .build(),
                HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() / 100 != 2) {
          if (res.statusCode() == 401 || res.statusCode() == 403) {
            log.error("Speech provider {} rejected the API key (check VOICE_API_KEY)", provider());
          } else {
            log.warn("Speech provider {} answered HTTP {}", provider(), res.statusCode());
          }
          throw new SpeechException("Speech provider error " + res.statusCode(), null);
        }
        return res.body();
      } catch (IOException e) {
        throw new SpeechException("Speech provider unreachable", e);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new SpeechException("Interrupted", e);
      }
    }

    protected static String or(String value, String fallback) {
      return value == null || value.isBlank() ? fallback : value;
    }
  }

  /**
   * ElevenLabs. Default model eleven_flash_v2_5: ~75 ms latency, multilingual (Arabic + German in one
   * utterance). eleven_multilingual_v2 sounds richer but is slower.
   */
  final class ElevenLabs extends HttpSpeechClient {
    static final String DEFAULT_VOICE = "EXAVITQu4vr4xnSDxMaL";

    public ElevenLabs(AppProperties.Voice cfg) {
      super(cfg);
    }

    @Override
    public String provider() {
      return "elevenlabs";
    }

    @Override
    public byte[] synthesize(String text) {
      String voice = URLEncoder.encode(or(cfg.voiceId(), DEFAULT_VOICE), StandardCharsets.UTF_8);
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("text", speakable(text));
      body.put("model_id", or(cfg.model(), "eleven_flash_v2_5"));
      body.put("voice_settings", Map.of("stability", 0.5, "similarity_boost", 0.75, "speed", 0.95));
      return post(
          HttpRequest.newBuilder(
                  URI.create("https://api.elevenlabs.io/v1/text-to-speech/" + voice + "?output_format=mp3_44100_128"))
              .header("xi-api-key", cfg.apiKey()),
          body);
    }
  }

  /** OpenAI speech (gpt-4o-mini-tts), steered to a Tunisian teacher with native German pronunciation. */
  final class OpenAi extends HttpSpeechClient {
    static final String INSTRUCTIONS =
        "You are a warm, patient Tunisian teacher of German. Speak the Arabic parts in Tunisian Derja "
            + "with a natural Tunisian accent. Pronounce every German word and sentence with clear, native "
            + "standard German pronunciation, slightly slower so a learner can repeat it. Friendly, encouraging tone.";

    public OpenAi(AppProperties.Voice cfg) {
      super(cfg);
    }

    @Override
    public String provider() {
      return "openai";
    }

    @Override
    public byte[] synthesize(String text) {
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("model", or(cfg.model(), "gpt-4o-mini-tts"));
      body.put("voice", or(cfg.voiceId(), "coral"));
      body.put("input", speakable(text));
      body.put("instructions", INSTRUCTIONS);
      body.put("response_format", "mp3");
      return post(
          HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/audio/speech"))
              .header("Authorization", "Bearer " + cfg.apiKey()),
          body);
    }
  }
}

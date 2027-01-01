package com.deutschpath.tutor;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.privacy.PiiRedactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the LLM adapter. Without a configured provider + key, the tutor reports itself unavailable. */
@Configuration
class TutorConfig {
  private static final Logger log = LoggerFactory.getLogger(TutorConfig.class);

  // Not @Primary: the adapters are exposed through single-interface views (chatView), so this is the
  // only LlmClient in production, and a test's @Primary fake must win whatever the registration order.
  @Bean
  @ConditionalOnMissingBean(LlmClient.class)
  LlmClient llmClient(
      AppProperties props,
      com.deutschpath.ai.GeminiHolder gemini,
      com.deutschpath.ai.GeminiQuota quota,
      com.deutschpath.common.config.AiProperties ai,
      com.fasterxml.jackson.databind.ObjectMapper json,
      @org.springframework.beans.factory.annotation.Value("${app.tutor.gemini-model:}") String tutorModel) {
    AppProperties.Tutor cfg = props.tutor();
    if (cfg.configured() && "anthropic".equalsIgnoreCase(cfg.provider())) {
      log.info("AI tutor enabled (provider=anthropic, model={})", cfg.model());
      return chatView(new AnthropicLlmClient(cfg));
    }
    // Gemini is used whenever GEMINI_API_KEY is set and Anthropic is not explicitly configured.
    if (gemini.client() != null) {
      if (tutorModel != null && !tutorModel.isBlank() && !tutorModel.equals(gemini.client().model())) {
        // Stronger model for the teacher, failing fast (no retries, short timeout) so a busy
        // free-tier model falls back to the regular one instead of making the student wait.
        var g = ai.gemini();
        var strong = new com.deutschpath.ai.GeminiClient(
            new com.deutschpath.common.config.AiProperties.Gemini(
                g.apiKey(), g.baseUrl(), g.apiRevision(), tutorModel, g.lightModel(), g.thinkingLevel(),
                java.time.Duration.ofSeconds(12), 0),
            json, quota);
        log.info("AI tutor enabled (provider=gemini, model={}, fallback={})", tutorModel, gemini.client().model());
        return chatView(new FallbackLlmClient(strong, gemini.client(), java.time.Clock.systemUTC()));
      }
      log.info("AI tutor enabled (provider=gemini, model={})", gemini.client().model());
      return chatView(gemini.client());
    }
    if (cfg.configured()) log.warn("Unknown TUTOR_PROVIDER '{}'; AI tutor disabled.", cfg.provider());
    else log.info("AI tutor disabled (no provider/API key configured).");
    return new UnavailableLlmClient();
  }

  /**
   * A view that is ONLY an LlmClient. The GeminiClient object also implements StructuredAi (which
   * AiConfig exposes through its own view); exposing the raw object here would make StructuredAi
   * injection points ambiguous as soon as GEMINI_API_KEY is set.
   *
   * <p>It is also the privacy boundary of every tutor and memory call: the student context and all
   * conversation turns pass through {@link PiiRedactor} before reaching the provider. The fixed
   * instructions contain no personal data and are sent unchanged (cacheable prefix).
   */
  static LlmClient chatView(LlmClient c) {
    return new LlmClient() {
      @Override
      public boolean available() {
        return c.available();
      }

      @Override
      public String provider() {
        return c.provider();
      }

      @Override
      public String model() {
        return c.model();
      }

      @Override
      public Result complete(Request request) {
        return c.complete(redacted(request));
      }

      @Override
      public Result stream(Request request, java.util.function.Consumer<String> onText) {
        return c.stream(redacted(request), onText);
      }
    };
  }

  static LlmClient.Request redacted(LlmClient.Request r) {
    return new LlmClient.Request(
        r.stableInstructions(),
        PiiRedactor.redact(r.studentContext()),
        r.turns().stream().map(t -> new LlmClient.Turn(t.role(), PiiRedactor.redact(t.text()))).toList(),
        r.maxOutputTokens());
  }

  @Bean
  @ConditionalOnMissingBean(SpeechClient.class)
  SpeechClient speechClient(
      AppProperties props,
      com.deutschpath.common.config.AiProperties ai,
      com.deutschpath.ai.GeminiQuota quota,
      com.fasterxml.jackson.databind.ObjectMapper json) {
    AppProperties.Voice cfg = props.voice();
    String provider = cfg == null || cfg.provider() == null || cfg.provider().isBlank()
        ? "auto" : cfg.provider().toLowerCase(java.util.Locale.ROOT);
    // Gemini speaks Derja, French, English and German with one voice and reuses GEMINI_API_KEY:
    // the default ("auto") whenever that key is set, so no browser voice pack is needed.
    if ("gemini".equals(provider) || "auto".equals(provider)) {
      if (ai.geminiConfigured()) {
        GeminiSpeechClient gemini = new GeminiSpeechClient(ai.gemini(), cfg, json, quota);
        log.info("Tutor voice enabled (provider=gemini, model={})", gemini.model());
        return gemini;
      }
      if ("gemini".equals(provider)) log.warn("VOICE_PROVIDER=gemini but GEMINI_API_KEY is not set; using browser voices.");
      else log.info("Tutor voice: browser speech synthesis (no GEMINI_API_KEY or VOICE_PROVIDER configured).");
      return new SpeechClient.Unavailable();
    }
    if (cfg != null && cfg.configured()) {
      switch (cfg.provider().toLowerCase(java.util.Locale.ROOT)) {
        case "elevenlabs" -> {
          log.info("Tutor voice enabled (provider=elevenlabs)");
          return new SpeechClient.ElevenLabs(cfg);
        }
        case "openai" -> {
          log.info("Tutor voice enabled (provider=openai)");
          return new SpeechClient.OpenAi(cfg);
        }
        default -> log.warn("Unknown VOICE_PROVIDER '{}'; using browser voices.", cfg.provider());
      }
    } else {
      log.info("Tutor voice: browser speech synthesis (no VOICE_PROVIDER configured).");
    }
    return new SpeechClient.Unavailable();
  }

  /** Null-object adapter: the rest of the app works; the tutor says it is unavailable. */
  static final class UnavailableLlmClient implements LlmClient {
    @Override
    public boolean available() {
      return false;
    }

    @Override
    public String provider() {
      return "none";
    }

    @Override
    public String model() {
      return null;
    }

    @Override
    public Result complete(Request request) {
      throw new LlmException("AI tutor is not configured", false, null);
    }
  }
}

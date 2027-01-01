package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.privacy.PiiRedactor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provider selection for the AI features. With GEMINI_API_KEY set (and app.ai.enabled), Gemini
 * serves the structured features and, unless TUTOR_PROVIDER=anthropic is configured, the tutor.
 */
@Configuration
class AiConfig {
  private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

  /** The shared Gemini adapter, or null-object behaviour via {@link GeminiHolder#client()} = null. */
  @Bean
  GeminiHolder geminiHolder(AiProperties props, ObjectMapper json, GeminiQuota quota) {
    if (props.geminiConfigured()) {
      log.info("Gemini enabled (model={}, light model={})", props.gemini().model(), props.gemini().lightModel());
      return new GeminiHolder(new GeminiClient(props.gemini(), json, quota));
    }
    log.info(props.enabled() ? "AI features disabled (no GEMINI_API_KEY)." : "AI features disabled (app.ai.enabled=false).");
    return new GeminiHolder(null);
  }

  // Not @Primary: it is the only StructuredAi in production, and a test that registers its own
  // @Primary fake must win even when this definition is registered first (in a regular
  // @Configuration, @ConditionalOnMissingBean depends on registration order).
  @Bean
  @ConditionalOnMissingBean(StructuredAi.class)
  StructuredAi structuredAi(GeminiHolder gemini) {
    GeminiClient c = gemini.client();
    if (c == null) return new StructuredAi.Unavailable();
    return structuredView(c);
  }

  /**
   * A view that is ONLY a StructuredAi: the GeminiClient object itself also implements the tutor's
   * LlmClient, and registering it here would make every LlmClient injection point ambiguous.
   *
   * <p>It is also the privacy boundary of every structured AI call (writing, grading, placement,
   * practice, speaking): the per-request input passes through {@link PiiRedactor}. Audio cannot be
   * redacted; recordings are sent with store=false and never persisted.
   */
  static StructuredAi structuredView(StructuredAi c) {
    return new StructuredAi() {
      @Override
      public boolean available() {
        return c.available();
      }

      @Override
      public String provider() {
        return c.provider();
      }

      @Override
      public String model(Tier tier) {
        return c.model(tier);
      }

      @Override
      public Result generate(Request request) {
        return c.generate(new Request(request.tier(), request.instructions(), PiiRedactor.redact(request.input()),
            request.media(), request.schema(), request.maxOutputTokens()));
      }
    };
  }
}

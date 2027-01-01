package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;

import com.deutschpath.ai.GeminiClient;
import com.deutschpath.ai.StructuredAi;
import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.config.AppProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the real provider configuration (AiConfig + TutorConfig, real application.yml). The other
 * tests replace these beans with fakes, which hid a startup failure: with GEMINI_API_KEY set, the
 * same GeminiClient was both the StructuredAi and the LlmClient bean, so injection was ambiguous.
 */
class AiProviderWiringTest {

  @Configuration
  @EnableConfigurationProperties({AppProperties.class, AiProperties.class})
  static class Props {}

  private ApplicationContextRunner runner() throws ClassNotFoundException {
    return new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withBean(ObjectMapper.class)
        .withBean(com.deutschpath.ai.GeminiQuota.class, com.deutschpath.ai.GeminiQuota::unlimited)
        .withUserConfiguration(Props.class, Class.forName("com.deutschpath.ai.AiConfig"), TutorConfig.class)
        .withPropertyValues("app.jwt.secret=test-secret-test-secret-test-secret-test-secret-0123456789");
  }

  @Test
  void geminiKeyGivesOneUnambiguousClientForTutorAndStructuredFeatures() throws Exception {
    runner()
        .withPropertyValues("app.ai.gemini.api-key=test-key", "app.tutor.provider=none")
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          LlmClient tutor = ctx.getBean(LlmClient.class);
          StructuredAi structured = ctx.getBean(StructuredAi.class);
          assertThat(tutor).isNotInstanceOf(StructuredAi.class);
          assertThat(structured).isNotInstanceOf(LlmClient.class);
          assertThat(tutor.provider()).isEqualTo("gemini");
          assertThat(tutor.available()).isTrue();
          assertThat(structured.available()).isTrue();
          // VOICE_PROVIDER defaults to auto: the same key gives a multilingual server voice.
          assertThat(ctx.getBean(SpeechClient.class).provider()).isEqualTo("gemini");
          assertThat(ctx.getBean(SpeechClient.class).mimeType()).isEqualTo("audio/wav");
        });
  }

  @Test
  void voiceProviderNoneKeepsBrowserVoicesEvenWithAGeminiKey() throws Exception {
    runner()
        .withPropertyValues("app.ai.gemini.api-key=test-key", "app.voice.provider=none")
        .run(ctx -> assertThat(ctx.getBean(SpeechClient.class).available()).isFalse());
  }

  @Test
  void withoutKeyEverythingReportsUnavailable() throws Exception {
    runner()
        .withPropertyValues("app.ai.gemini.api-key=", "app.tutor.provider=none")
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          assertThat(ctx.getBean(LlmClient.class).available()).isFalse();
          assertThat(ctx.getBean(StructuredAi.class)).isNotInstanceOf(GeminiClient.class);
          assertThat(ctx.getBean(SpeechClient.class).provider()).isEqualTo("browser");
        });
  }
}

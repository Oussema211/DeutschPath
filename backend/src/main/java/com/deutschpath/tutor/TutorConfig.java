package com.deutschpath.tutor;

import com.deutschpath.common.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the LLM adapter. Without a configured provider + key, the tutor reports itself unavailable. */
@Configuration
class TutorConfig {
  private static final Logger log = LoggerFactory.getLogger(TutorConfig.class);

  @Bean
  @ConditionalOnMissingBean(LlmClient.class)
  LlmClient llmClient(AppProperties props) {
    AppProperties.Tutor cfg = props.tutor();
    if (cfg.configured() && "anthropic".equalsIgnoreCase(cfg.provider())) {
      log.info("AI tutor enabled (provider=anthropic, model={})", cfg.model());
      return new AnthropicLlmClient(cfg);
    }
    if (cfg.configured()) log.warn("Unknown TUTOR_PROVIDER '{}'; AI tutor disabled.", cfg.provider());
    else log.info("AI tutor disabled (no provider/API key configured).");
    return new UnavailableLlmClient();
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

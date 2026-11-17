package com.deutschpath.exercise;

import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Default: no automatic evaluation, free-text answers wait for review. */
@Configuration
class AnswerEvaluatorConfig {
  @Bean
  @ConditionalOnMissingBean(AnswerEvaluator.class)
  AnswerEvaluator unavailableAnswerEvaluator() {
    return new AnswerEvaluator() {
      @Override
      public Optional<Verdict> evaluate(Request request) {
        return Optional.empty();
      }

      @Override
      public boolean available() {
        return false;
      }
    };
  }
}

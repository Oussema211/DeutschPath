package com.deutschpath;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * DeutschPath API — modular monolith.
 *
 * <p>Each top-level package is a module with its own entities, repositories, services and
 * controllers: auth, user, curriculum, exercise, progress, vocabulary, tutor, notification, admin.
 * Modules collaborate through services; a module never uses another module's repositories.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class DeutschPathApplication {
  public static void main(String[] args) {
    SpringApplication.run(DeutschPathApplication.class, args);
  }
}

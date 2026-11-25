package com.deutschpath.support;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base for integration tests: full Spring context against a real PostgreSQL 17, migrated by Flyway
 * from scratch.
 *
 * <p>By default a Testcontainers PostgreSQL is started (shared by all test classes). When Docker
 * is unavailable, point the suite at an EMPTY, dedicated database instead:
 *
 * <pre>IT_DB_URL=jdbc:postgresql://localhost:5433/deutschpath_it IT_DB_USER=… IT_DB_PASSWORD=… mvn test</pre>
 *
 * Never use your development database for this: the tests create users and content.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(IntegrationTest.Containers.class)
public abstract class IntegrationTest {
  static final String EXTERNAL_URL = System.getenv("IT_DB_URL");

  @DynamicPropertySource
  static void externalDatabase(DynamicPropertyRegistry registry) {
    if (EXTERNAL_URL == null || EXTERNAL_URL.isBlank()) return;
    registry.add("spring.datasource.url", () -> EXTERNAL_URL);
    registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("IT_DB_USER", ""));
    registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("IT_DB_PASSWORD", ""));
  }

  static final class NoExternalDatabase implements Condition {
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
      return EXTERNAL_URL == null || EXTERNAL_URL.isBlank();
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  public static class Containers {
    private static PostgreSQLContainer<?> postgres;

    private static synchronized PostgreSQLContainer<?> shared() {
      if (postgres == null) {
        postgres = new PostgreSQLContainer<>("postgres:17-alpine").withReuse(false);
        postgres.start();
      }
      return postgres;
    }

    @Bean
    @ServiceConnection
    @Conditional(NoExternalDatabase.class)
    PostgreSQLContainer<?> postgres() {
      return shared();
    }
  }
}

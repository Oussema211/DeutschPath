package com.deutschpath.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
    info =
        @Info(
            title = "DeutschPath API",
            version = "v1",
            description =
                "Guided German school API. Authenticate with POST /api/auth/login, then send "
                    + "'Authorization: Bearer <accessToken>'. The refresh token is an HttpOnly cookie."))
@SecurityScheme(name = "bearer", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

  /** One injectable clock so time-dependent logic (tokens, reviews, streaks) is testable. */
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}

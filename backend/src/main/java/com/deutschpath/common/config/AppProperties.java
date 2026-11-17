package com.deutschpath.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Typed application settings. Secrets come from environment variables only. */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
    @Valid @NotNull Jwt jwt,
    @Valid @NotNull Cors cors,
    @Valid @NotNull RefreshCookie refreshCookie,
    @Valid @NotNull Tutor tutor,
    BootstrapAdmin bootstrapAdmin) {

  public record Jwt(
      /* Base64-encoded HMAC key, at least 256 bits. */
      @NotBlank String secret,
      @NotBlank String issuer,
      @NotNull Duration accessTokenTtl,
      @NotNull Duration refreshTokenTtl) {}

  public record Cors(@NotNull List<String> allowedOrigins) {}

  public record RefreshCookie(
      @NotBlank String name, @NotBlank String path, boolean secure, @NotBlank String sameSite) {}

  public record Tutor(
      /* Provider id: "anthropic" or "none". */
      @NotBlank String provider,
      String apiKey,
      @NotBlank String model,
      @NotBlank String baseUrl,
      /* Effort for tutor replies: low | medium | high. Chat does well at low; raise only if measured. */
      @NotBlank String effort,
      @Min(1) int maxOutputTokens,
      @Min(1) int dailyMessageLimit,
      @Min(1) long dailyTokenLimitPerStudent,
      @Min(1) long monthlyTokenBudget,
      @Min(1) int historyMessages,
      @Min(1) int maxMessageChars,
      @NotNull Duration requestTimeout) {
    public boolean configured() {
      return !"none".equalsIgnoreCase(provider) && apiKey != null && !apiKey.isBlank();
    }
  }

  /** Optional: creates the first admin on startup when both values are provided. */
  public record BootstrapAdmin(String email, String password) {
    public boolean enabled() {
      return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
  }
}

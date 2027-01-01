package com.deutschpath.common.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Account-related settings (app.auth.*). */
@Validated
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
    /* Public origin of the web app, used to build links in emails (no trailing slash). */
    @NotBlank String frontendUrl,
    /* Google OAuth 2.0 Web client id. Blank = Google sign-in disabled. */
    String googleClientId,
    /*
     * Development only: keep the last emailed code per address and expose it at
     * GET /api/auth/dev/latest-code. Must stay false in production (it would hand out login codes).
     */
    boolean exposeDevCodes,
    /* Minimum time between two emails of the same kind to the same account (anti mail-bombing). */
    @NotNull Duration emailResendCooldown,
    /* Emails (codes, reset links) one client IP may trigger per 15 minutes. */
    @jakarta.validation.constraints.Min(1) int maxEmailsPerIp,
    /* Contact address on the public privacy and terms pages. Blank = hidden. */
    String supportEmail,
    /* Support phone in international format (+216…), public like the email. Blank = hidden. */
    @jakarta.validation.constraints.Pattern(regexp = "(\\+[0-9 ]{8,20})?") String supportPhone) {

  public boolean googleEnabled() {
    return googleClientId != null && !googleClientId.isBlank();
  }

  public String frontendBase() {
    return frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
  }
}

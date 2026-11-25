package com.deutschpath.common.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Transactional email (app.mail.*): sender identity and SMTP server. Works with any SMTP provider
 * (Brevo, Resend, SendGrid, Mailgun, Gmail with an app password, …).
 */
@Validated
@ConfigurationProperties(prefix = "app.mail")
public record MailProperties(
    @NotBlank String from,
    @NotBlank String fromName,
    /* SMTP host. Blank = no SMTP: emails are written to the log instead of being sent. */
    String smtpHost,
    @Min(1) @Max(65535) int smtpPort,
    String smtpUsername,
    String smtpPassword,
    /* "starttls" (port 587, default), "ssl" (port 465) or "none" (local test servers only). */
    @NotBlank String smtpSecurity,
    /*
     * Only when SMTP is not configured: true prints the full message to the log (codes and links,
     * handy in development); false prints only the recipient and subject.
     */
    boolean logContent) {

  public boolean smtpConfigured() {
    return smtpHost != null && !smtpHost.isBlank();
  }
}

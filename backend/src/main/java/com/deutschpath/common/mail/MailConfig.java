package com.deutschpath.common.mail;

import com.deutschpath.common.config.MailProperties;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Picks the mail transport: SMTP when app.mail.smtp-host is set, otherwise the log. The SMTP
 * sender is kept private to this class (not a bean), so the actuator health check never depends on
 * the mail provider being reachable.
 */
@Configuration
class MailConfig {
  private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

  @Bean(destroyMethod = "shutdown")
  ExecutorService mailExecutor() {
    // Small bounded queue: if the provider is down we drop (and log) rather than exhaust memory.
    return new ThreadPoolExecutor(
        1, 2, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(500),
        r -> {
          Thread t = new Thread(r, "mail-sender");
          t.setDaemon(true);
          return t;
        },
        (r, ex) -> log.error("Mail queue full; an email was dropped"));
  }

  @Bean
  Mailer mailer(MailProperties props, ExecutorService mailExecutor) {
    if (!props.smtpConfigured()) {
      log.warn("SMTP is not configured (SMTP_HOST): emails are written to the log, not sent.");
      return new LogMailer(props.logContent());
    }
    log.info("Email delivery via SMTP {}:{} ({})", props.smtpHost(), props.smtpPort(), props.smtpSecurity());
    return new SmtpMailer(sender(props), props, mailExecutor);
  }

  static JavaMailSenderImpl sender(MailProperties props) {
    JavaMailSenderImpl s = new JavaMailSenderImpl();
    s.setHost(props.smtpHost().trim());
    s.setPort(props.smtpPort());
    s.setUsername(blankToNull(props.smtpUsername()));
    s.setPassword(blankToNull(props.smtpPassword()));
    s.setDefaultEncoding(StandardCharsets.UTF_8.name());
    Properties p = s.getJavaMailProperties();
    p.put("mail.transport.protocol", "smtp");
    p.put("mail.smtp.auth", String.valueOf(blankToNull(props.smtpUsername()) != null));
    p.put("mail.smtp.connectiontimeout", "10000");
    p.put("mail.smtp.timeout", "15000");
    p.put("mail.smtp.writetimeout", "15000");
    switch (props.smtpSecurity().toLowerCase(java.util.Locale.ROOT)) {
      case "ssl" -> {
        p.put("mail.smtp.ssl.enable", "true");
        p.put("mail.smtp.ssl.checkserveridentity", "true");
      }
      case "none" -> {}
      default -> {
        p.put("mail.smtp.starttls.enable", "true");
        p.put("mail.smtp.starttls.required", "true");
        p.put("mail.smtp.ssl.checkserveridentity", "true");
      }
    }
    return s;
  }

  private static String blankToNull(String v) {
    return v == null || v.isBlank() ? null : v;
  }

  /** Development fallback. */
  static final class LogMailer implements Mailer {
    private final boolean logContent;

    LogMailer(boolean logContent) {
      this.logContent = logContent;
    }

    @Override
    public void send(OutgoingEmail email) {
      if (logContent) {
        log.info(
            "\n===== EMAIL (not sent: SMTP not configured) =====\nTo: {}\nSubject: {}\n\n{}\n=================================================",
            email.to(), email.subject(), email.text());
      } else {
        log.info("Email not sent (SMTP not configured): to={} subject=\"{}\"", email.to(), email.subject());
      }
    }

    @Override
    public boolean delivers() {
      return false;
    }
  }

  static final class SmtpMailer implements Mailer {
    private static final int ATTEMPTS = 3;
    private final JavaMailSenderImpl sender;
    private final MailProperties props;
    private final ExecutorService executor;

    SmtpMailer(JavaMailSenderImpl sender, MailProperties props, ExecutorService executor) {
      this.sender = sender;
      this.props = props;
      this.executor = executor;
    }

    @Override
    public void send(OutgoingEmail email) {
      executor.execute(() -> deliver(email));
    }

    @Override
    public boolean delivers() {
      return true;
    }

    private void deliver(OutgoingEmail email) {
      for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
        try {
          MimeMessage msg = sender.createMimeMessage();
          MimeMessageHelper h = new MimeMessageHelper(msg, true, StandardCharsets.UTF_8.name());
          h.setFrom(new InternetAddress(props.from(), props.fromName(), StandardCharsets.UTF_8.name()));
          h.setTo(email.to());
          h.setSubject(email.subject());
          h.setText(email.text(), email.html());
          sender.send(msg);
          return;
        } catch (Exception e) {
          // Never log the body: it contains codes and links.
          log.warn("Email delivery attempt {}/{} failed: {}", attempt, ATTEMPTS, e.getMessage());
          if (attempt < ATTEMPTS) sleep(Duration.ofSeconds(2L * attempt));
        }
      }
      log.error("Email could not be delivered after {} attempts (subject \"{}\")", ATTEMPTS, email.subject());
    }

    private static void sleep(Duration d) {
      try {
        Thread.sleep(d.toMillis());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }
}

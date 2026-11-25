package com.deutschpath.auth;

import com.deutschpath.common.config.AuthProperties;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.common.mail.Mailer;
import com.deutschpath.user.UserAccountService;
import com.deutschpath.user.UserAccountService.Account;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-time tokens sent by email: address confirmation, passwordless sign-in codes, password reset.
 *
 * <ul>
 *   <li>Each email carries a 256-bit link token (stored as SHA-256) and, where useful, a 6-digit
 *       code. A code is only accepted together with the account's email, and failed code attempts
 *       are rate limited, so the 10^6 code space cannot be brute forced.
 *   <li>Issuing a new token invalidates the previous one of the same kind.
 *   <li>A cooldown between emails of the same kind prevents inbox flooding.
 * </ul>
 */
@Service
public class EmailService {
  private static final SecureRandom RANDOM = new SecureRandom();

  public static final String TYPE_CONFIRMATION = "EMAIL_CONFIRMATION";
  public static final String TYPE_LOGIN_CODE = "LOGIN_CODE";
  public static final String TYPE_PASSWORD_RESET = "PASSWORD_RESET";

  public enum Purpose {
    CONFIRMATION(TYPE_CONFIRMATION, Duration.ofHours(24), AuthEmails.Kind.CONFIRMATION, true),
    LOGIN_CODE(TYPE_LOGIN_CODE, Duration.ofMinutes(15), AuthEmails.Kind.LOGIN_CODE, true),
    PASSWORD_RESET(TYPE_PASSWORD_RESET, Duration.ofHours(1), AuthEmails.Kind.PASSWORD_RESET, false);

    final String type;
    final Duration validity;
    final AuthEmails.Kind kind;
    /** Whether the 6-digit code is emailed and accepted (reset works by link only). */
    final boolean usesCode;

    Purpose(String type, Duration validity, AuthEmails.Kind kind, boolean usesCode) {
      this.type = type;
      this.validity = validity;
      this.kind = kind;
      this.usesCode = usesCode;
    }
  }

  private final EmailVerificationTokenRepository tokens;
  private final UserAccountService accounts;
  private final Mailer mailer;
  private final LoginRateLimiter limiter;
  private final AuthProperties props;
  private final Clock clock;

  /** Development only (app.auth.expose-dev-codes): last code per address. */
  private final Map<String, DevCodeEntry> devCodeCache = new ConcurrentHashMap<>();

  public record DevCodeEntry(String email, String code, String token, String type, Instant expiresAt) {}

  public record IssuedToken(String rawToken, String code, Instant expiresAt) {}

  public EmailService(
      EmailVerificationTokenRepository tokens,
      UserAccountService accounts,
      Mailer mailer,
      LoginRateLimiter limiter,
      AuthProperties props,
      Clock clock) {
    this.tokens = tokens;
    this.accounts = accounts;
    this.mailer = mailer;
    this.limiter = limiter;
    this.props = props;
    this.clock = clock;
  }

  /**
   * Issues a token and emails it. Returns empty (and sends nothing) while the cooldown for this
   * account and purpose is running, unless {@code bypassCooldown}.
   */
  @Transactional
  public Optional<IssuedToken> send(Purpose purpose, Account account, boolean bypassCooldown) {
    Instant now = Instant.now(clock);
    if (!bypassCooldown) {
      boolean cooling =
          tokens
              .findFirstByUserIdAndTokenTypeOrderByCreatedAtDesc(account.id(), purpose.type)
              .map(t -> t.getCreatedAt().plus(props.emailResendCooldown()).isAfter(now))
              .orElse(false);
      if (cooling) return Optional.empty();
    }
    tokens.invalidatePreviousForUser(account.id(), purpose.type, now);
    IssuedToken issued = generate(account.id(), purpose, now);

    if (props.exposeDevCodes()) {
      devCodeCache.put(
          normalize(account.email()),
          new DevCodeEntry(account.email(), issued.code(), issued.rawToken(), purpose.type, issued.expiresAt()));
    }
    mailer.send(
        AuthEmails.build(
            purpose.kind,
            accounts.uiLocale(account.id()),
            account.email(),
            account.displayName(),
            link(purpose, issued.rawToken()),
            purpose.usesCode ? issued.code() : null));
    return Optional.of(issued);
  }

  /** Security notice after a password change (no token). */
  public void notifyPasswordChanged(Account account) {
    mailer.send(
        AuthEmails.build(
            AuthEmails.Kind.PASSWORD_CHANGED,
            accounts.uiLocale(account.id()),
            account.email(),
            account.displayName(),
            props.frontendBase() + "/forgot-password",
            null));
  }

  /** Consumes a link token. Throws 400 INVALID_OR_EXPIRED_CODE when unknown, used or expired. */
  @Transactional
  public UUID consumeToken(String rawToken, Purpose purpose) {
    Instant now = Instant.now(clock);
    if (rawToken == null || rawToken.isBlank() || rawToken.length() > 100) throw invalid();
    EmailVerificationToken t =
        tokens
            .findByTokenHash(hash(rawToken.trim()))
            .filter(x -> x.isValid(now) && x.getTokenType().equals(purpose.type))
            .orElseThrow(EmailService::invalid);
    t.markUsed(now);
    return t.getUserId();
  }

  /** Consumes a 6-digit code for the given email. Failed attempts count against the rate limit. */
  @Transactional(noRollbackFor = ApiException.class)
  public UUID consumeCode(String email, String code, Purpose purpose, String clientIp) {
    if (!purpose.usesCode) throw invalid();
    String normalized = normalize(email);
    String limiterKey = "code:" + normalized;
    limiter.checkAllowed(limiterKey, clientIp);

    Instant now = Instant.now(clock);
    String trimmed = code == null ? "" : code.trim();
    Optional<EmailVerificationToken> match =
        trimmed.matches("\\d{6}")
            ? accounts
                .findByEmail(normalized)
                .flatMap(
                    a ->
                        tokens.findFirstByUserIdAndCodeAndTokenTypeAndUsedAtIsNullOrderByCreatedAtDesc(
                            a.id(), trimmed, purpose.type))
                .filter(t -> t.isValid(now))
            : Optional.empty();
    if (match.isEmpty()) {
      limiter.recordFailure(limiterKey, clientIp);
      throw invalid();
    }
    limiter.recordSuccess(limiterKey);
    match.get().markUsed(now);
    return match.get().getUserId();
  }

  public Optional<DevCodeEntry> getDevLatest(String email) {
    if (!props.exposeDevCodes() || email == null) return Optional.empty();
    return Optional.ofNullable(devCodeCache.get(normalize(email)));
  }

  /** Housekeeping: drop tokens that expired more than a week ago. */
  @Scheduled(cron = "0 27 3 * * *")
  @Transactional
  public void purgeExpired() {
    tokens.deleteExpiredBefore(Instant.now(clock).minus(Duration.ofDays(7)));
    devCodeCache.values().removeIf(e -> e.expiresAt().isBefore(Instant.now(clock)));
  }

  private String link(Purpose purpose, String rawToken) {
    String t = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    return switch (purpose) {
      case CONFIRMATION -> props.frontendBase() + "/confirm-email?token=" + t;
      case LOGIN_CODE -> props.frontendBase() + "/confirm-email?mode=login&token=" + t;
      case PASSWORD_RESET -> props.frontendBase() + "/reset-password?token=" + t;
    };
  }

  private IssuedToken generate(UUID userId, Purpose purpose, Instant now) {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    String code = String.valueOf(100000 + RANDOM.nextInt(900000));
    Instant expiresAt = now.plus(purpose.validity);
    tokens.save(new EmailVerificationToken(userId, hash(rawToken), code, purpose.type, expiresAt, now));
    return new IssuedToken(rawToken, code, expiresAt);
  }

  private static ApiException invalid() {
    return ApiException.badRequest(
        "INVALID_OR_EXPIRED_CODE", "This code or link is invalid or has expired. Request a new one.");
  }

  private static String normalize(String email) {
    return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
  }

  static String hash(String raw) {
    if (raw == null) return "";
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}

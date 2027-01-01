package com.deutschpath.auth;

import com.deutschpath.auth.AuthDtos.AuthResponse;
import com.deutschpath.auth.AuthDtos.SessionUser;
import com.deutschpath.auth.EmailService.Purpose;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.user.UserAccountService;
import com.deutschpath.user.UserAccountService.Account;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private static final Logger log = LoggerFactory.getLogger(AuthService.class);

  private final UserAccountService accounts;
  private final AccessTokenService accessTokens;
  private final RefreshTokenService refreshTokens;
  private final LoginRateLimiter limiter;
  private final EmailService emailService;
  private final GoogleTokenVerifier google;

  public AuthService(
      UserAccountService accounts,
      AccessTokenService accessTokens,
      RefreshTokenService refreshTokens,
      LoginRateLimiter limiter,
      EmailService emailService,
      GoogleTokenVerifier google) {
    this.accounts = accounts;
    this.accessTokens = accessTokens;
    this.refreshTokens = refreshTokens;
    this.limiter = limiter;
    this.emailService = emailService;
    this.google = google;
  }

  /** Access response plus the raw refresh token, which the controller puts in a cookie. */
  public record Session(AuthResponse response, RefreshTokenService.Issued refresh) {}

  @Transactional
  public Session register(AuthDtos.RegisterRequest req) {
    Account account = accounts.registerStudent(req.email(), req.password(), req.displayName());
    emailService.send(Purpose.CONFIRMATION, account, true);
    return start(account);
  }

  // ---------------------------------------------------------------- email confirmation

  @Transactional(noRollbackFor = ApiException.class)
  public Session confirmEmail(AuthDtos.ConfirmEmailRequest req, String clientIp) {
    UUID userId = consume(req.token(), req.email(), req.code(), Purpose.CONFIRMATION, clientIp);
    accounts.markEmailVerified(userId);
    return start(active(userId));
  }

  /** Silent for unknown or already-verified addresses (no account enumeration). */
  @Transactional
  public void resendConfirmation(String email) {
    accounts
        .findByEmail(normalize(email))
        .filter(a -> a.enabled() && !a.emailVerified())
        .ifPresent(a -> emailService.send(Purpose.CONFIRMATION, a, false));
  }

  // ---------------------------------------------------------------- passwordless codes

  @Transactional
  public void requestLoginCode(String email) {
    accounts
        .findByEmail(normalize(email))
        .filter(Account::enabled)
        .ifPresent(a -> emailService.send(Purpose.LOGIN_CODE, a, false));
  }

  @Transactional(noRollbackFor = ApiException.class)
  public Session loginWithCode(AuthDtos.LoginWithCodeRequest req, String clientIp) {
    UUID userId = consume(req.token(), req.email(), req.code(), Purpose.LOGIN_CODE, clientIp);
    // Receiving the code proves control of the inbox.
    accounts.markEmailVerified(userId);
    return start(active(userId));
  }

  // ---------------------------------------------------------------- password

  @Transactional(noRollbackFor = ApiException.class)
  public Session login(AuthDtos.LoginRequest req, String clientIp) {
    String email = normalize(req.email());
    limiter.checkAllowed(email, clientIp);
    Account account =
        accounts
            .authenticate(email, req.password())
            .orElseGet(
                () -> {
                  limiter.recordFailure(email, clientIp);
                  throw ApiException.unauthorized(
                      "INVALID_CREDENTIALS", "Email or password is incorrect.");
                });
    limiter.recordSuccess(email);
    return start(account);
  }

  /** Always succeeds from the caller's point of view (no account enumeration). */
  @Transactional
  public void forgotPassword(String email) {
    accounts
        .findByEmail(normalize(email))
        .filter(Account::enabled)
        .ifPresent(a -> emailService.send(Purpose.PASSWORD_RESET, a, false));
  }

  /**
   * Sets a new password from a reset link, signs out every existing session, and starts a new
   * one. The link went to the inbox, so the email counts as verified.
   */
  @Transactional
  public Session resetPassword(AuthDtos.ResetPasswordRequest req) {
    UUID userId = emailService.consumeToken(req.token(), Purpose.PASSWORD_RESET);
    Account account = accounts.setPassword(userId, req.password(), true);
    refreshTokens.revokeAllForUser(userId);
    emailService.notifyPasswordChanged(account);
    return start(account);
  }

  /**
   * Signed-in password change (or first password for a Google account). Other sessions are
   * revoked; the caller gets a fresh session.
   */
  @Transactional
  public Session changePassword(UUID userId, AuthDtos.ChangePasswordRequest req) {
    Account account = accounts.changePassword(userId, req.currentPassword(), req.newPassword());
    refreshTokens.revokeAllForUser(userId);
    emailService.notifyPasswordChanged(account);
    return start(account);
  }

  @Transactional
  public void deleteAccount(UUID userId, AuthDtos.DeleteAccountRequest req) {
    accounts.deleteStudent(userId, req.password(), req.email());
    log.info("A student deleted their account");
  }

  // ---------------------------------------------------------------- Google

  @Transactional
  public Session loginWithGoogle(AuthDtos.GoogleLoginRequest req) {
    GoogleTokenVerifier.GoogleIdentity id = google.verify(req.credential());
    UserAccountService.GoogleLogin result =
        accounts.signInWithGoogle(id.subject(), id.email(), id.name());
    if (result.revokedUnverifiedPassword()) {
      // The unverified password may belong to someone who registered this address first.
      refreshTokens.revokeAllForUser(result.account().id());
      log.info("Google sign-in linked an unverified account; its password and sessions were revoked");
    }
    return start(result.account());
  }

  // ---------------------------------------------------------------- session

  @Transactional(noRollbackFor = ApiException.class)
  public Session refresh(String rawRefreshToken) {
    if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
      throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Session expired. Please sign in again.");
    }
    RefreshTokenService.Issued next = refreshTokens.rotate(rawRefreshToken);
    Account account =
        accounts
            .findActive(next.userId())
            .orElseThrow(
                () -> {
                  refreshTokens.revokeAllForUser(next.userId());
                  return ApiException.unauthorized(
                      "INVALID_REFRESH_TOKEN", "Session expired. Please sign in again.");
                });
    return new Session(toResponse(account), next);
  }

  @Transactional
  public void logout(String rawRefreshToken) {
    refreshTokens.revoke(rawRefreshToken);
  }

  /** Current user (for /me after profile changes). */
  @Transactional(readOnly = true)
  public SessionUser me(UUID userId) {
    return toSessionUser(active(userId));
  }

  private UUID consume(String token, String email, String code, Purpose purpose, String clientIp) {
    if (token != null && !token.isBlank()) return emailService.consumeToken(token, purpose);
    if (email != null && !email.isBlank() && code != null && !code.isBlank()) {
      return emailService.consumeCode(email, code, purpose, clientIp);
    }
    throw ApiException.badRequest("CODE_REQUIRED", "Provide the link token, or your email and the 6-digit code.");
  }

  private Account active(UUID userId) {
    return accounts
        .findActive(userId)
        .orElseThrow(() -> ApiException.forbidden("ACCOUNT_DISABLED", "This account is disabled."));
  }

  private Session start(Account account) {
    return new Session(toResponse(account), refreshTokens.issue(account.id()));
  }

  private AuthResponse toResponse(Account a) {
    AccessTokenService.AccessToken token = accessTokens.issue(a);
    return new AuthResponse(token.value(), "Bearer", token.expiresAt(), toSessionUser(a));
  }

  private static SessionUser toSessionUser(Account a) {
    return new SessionUser(
        a.id(), a.email(), a.displayName(), a.roles(), a.onboardingCompleted(), a.emailVerified(),
        a.hasPassword(), a.googleLinked(), a.uiLocale());
  }

  private static String normalize(String email) {
    return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
  }
}

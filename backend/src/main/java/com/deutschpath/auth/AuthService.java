package com.deutschpath.auth;

import com.deutschpath.auth.AuthDtos.AuthResponse;
import com.deutschpath.auth.AuthDtos.SessionUser;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.user.UserAccountService;
import com.deutschpath.user.UserAccountService.Account;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final UserAccountService accounts;
  private final AccessTokenService accessTokens;
  private final RefreshTokenService refreshTokens;
  private final LoginRateLimiter limiter;

  public AuthService(
      UserAccountService accounts,
      AccessTokenService accessTokens,
      RefreshTokenService refreshTokens,
      LoginRateLimiter limiter) {
    this.accounts = accounts;
    this.accessTokens = accessTokens;
    this.refreshTokens = refreshTokens;
    this.limiter = limiter;
  }

  /** Access response plus the raw refresh token, which the controller puts in a cookie. */
  public record Session(AuthResponse response, RefreshTokenService.Issued refresh) {}

  @Transactional
  public Session register(AuthDtos.RegisterRequest req) {
    Account account = accounts.registerStudent(req.email(), req.password(), req.displayName());
    return start(account);
  }

  @Transactional
  public Session login(AuthDtos.LoginRequest req, String clientIp) {
    String email = req.email().trim().toLowerCase(Locale.ROOT);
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

  private Session start(Account account) {
    return new Session(toResponse(account), refreshTokens.issue(account.id()));
  }

  private AuthResponse toResponse(Account a) {
    AccessTokenService.AccessToken token = accessTokens.issue(a);
    return new AuthResponse(
        token.value(),
        "Bearer",
        token.expiresAt(),
        new SessionUser(a.id(), a.email(), a.displayName(), a.roles(), a.onboardingCompleted()));
  }
}

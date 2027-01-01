package com.deutschpath.auth;

import com.deutschpath.auth.AuthDtos.AuthResponse;
import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.config.AuthProperties;
import com.deutschpath.common.mail.Mailer;
import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
public class AuthController {
  /** Same answer whether or not the address has an account (no enumeration). */
  private static final AuthDtos.MessageResponse SENT_IF_EXISTS =
      new AuthDtos.MessageResponse(true, "If an account exists for this address, an email is on its way.");

  private final AuthService auth;
  private final EmailService emailService;
  private final LoginRateLimiter limiter;
  private final AuthProperties authProps;
  private final Mailer mailer;
  private final CurrentUser currentUser;
  private final AppProperties.RefreshCookie cookie;

  public AuthController(
      AuthService auth,
      EmailService emailService,
      AppProperties props,
      AuthProperties authProps,
      Mailer mailer,
      CurrentUser currentUser,
      LoginRateLimiter limiter) {
    this.auth = auth;
    this.limiter = limiter;
    this.emailService = emailService;
    this.authProps = authProps;
    this.mailer = mailer;
    this.currentUser = currentUser;
    this.cookie = props.refreshCookie();
  }

  @GetMapping("/config")
  @Operation(summary = "Public sign-in options (Google client id, email delivery)")
  public AuthDtos.AuthConfig config() {
    return new AuthDtos.AuthConfig(
        authProps.googleEnabled() ? authProps.googleClientId() : null, mailer.delivers(),
        blankToNull(authProps.supportEmail()), blankToNull(authProps.supportPhone()));
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  @PostMapping("/register")
  @Operation(summary = "Create a student account and start a session")
  public ResponseEntity<AuthResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest req) {
    return respond(HttpStatus.CREATED, auth.register(req));
  }

  @PostMapping("/login")
  @Operation(summary = "Sign in with email and password")
  public ResponseEntity<AuthResponse> login(
      @Valid @RequestBody AuthDtos.LoginRequest req, HttpServletRequest http) {
    return respond(HttpStatus.OK, auth.login(req, http.getRemoteAddr()));
  }

  @PostMapping("/google")
  @Operation(summary = "Sign in (or sign up) with a Google ID token from Sign in with Google")
  public ResponseEntity<AuthResponse> google(@Valid @RequestBody AuthDtos.GoogleLoginRequest req) {
    return respond(HttpStatus.OK, auth.loginWithGoogle(req));
  }

  @PostMapping("/confirm-email")
  @Operation(summary = "Confirm the email address with the link token, or email + 6-digit code")
  public ResponseEntity<AuthResponse> confirmEmail(
      @Valid @RequestBody AuthDtos.ConfirmEmailRequest req, HttpServletRequest http) {
    return respond(HttpStatus.OK, auth.confirmEmail(req, http.getRemoteAddr()));
  }

  @PostMapping("/resend-confirmation")
  @Operation(summary = "Send the confirmation email again")
  public AuthDtos.MessageResponse resendConfirmation(
      @Valid @RequestBody AuthDtos.EmailRequest req, HttpServletRequest http) {
    limiter.acquire("mail:" + http.getRemoteAddr(), authProps.maxEmailsPerIp());
    auth.resendConfirmation(req.email());
    return SENT_IF_EXISTS;
  }

  @PostMapping("/request-login-code")
  @Operation(summary = "Email a one-time 6-digit sign-in code")
  public AuthDtos.MessageResponse requestLoginCode(
      @Valid @RequestBody AuthDtos.EmailRequest req, HttpServletRequest http) {
    limiter.acquire("mail:" + http.getRemoteAddr(), authProps.maxEmailsPerIp());
    auth.requestLoginCode(req.email());
    return SENT_IF_EXISTS;
  }

  @PostMapping("/login-with-code")
  @Operation(summary = "Sign in with the emailed link token, or email + 6-digit code")
  public ResponseEntity<AuthResponse> loginWithCode(
      @Valid @RequestBody AuthDtos.LoginWithCodeRequest req, HttpServletRequest http) {
    return respond(HttpStatus.OK, auth.loginWithCode(req, http.getRemoteAddr()));
  }

  @PostMapping("/forgot-password")
  @Operation(summary = "Email a password reset link")
  public AuthDtos.MessageResponse forgotPassword(
      @Valid @RequestBody AuthDtos.EmailRequest req, HttpServletRequest http) {
    limiter.acquire("mail:" + http.getRemoteAddr(), authProps.maxEmailsPerIp());
    auth.forgotPassword(req.email());
    return SENT_IF_EXISTS;
  }

  @PostMapping("/reset-password")
  @Operation(summary = "Set a new password from a reset link; signs out all other sessions")
  public ResponseEntity<AuthResponse> resetPassword(
      @Valid @RequestBody AuthDtos.ResetPasswordRequest req) {
    return respond(HttpStatus.OK, auth.resetPassword(req));
  }

  @PostMapping("/change-password")
  @Operation(summary = "Change (or first set) the password of the signed-in user")
  public ResponseEntity<AuthResponse> changePassword(
      @Valid @RequestBody AuthDtos.ChangePasswordRequest req) {
    return respond(HttpStatus.OK, auth.changePassword(currentUser.id(), req));
  }

  @PostMapping("/delete-account")
  @Operation(summary = "Permanently delete my student account and all its data (password, or email for Google accounts)")
  public ResponseEntity<Void> deleteAccount(@Valid @RequestBody AuthDtos.DeleteAccountRequest req) {
    limiter.acquire("delete:" + currentUser.id(), 5);
    auth.deleteAccount(currentUser.id(), req);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, buildCookie("", Duration.ZERO).toString())
        .build();
  }

  @GetMapping("/me")
  @Operation(summary = "The signed-in user")
  public AuthDtos.SessionUser me() {
    return auth.me(currentUser.id());
  }

  @PostMapping("/refresh")
  @Operation(
      summary = "Rotate the refresh cookie and get a new access token",
      description = "204 when no session cookie is present (anonymous visitor); 401 when the cookie is invalid.")
  public ResponseEntity<AuthResponse> refresh(
      @CookieValue(name = "${app.refresh-cookie.name}", required = false) String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) return ResponseEntity.noContent().build();
    return respond(HttpStatus.OK, auth.refresh(refreshToken));
  }

  @PostMapping("/logout")
  @Operation(summary = "Revoke the refresh token and clear the cookie")
  public ResponseEntity<Void> logout(
      @CookieValue(name = "${app.refresh-cookie.name}", required = false) String refreshToken) {
    auth.logout(refreshToken);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, buildCookie("", Duration.ZERO).toString())
        .build();
  }

  /**
   * Development only (app.auth.expose-dev-codes=true): the last emailed code for an address, so
   * flows can be tested without SMTP. Returns 404 when disabled, as if the route did not exist.
   */
  @GetMapping("/dev/latest-code")
  @Operation(hidden = true)
  public ResponseEntity<EmailService.DevCodeEntry> devLatestCode(@RequestParam String email) {
    if (!authProps.exposeDevCodes()) return ResponseEntity.notFound().build();
    return emailService
        .getDevLatest(email)
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.noContent().build());
  }

  private ResponseEntity<AuthResponse> respond(HttpStatus status, AuthService.Session session) {
    Duration maxAge = Duration.between(Instant.now(), session.refresh().expiresAt());
    return ResponseEntity.status(status)
        .header(HttpHeaders.SET_COOKIE, buildCookie(session.refresh().rawToken(), maxAge).toString())
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .body(session.response());
  }

  private ResponseCookie buildCookie(String value, Duration maxAge) {
    return ResponseCookie.from(cookie.name(), value)
        .httpOnly(true)
        .secure(cookie.secure())
        .sameSite(cookie.sameSite())
        .path(cookie.path())
        .maxAge(maxAge)
        .build();
  }
}

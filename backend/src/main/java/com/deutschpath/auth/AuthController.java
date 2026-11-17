package com.deutschpath.auth;

import com.deutschpath.auth.AuthDtos.AuthResponse;
import com.deutschpath.common.config.AppProperties;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
public class AuthController {
  private final AuthService auth;
  private final AppProperties.RefreshCookie cookie;

  public AuthController(AuthService auth, AppProperties props) {
    this.auth = auth;
    this.cookie = props.refreshCookie();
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

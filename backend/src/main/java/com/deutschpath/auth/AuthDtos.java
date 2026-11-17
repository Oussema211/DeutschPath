package com.deutschpath.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class AuthDtos {
  private AuthDtos() {}

  public record RegisterRequest(
      @NotBlank(message = "Email is required.")
          @Email(message = "Enter a valid email address.")
          @Size(max = 254)
          String email,
      @NotBlank(message = "Password is required.")
          @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters.")
          @Pattern(
              regexp = "^(?=.*\\p{L})(?=.*\\d).+$",
              message = "Password must contain at least one letter and one digit.")
          String password,
      @NotBlank(message = "Name is required.") @Size(max = 80) String displayName) {}

  public record LoginRequest(
      @NotBlank(message = "Email is required.") @Size(max = 254) String email,
      @NotBlank(message = "Password is required.") @Size(max = 72) String password) {}

  public record SessionUser(
      UUID id, String email, String displayName, Set<String> roles, boolean onboardingCompleted) {}

  /** The refresh token is never in the body — it travels only in the HttpOnly cookie. */
  public record AuthResponse(
      String accessToken, String tokenType, Instant expiresAt, SessionUser user) {}
}

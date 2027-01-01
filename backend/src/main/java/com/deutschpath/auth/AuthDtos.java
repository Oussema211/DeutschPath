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

  static final String PASSWORD_REGEX = "^(?=.*\\p{L})(?=.*\\d).+$";
  static final String PASSWORD_MIX_MSG = "Password must contain at least one letter and one digit.";
  static final String PASSWORD_LEN_MSG = "Password must be 8 to 72 characters.";

  public record RegisterRequest(
      @NotBlank(message = "Email is required.")
          @Email(message = "Enter a valid email address.")
          @Size(max = 254)
          String email,
      @NotBlank(message = "Password is required.")
          @Size(min = 8, max = 72, message = PASSWORD_LEN_MSG)
          @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MIX_MSG)
          String password,
      @NotBlank(message = "Name is required.") @Size(max = 80) String displayName) {}

  public record LoginRequest(
      @NotBlank(message = "Email is required.") @Size(max = 254) String email,
      @NotBlank(message = "Password is required.") @Size(max = 72) String password) {}

  public record SessionUser(
      UUID id,
      String email,
      String displayName,
      Set<String> roles,
      boolean onboardingCompleted,
      boolean emailVerified,
      boolean hasPassword,
      boolean googleLinked,
      /* fr / en / ar: the account language (interface, lessons, AI teacher, emails). */
      String uiLocale) {}

  /** The refresh token is never in the body — it travels only in the HttpOnly cookie. */
  public record AuthResponse(
      String accessToken, String tokenType, Instant expiresAt, SessionUser user) {}

  /** Either the link token, or the email together with the 6-digit code. */
  public record ConfirmEmailRequest(
      @Size(max = 100) String token,
      @Pattern(regexp = "^\\d{6}$", message = "Code must be 6 digits.") String code,
      @Email @Size(max = 254) String email) {}

  public record EmailRequest(
      @NotBlank(message = "Email is required.")
          @Email(message = "Enter a valid email address.")
          @Size(max = 254)
          String email) {}

  /** Either the link token, or the email together with the 6-digit code. */
  public record LoginWithCodeRequest(
      @Size(max = 100) String token,
      @Email(message = "Enter a valid email address.") @Size(max = 254) String email,
      @Pattern(regexp = "^\\d{6}$", message = "Code must be 6 digits.") String code) {}

  public record GoogleLoginRequest(
      @NotBlank(message = "Google credential is required.") @Size(max = 4096) String credential) {}

  public record ResetPasswordRequest(
      @NotBlank @Size(max = 100) String token,
      @NotBlank(message = "Password is required.")
          @Size(min = 8, max = 72, message = PASSWORD_LEN_MSG)
          @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MIX_MSG)
          String password) {}

  /** currentPassword may be omitted only by accounts that have no password yet (Google). */
  public record ChangePasswordRequest(
      @Size(max = 72) String currentPassword,
      @NotBlank(message = "Password is required.")
          @Size(min = 8, max = 72, message = PASSWORD_LEN_MSG)
          @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MIX_MSG)
          String newPassword) {}

  /** Public sign-in options for the web app. */
  public record AuthConfig(String googleClientId, boolean emailDelivery, String supportEmail, String supportPhone) {}

  /** Password accounts confirm with {@code password}; Google-only accounts by typing {@code email}. */
  public record DeleteAccountRequest(@Size(max = 72) String password, @Size(max = 254) String email) {}

  public record MessageResponse(boolean success, String message) {}
}

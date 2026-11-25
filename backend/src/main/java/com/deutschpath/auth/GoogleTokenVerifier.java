package com.deutschpath.auth;

import com.deutschpath.common.config.AuthProperties;
import com.deutschpath.common.error.ApiException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Verifies Google Identity Services ID tokens (the "credential" returned by the Sign in with Google
 * button): RS256 signature against Google's published keys (cached by Nimbus), issuer, audience =
 * our client id, expiry, and a verified email.
 */
@Component
public class GoogleTokenVerifier {
  private static final Logger log = LoggerFactory.getLogger(GoogleTokenVerifier.class);
  static final String JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
  static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

  public record GoogleIdentity(String subject, String email, String name) {}

  private final AuthProperties props;
  private volatile JwtDecoder decoder;

  @org.springframework.beans.factory.annotation.Autowired
  public GoogleTokenVerifier(AuthProperties props) {
    this.props = props;
  }

  /** For tests: a decoder backed by local keys. */
  GoogleTokenVerifier(AuthProperties props, JwtDecoder decoder) {
    this.props = props;
    this.decoder = decoder;
  }

  public GoogleIdentity verify(String credential) {
    if (!props.googleEnabled()) {
      throw new ApiException(HttpStatus.NOT_FOUND, "GOOGLE_DISABLED", "Google sign-in is not enabled.");
    }
    if (credential == null || credential.isBlank() || credential.length() > 4096) throw rejected();
    Jwt jwt;
    try {
      jwt = decoder().decode(credential.trim());
    } catch (JwtException e) {
      log.info("Google ID token rejected: {}", e.getMessage());
      throw rejected();
    }
    String email = jwt.getClaimAsString("email");
    Object verified = jwt.getClaims().get("email_verified");
    boolean emailVerified = Boolean.TRUE.equals(verified) || "true".equals(String.valueOf(verified));
    if (jwt.getSubject() == null || email == null || !emailVerified) throw rejected();
    String name =
        Optional.ofNullable(jwt.getClaimAsString("given_name"))
            .or(() -> Optional.ofNullable(jwt.getClaimAsString("name")))
            .orElse(null);
    return new GoogleIdentity(jwt.getSubject(), email, name);
  }

  private JwtDecoder decoder() {
    JwtDecoder d = decoder;
    if (d == null) {
      synchronized (this) {
        if (decoder == null) decoder = build(props.googleClientId());
        d = decoder;
      }
    }
    return d;
  }

  static JwtDecoder build(String clientId) {
    NimbusJwtDecoder d =
        NimbusJwtDecoder.withJwkSetUri(JWKS_URI).jwsAlgorithm(SignatureAlgorithm.RS256).build();
    d.setJwtValidator(validator(clientId));
    return d;
  }

  static OAuth2TokenValidator<Jwt> validator(String clientId) {
    OAuth2TokenValidator<Jwt> issuer =
        jwt ->
            jwt.getIssuer() != null && ISSUERS.contains(jwt.getIssuer().toString())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "bad issuer", null));
    OAuth2TokenValidator<Jwt> audience =
        jwt -> {
          List<String> aud = jwt.getAudience();
          return aud != null && aud.contains(clientId)
              ? OAuth2TokenValidatorResult.success()
              : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "bad audience", null));
        };
    return new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), issuer, audience);
  }

  private static ApiException rejected() {
    return ApiException.unauthorized("GOOGLE_TOKEN_INVALID", "Google sign-in failed. Please try again.");
  }
}

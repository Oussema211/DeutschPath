package com.deutschpath.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.common.config.AuthProperties;
import com.deutschpath.common.error.ApiException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Signature and claim checks on Google ID tokens, with a local RSA key in place of Google's. */
class GoogleTokenVerifierTest {
  static final String CLIENT_ID = "client-123.apps.googleusercontent.com";
  static KeyPair keys;
  static KeyPair otherKeys;

  @BeforeAll
  static void keys() throws Exception {
    KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
    g.initialize(2048);
    keys = g.generateKeyPair();
    otherKeys = g.generateKeyPair();
  }

  static AuthProperties props(String clientId) {
    return new AuthProperties("http://localhost:4200", clientId, false, Duration.ZERO, 10, "", "");
  }

  static GoogleTokenVerifier verifier() {
    NimbusJwtDecoder d = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keys.getPublic()).build();
    d.setJwtValidator(GoogleTokenVerifier.validator(CLIENT_ID));
    return new GoogleTokenVerifier(props(CLIENT_ID), d);
  }

  static JWTClaimsSet.Builder claims() {
    Instant now = Instant.now();
    return new JWTClaimsSet.Builder()
        .issuer("https://accounts.google.com")
        .audience(CLIENT_ID)
        .subject("1234567890")
        .issueTime(Date.from(now))
        .expirationTime(Date.from(now.plusSeconds(3600)))
        .claim("email", "amira@gmail.com")
        .claim("email_verified", true)
        .claim("given_name", "Amira");
  }

  static String sign(JWTClaimsSet c, KeyPair kp) throws Exception {
    SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), c);
    jwt.sign(new RSASSASigner(kp.getPrivate()));
    return jwt.serialize();
  }

  @Test
  void acceptsValidToken() throws Exception {
    var id = verifier().verify(sign(claims().build(), keys));
    assertThat(id.subject()).isEqualTo("1234567890");
    assertThat(id.email()).isEqualTo("amira@gmail.com");
    assertThat(id.name()).isEqualTo("Amira");
  }

  @Test
  void rejectsWrongAudience() throws Exception {
    assertRejected(sign(claims().audience("someone-else").build(), keys));
  }

  @Test
  void rejectsWrongIssuer() throws Exception {
    assertRejected(sign(claims().issuer("https://evil.example").build(), keys));
  }

  @Test
  void rejectsExpiredToken() throws Exception {
    Instant past = Instant.now().minus(Duration.ofHours(3));
    assertRejected(
        sign(claims().issueTime(Date.from(past)).expirationTime(Date.from(past.plusSeconds(60))).build(), keys));
  }

  @Test
  void rejectsUnverifiedEmail() throws Exception {
    assertRejected(sign(claims().claim("email_verified", false).build(), keys));
  }

  @Test
  void rejectsForeignSignature() throws Exception {
    assertRejected(sign(claims().build(), otherKeys));
  }

  @Test
  void rejectsGarbage() {
    assertRejected("not-a-jwt");
  }

  @Test
  void disabledWithoutClientId() {
    GoogleTokenVerifier off = new GoogleTokenVerifier(props(""));
    assertThatThrownBy(() -> off.verify("x"))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("code", "GOOGLE_DISABLED");
  }

  private static void assertRejected(String token) {
    assertThatThrownBy(() -> verifier().verify(token))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("code", "GOOGLE_TOKEN_INVALID");
  }
}

package com.deutschpath.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;

class AuthIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired JwtEncoder jwtEncoder;

  private String body(Object o) throws Exception {
    return json.writeValueAsString(o);
  }

  @Test
  void registerCreatesStudentWithHashedPasswordAndHttpOnlyCookie() throws Exception {
    String email = TestAuth.uniqueEmail();
    MockHttpServletResponse res =
        mvc.perform(
                post("/api/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(Map.of("email", email.toUpperCase(), "password", "Passwort123", "displayName", "Lina"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.user.email").value(email))
            .andExpect(jsonPath("$.user.roles[0]").value("STUDENT"))
            .andExpect(jsonPath("$.user.onboardingCompleted").value(false))
            .andExpect(jsonPath("$.refreshToken").doesNotExist())
            .andReturn()
            .getResponse();

    Cookie cookie = res.getCookie("dp_refresh");
    assertThat(cookie).isNotNull();
    assertThat(cookie.isHttpOnly()).isTrue();
    assertThat(cookie.getPath()).isEqualTo("/api/auth");
    assertThat(res.getHeader("Set-Cookie")).contains("SameSite=Strict");

    String hash = jdbc.queryForObject("select password_hash from users where email = ?", String.class, email);
    assertThat(hash).startsWith("$2a$12$").doesNotContain("Passwort123");
    String storedToken =
        jdbc.queryForObject(
            "select token_hash from refresh_tokens t join users u on u.id = t.user_id where u.email = ?",
            String.class,
            email);
    assertThat(storedToken).isNotEqualTo(cookie.getValue()).hasSize(64);
  }

  @Test
  void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(
            post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", s.email().toUpperCase(), "password", "Passwort123", "displayName", "X"))))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
  }

  @Test
  void invalidRegistrationReturnsFieldErrors() throws Exception {
    mvc.perform(
            post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", "not-an-email", "password", "short", "displayName", ""))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors.email").exists())
        .andExpect(jsonPath("$.errors.password").exists())
        .andExpect(jsonPath("$.errors.displayName").exists());
  }

  @Test
  void loginSucceedsWithCorrectPasswordAndFailsGenericallyOtherwise() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", s.email(), "password", "Passwort123"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.id").value(s.userId().toString()));

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", s.email(), "password", "WrongPass1"))))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", "nobody@test.tn", "password", "WrongPass1"))))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
  }

  @Test
  void repeatedFailuresAreRateLimited() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    for (int i = 0; i < LoginRateLimiter.MAX_FAILURES_PER_EMAIL; i++) {
      mvc.perform(
              post("/api/auth/login")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body(Map.of("email", s.email(), "password", "WrongPass1"))))
          .andExpect(status().isUnauthorized());
    }
    // Even the correct password is refused while locked.
    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", s.email(), "password", "Passwort123"))))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
  }

  @Test
  void refreshRotatesTokenAndDetectsReuse() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);

    MockHttpServletResponse first =
        mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andReturn()
            .getResponse();
    Cookie rotated = first.getCookie("dp_refresh");
    assertThat(rotated.getValue()).isNotEqualTo(s.refreshCookie().getValue());

    // Right after the rotation the old token still works: a reload can lose the first response.
    Cookie branch =
        mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie()))
            .andExpect(status().isOk()).andReturn().getResponse().getCookie("dp_refresh");

    jdbc.update(
        "update refresh_tokens set revoked_at = revoked_at - interval '31 seconds' where user_id = ? and revoked_at is not null",
        s.userId());
    // Later, the old token is replayed (e.g. stolen): rejected, and the whole family is revoked …
    mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    // … so the legitimately rotated token no longer works either.
    mvc.perform(post("/api/auth/refresh").cookie(rotated)).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/auth/refresh").cookie(branch)).andExpect(status().isUnauthorized());
  }

  @Test
  void signingOutEndsTheGracePeriod() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    Cookie next =
        mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie()))
            .andExpect(status().isOk()).andReturn().getResponse().getCookie("dp_refresh");
    mvc.perform(post("/api/auth/logout").cookie(next)).andExpect(status().isNoContent());
    mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie())).andExpect(status().isUnauthorized());
  }

  @Test
  void refreshWithoutCookieMeansNoSession() throws Exception {
    mvc.perform(post("/api/auth/refresh")).andExpect(status().isNoContent());
    mvc.perform(post("/api/auth/refresh").cookie(new Cookie("dp_refresh", "forged")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void logoutRevokesRefreshTokenAndClearsCookie() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    MockHttpServletResponse res =
        mvc.perform(post("/api/auth/logout").cookie(s.refreshCookie()))
            .andExpect(status().isNoContent())
            .andReturn()
            .getResponse();
    assertThat(res.getCookie("dp_refresh").getMaxAge()).isZero();
    mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie())).andExpect(status().isUnauthorized());
  }

  @Test
  void expiredAccessTokenIsRejected() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    String expired = token(s.userId(), List.of("STUDENT"), "deutschpath", Instant.now().minusSeconds(60));
    mvc.perform(get("/api/student/profile").header("Authorization", "Bearer " + expired))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void tokenFromAnotherIssuerIsRejected() throws Exception {
    String foreign = token(UUID.randomUUID(), List.of("ADMIN"), "evil", Instant.now().plusSeconds(600));
    mvc.perform(get("/api/admin/students").header("Authorization", "Bearer " + foreign))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void studentCannotReachAdminApi() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(get("/api/admin/students").header("Authorization", s.bearer()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void confirmEmailWithValidCodeMarksUserVerified() throws Exception {
    String email = TestAuth.uniqueEmail();
    mvc.perform(
            post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", email, "password", "Passwort123", "displayName", "Amira"))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.user.emailVerified").value(false));

    String code =
        jdbc.queryForObject(
            "select code from email_verification_tokens t join users u on u.id = t.user_id where u.email = ? and t.token_type = 'EMAIL_CONFIRMATION'",
            String.class,
            email);
    assertThat(code).hasSize(6);

    mvc.perform(
            post("/api/auth/confirm-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", email, "code", code))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.emailVerified").value(true));

    Boolean verified = jdbc.queryForObject("select email_verified from users where email = ?", Boolean.class, email);
    assertThat(verified).isTrue();
  }

  @Test
  void passwordlessEmailLoginCodeFlow() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);

    mvc.perform(
            post("/api/auth/request-login-code")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", s.email()))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true));

    String code =
        jdbc.queryForObject(
            "select code from email_verification_tokens t join users u on u.id = t.user_id where u.email = ? and t.token_type = 'LOGIN_CODE'",
            String.class,
            s.email());
    assertThat(code).hasSize(6);

    mvc.perform(
            post("/api/auth/login-with-code")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", s.email(), "code", code))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.user.email").value(s.email()));
  }

  private String token(UUID sub, List<String> roles, String issuer, Instant exp) {
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(sub.toString())
            .issuedAt(exp.minusSeconds(900))
            .expiresAt(exp)
            .claim("roles", roles)
            .build();
    return jwtEncoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }
}

package com.deutschpath.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Password reset, password change, and the hardening of email codes. */
class AccountRecoveryIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  private MockHttpServletRequestBuilder postJson(String url, Object body) throws Exception {
    return post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  private JsonNode devCode(String email) throws Exception {
    String res =
        mvc.perform(get("/api/auth/dev/latest-code").param("email", email))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return json.readTree(res);
  }

  @Test
  void forgotPasswordAnswersTheSameForUnknownAddresses() throws Exception {
    String known = TestAuth.register(mvc, json).email();
    String a =
        mvc.perform(postJson("/api/auth/forgot-password", Map.of("email", known)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
    String b =
        mvc.perform(postJson("/api/auth/forgot-password", Map.of("email", "nobody-" + known)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
    assertThat(a).isEqualTo(b);
  }

  @Test
  void resetPasswordSetsNewPasswordRevokesSessionsAndIsSingleUse() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(postJson("/api/auth/forgot-password", Map.of("email", s.email())))
        .andExpect(status().isOk());
    JsonNode dev = devCode(s.email());
    assertThat(dev.get("type").asText()).isEqualTo("PASSWORD_RESET");
    String token = dev.get("token").asText();

    mvc.perform(postJson("/api/auth/reset-password", Map.of("token", token, "password", "NeuesPass456")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.user.emailVerified").value(true));

    // The old session is gone.
    mvc.perform(post("/api/auth/refresh").cookie(s.refreshCookie()))
        .andExpect(status().isUnauthorized());
    // Old password no longer works, new one does.
    mvc.perform(postJson("/api/auth/login", Map.of("email", s.email(), "password", "Passwort123")))
        .andExpect(status().isUnauthorized());
    mvc.perform(postJson("/api/auth/login", Map.of("email", s.email(), "password", "NeuesPass456")))
        .andExpect(status().isOk());
    // The link works once.
    mvc.perform(postJson("/api/auth/reset-password", Map.of("token", token, "password", "Anderes789x")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_OR_EXPIRED_CODE"));
  }

  @Test
  void resetPasswordEnforcesPasswordPolicy() throws Exception {
    mvc.perform(postJson("/api/auth/reset-password", Map.of("token", "x", "password", "short")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void changePasswordRequiresCurrentPassword() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(
            postJson("/api/auth/change-password", Map.of("currentPassword", "wrong123x", "newPassword", "NeuesPass456"))
                .header("Authorization", s.bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
    mvc.perform(
            postJson("/api/auth/change-password", Map.of("currentPassword", "Passwort123", "newPassword", "NeuesPass456"))
                .header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.hasPassword").value(true));
    mvc.perform(postJson("/api/auth/login", Map.of("email", s.email(), "password", "NeuesPass456")))
        .andExpect(status().isOk());
  }

  @Test
  void changePasswordNeedsAuthentication() throws Exception {
    mvc.perform(postJson("/api/auth/change-password", Map.of("newPassword", "NeuesPass456")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void codeWithoutEmailIsRefused() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    String code = devCode(s.email()).get("code").asText();
    mvc.perform(postJson("/api/auth/confirm-email", Map.of("code", code)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CODE_REQUIRED"));
  }

  @Test
  void confirmEmailByLinkToken() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    String token = devCode(s.email()).get("token").asText();
    mvc.perform(postJson("/api/auth/confirm-email", Map.of("token", token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.emailVerified").value(true));
  }

  @Test
  void wrongCodesAreRateLimitedPerEmail() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(postJson("/api/auth/request-login-code", Map.of("email", s.email())))
        .andExpect(status().isOk());
    String real = devCode(s.email()).get("code").asText();
    String wrong = real.equals("000000") ? "111111" : "000000";
    for (int i = 0; i < LoginRateLimiter.MAX_FAILURES_PER_EMAIL; i++) {
      mvc.perform(postJson("/api/auth/login-with-code", Map.of("email", s.email(), "code", wrong)).with(fromIp()))
          .andExpect(status().isBadRequest());
    }
    // Even the right code is refused once the limit is reached.
    mvc.perform(postJson("/api/auth/login-with-code", Map.of("email", s.email(), "code", real)).with(fromIp()))
        .andExpect(status().isTooManyRequests());
  }

  /** A dedicated client address, so the per-IP counters shared by other tests are untouched. */
  private static org.springframework.test.web.servlet.request.RequestPostProcessor fromIp() {
    return req -> {
      req.setRemoteAddr("10.20.30.40");
      return req;
    };
  }

  @Test
  void configExposesOnlyPublicSettings() throws Exception {
    mvc.perform(get("/api/auth/config"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.googleClientId").value("test-client-id.apps.googleusercontent.com"))
        .andExpect(jsonPath("$.emailDelivery").value(false));
  }

  @Test
  void meReturnsSessionUser() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(get("/api/auth/me").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(s.email()))
        .andExpect(jsonPath("$.hasPassword").value(true))
        .andExpect(jsonPath("$.googleLinked").value(false));
  }
}

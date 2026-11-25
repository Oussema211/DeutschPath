package com.deutschpath.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Account resolution for Google sign-in. Token verification itself is covered by
 * GoogleTokenVerifierTest; here the verifier is replaced so no network is needed.
 */
class GoogleAuthIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @MockitoBean GoogleTokenVerifier verifier;

  private org.springframework.test.web.servlet.ResultActions google(String credential) throws Exception {
    return mvc.perform(
        post("/api/auth/google")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("credential", credential))));
  }

  @Test
  void firstGoogleSignInCreatesVerifiedStudentWithoutPassword() throws Exception {
    String email = TestAuth.uniqueEmail();
    String sub = UUID.randomUUID().toString();
    when(verifier.verify("cred-new"))
        .thenReturn(new GoogleTokenVerifier.GoogleIdentity(sub, email, "Amira"));

    google("cred-new")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.user.email").value(email))
        .andExpect(jsonPath("$.user.displayName").value("Amira"))
        .andExpect(jsonPath("$.user.emailVerified").value(true))
        .andExpect(jsonPath("$.user.hasPassword").value(false))
        .andExpect(jsonPath("$.user.googleLinked").value(true))
        .andExpect(jsonPath("$.user.onboardingCompleted").value(false))
        .andExpect(jsonPath("$.user.roles[0]").value("STUDENT"));

    // Signing in again resolves the same account by subject.
    google("cred-new").andExpect(status().isOk());
    Integer n = jdbc.queryForObject("select count(*) from users where google_subject = ?", Integer.class, sub);
    assertThat(n).isEqualTo(1);

    // No password: password login is refused generically.
    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "irrelevant1"))))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
  }

  @Test
  void googleAccountCanSetFirstPasswordWithoutCurrentOne() throws Exception {
    String email = TestAuth.uniqueEmail();
    when(verifier.verify("cred-setpw"))
        .thenReturn(new GoogleTokenVerifier.GoogleIdentity(UUID.randomUUID().toString(), email, "Sami"));
    var res = google("cred-setpw").andExpect(status().isOk()).andReturn().getResponse();
    TestAuth.Session s = TestAuth.toSession(res, json, email);

    mvc.perform(
            post("/api/auth/change-password")
                .header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("newPassword", "MeinPass123"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.hasPassword").value(true));
  }

  @Test
  void verifiedLocalAccountIsLinkedAndKeepsItsPassword() throws Exception {
    TestAuth.Session local = TestAuth.register(mvc, json);
    jdbc.update("update users set email_verified = true where id = ?", local.userId());
    when(verifier.verify("cred-link"))
        .thenReturn(new GoogleTokenVerifier.GoogleIdentity(UUID.randomUUID().toString(), local.email(), "X"));

    google("cred-link")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.id").value(local.userId().toString()))
        .andExpect(jsonPath("$.user.hasPassword").value(true));
    // The earlier session is still valid.
    mvc.perform(post("/api/auth/refresh").cookie(local.refreshCookie())).andExpect(status().isOk());
  }

  @Test
  void unverifiedLocalAccountLosesPasswordAndSessionsWhenGoogleClaimsIt() throws Exception {
    // Someone registered the victim's address first, with their own password, and never verified it.
    TestAuth.Session squatter = TestAuth.register(mvc, json);
    when(verifier.verify("cred-owner"))
        .thenReturn(new GoogleTokenVerifier.GoogleIdentity(UUID.randomUUID().toString(), squatter.email(), "Owner"));

    google("cred-owner")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.hasPassword").value(false))
        .andExpect(jsonPath("$.user.emailVerified").value(true));

    mvc.perform(post("/api/auth/refresh").cookie(squatter.refreshCookie()))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", squatter.email(), "password", "Passwort123"))))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void disabledAccountCannotSignInWithGoogle() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    jdbc.update("update users set enabled = false where id = ?", s.userId());
    when(verifier.verify("cred-disabled"))
        .thenReturn(new GoogleTokenVerifier.GoogleIdentity(UUID.randomUUID().toString(), s.email(), "X"));
    google("cred-disabled").andExpect(status().isForbidden());
  }

  @Test
  void invalidCredentialIsRejected() throws Exception {
    when(verifier.verify("bad"))
        .thenThrow(ApiException.unauthorized("GOOGLE_TOKEN_INVALID", "Google sign-in failed."));
    google("bad")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("GOOGLE_TOKEN_INVALID"));
  }
}

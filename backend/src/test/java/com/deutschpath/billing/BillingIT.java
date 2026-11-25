package com.deutschpath.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Trial, payment proof upload, admin review and the 402 access gate. */
class BillingIT extends IntegrationTest {
  static final UUID L1 = UUID.fromString("40000000-0000-4000-8000-000000000001");
  /** Smallest byte sequence the magic-byte sniffer accepts as PNG. */
  static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R'};

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  TestAuth.Session student() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(post("/api/student/onboarding").header("Authorization", s.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("learningGoal", "WORK", "dailyMinutes", 10, "startLevel", "A0"))))
        .andExpect(status().isOk());
    return s;
  }

  /** Registers a user with the given role id (2 = TEACHER, 3 = ADMIN) and logs in again for a fresh token. */
  TestAuth.Session staff(int roleId) throws Exception {
    String email = TestAuth.uniqueEmail();
    TestAuth.Session s = TestAuth.register(mvc, json, email, "Passwort123");
    jdbc.update("insert into user_roles (user_id, role_id) values (?, ?)", s.userId(), roleId);
    var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", "Passwort123"))))
        .andExpect(status().isOk()).andReturn().getResponse();
    return TestAuth.toSession(res, json, email);
  }

  void setTrialEnd(UUID userId, Instant trialEnd) {
    jdbc.update(
        """
        insert into subscriptions (user_id, trial_ends_at) values (?, ?)
        on conflict (user_id) do update set trial_ends_at = excluded.trial_ends_at, paid_until = null
        """,
        userId, Timestamp.from(trialEnd));
  }

  ResultActions upload(TestAuth.Session s, String method, byte[] proof) throws Exception {
    return mvc.perform(post("/api/billing/payments").header("Authorization", s.bearer())
        .param("method", method).param("months", "1").param("reference", "TX-42")
        .contentType(MediaType.IMAGE_PNG).content(proof));
  }

  UUID pendingId(TestAuth.Session s) throws Exception {
    String body = mvc.perform(get("/api/billing/status").header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return UUID.fromString(json.readTree(body).at("/pending/id").asText());
  }

  Instant paidUntil(UUID userId) {
    return jdbc.queryForObject("select paid_until from subscriptions where user_id = ?", Timestamp.class, userId)
        .toInstant();
  }

  ResultActions admin(TestAuth.Session a, String path, Object body) throws Exception {
    return mvc.perform(post(path).header("Authorization", a.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body)));
  }

  @Test
  void newStudentStartsATrialWithOnlyTheConfiguredMethods() throws Exception {
    TestAuth.Session s = student();
    mvc.perform(get("/api/billing/status").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("TRIAL"))
        .andExpect(jsonPath("$.hasAccess").value(true))
        .andExpect(jsonPath("$.daysLeft").value(7))
        .andExpect(jsonPath("$.priceMillimes").value(49000))
        .andExpect(jsonPath("$.methods.length()").value(1))
        .andExpect(jsonPath("$.methods[0].code").value("FLOUCI"));
    mvc.perform(get("/api/lessons/" + L1 + "/exercises").header("Authorization", s.bearer()))
        .andExpect(status().isOk());
  }

  @Test
  void staffAlwaysHaveAccess() throws Exception {
    TestAuth.Session t = staff(2);
    setTrialEnd(t.userId(), Instant.now().minus(30, ChronoUnit.DAYS));
    mvc.perform(get("/api/billing/status").header("Authorization", t.bearer()))
        .andExpect(jsonPath("$.state").value("STAFF"))
        .andExpect(jsonPath("$.hasAccess").value(true));
  }

  @Test
  void expiredTrialBlocksLessonsUntilAnAdminApprovesThePayment() throws Exception {
    TestAuth.Session s = student();
    setTrialEnd(s.userId(), Instant.now().minus(1, ChronoUnit.DAYS));

    mvc.perform(get("/api/billing/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.state").value("EXPIRED"))
        .andExpect(jsonPath("$.hasAccess").value(false))
        .andExpect(jsonPath("$.daysLeft").value(0));
    mvc.perform(get("/api/lessons/" + L1 + "/exercises").header("Authorization", s.bearer()))
        .andExpect(status().isPaymentRequired())
        .andExpect(jsonPath("$.code").value("SUBSCRIPTION_REQUIRED"));

    // Proof validation: magic bytes are checked, disabled methods refused.
    upload(s, "FLOUCI", "not an image at all".getBytes())
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PROOF"));
    upload(s, "D17", PNG)
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNKNOWN_METHOD"));

    upload(s, "FLOUCI", PNG)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.amountMillimes").value(49000))
        .andExpect(jsonPath("$.reference").value("TX-42"));
    upload(s, "FLOUCI", PNG)
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_PENDING"));
    UUID requestId = pendingId(s);

    // Money decisions are ADMIN-only: neither the student nor a teacher can review.
    TestAuth.Session teacher = staff(2);
    for (TestAuth.Session other : new TestAuth.Session[] {s, teacher}) {
      mvc.perform(get("/api/admin/billing/requests").header("Authorization", other.bearer()))
          .andExpect(status().isForbidden());
      admin(other, "/api/admin/billing/requests/" + requestId + "/approve", Map.of())
          .andExpect(status().isForbidden());
    }

    TestAuth.Session a = staff(3);
    mvc.perform(get("/api/admin/billing/requests").header("Authorization", a.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.id == '" + requestId + "')].email").value(s.email()));
    mvc.perform(get("/api/admin/billing/requests/" + requestId + "/proof").header("Authorization", a.bearer()))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.IMAGE_PNG))
        .andExpect(content().bytes(PNG));

    admin(a, "/api/admin/billing/requests/" + requestId + "/approve", Map.of())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    admin(a, "/api/admin/billing/requests/" + requestId + "/approve", Map.of())
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_REVIEWED"));

    Instant expected = Instant.now().atZone(ZoneOffset.UTC).plusMonths(1).toInstant();
    assertThat(paidUntil(s.userId())).isCloseTo(expected, within(5, ChronoUnit.MINUTES));
    mvc.perform(get("/api/billing/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.state").value("ACTIVE"))
        .andExpect(jsonPath("$.hasAccess").value(true))
        .andExpect(jsonPath("$.pending").doesNotExist());
    mvc.perform(get("/api/lessons/" + L1 + "/exercises").header("Authorization", s.bearer()))
        .andExpect(status().isOk());
    assertThat(jdbc.queryForObject(
            "select count(*) from notifications where user_id = ? and type = 'PAYMENT_APPROVED'", Integer.class, s.userId()))
        .isEqualTo(1);
  }

  @Test
  void rejectionNeedsANoteAndLetsTheStudentTryAgain() throws Exception {
    TestAuth.Session s = student();
    setTrialEnd(s.userId(), Instant.now().minus(1, ChronoUnit.DAYS));
    upload(s, "FLOUCI", PNG).andExpect(status().isCreated());
    UUID requestId = pendingId(s);
    TestAuth.Session a = staff(3);

    admin(a, "/api/admin/billing/requests/" + requestId + "/reject", Map.of())
        .andExpect(status().isBadRequest());
    admin(a, "/api/admin/billing/requests/" + requestId + "/reject", Map.of("note", "Le montant ne correspond pas."))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REJECTED"))
        .andExpect(jsonPath("$.adminNote").value("Le montant ne correspond pas."));

    mvc.perform(get("/api/billing/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.hasAccess").value(false))
        .andExpect(jsonPath("$.pending").doesNotExist());
    mvc.perform(get("/api/billing/payments").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$[0].status").value("REJECTED"))
        .andExpect(jsonPath("$[0].adminNote").value("Le montant ne correspond pas."));
    upload(s, "FLOUCI", PNG).andExpect(status().isCreated());
  }

  @Test
  void payingDuringTheTrialKeepsTheRemainingTrialDays() throws Exception {
    TestAuth.Session s = student();
    Instant trialEnd = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    setTrialEnd(s.userId(), trialEnd);
    upload(s, "FLOUCI", PNG).andExpect(status().isCreated());
    TestAuth.Session a = staff(3);

    admin(a, "/api/admin/billing/requests/" + pendingId(s) + "/approve", Map.of("months", 2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.months").value(2));
    assertThat(paidUntil(s.userId())).isEqualTo(trialEnd.atZone(ZoneOffset.UTC).plusMonths(2).toInstant());
  }

  @Test
  void adminCanGrantFreeDays() throws Exception {
    TestAuth.Session s = student();
    setTrialEnd(s.userId(), Instant.now().minus(1, ChronoUnit.DAYS));
    TestAuth.Session a = staff(3);

    admin(a, "/api/admin/billing/students/" + s.userId() + "/grant", Map.of("days", 0))
        .andExpect(status().isBadRequest());
    admin(a, "/api/admin/billing/students/" + s.userId() + "/grant", Map.of("days", 10))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("ACTIVE"))
        .andExpect(jsonPath("$.daysLeft").value(10));
  }
}

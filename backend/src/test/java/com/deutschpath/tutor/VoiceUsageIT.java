package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The teacher's voice budget is persisted (survives restarts, shared across instances), and the admin
 * AI dashboard reports server-voice characters and live-call seconds next to the token features.
 */
class VoiceUsageIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired VoiceUsage voiceUsage;

  private static LocalDate today() {
    return LocalDate.now(ZoneId.of("Africa/Tunis"));
  }

  @Test
  void reservationsAccumulateAndReleasesGiveCharactersBack() throws Exception {
    UUID user = TestAuth.register(mvc, json).userId();
    LocalDate day = today();

    assertThat(voiceUsage.reserve(user, day, 120)).isEqualTo(120);
    assertThat(voiceUsage.reserve(user, day, 80)).isEqualTo(200);
    voiceUsage.release(user, day, 80);
    assertThat(voiceUsage.reserve(user, day.minusDays(1), 50)).as("days are separate").isEqualTo(50);

    var row = jdbc.queryForMap(
        "select requests, characters from tutor_voice_usage_daily where user_id = ? and usage_date = ?", user, day);
    assertThat(row.get("requests")).isEqualTo(1);
    assertThat(row.get("characters")).isEqualTo(120);

    voiceUsage.release(user, day, 999);
    assertThat(jdbc.queryForObject(
        "select characters from tutor_voice_usage_daily where user_id = ? and usage_date = ?", Integer.class, user, day))
        .as("never negative").isZero();
  }

  @Test
  void adminDashboardReportsVoiceCharactersAndLiveSeconds() throws Exception {
    TestAuth.Session student = TestAuth.register(mvc, json);
    voiceUsage.reserve(student.userId(), today(), 345);
    String conversation = jdbc.queryForObject(
        "insert into tutor_conversations (user_id, title) values (?, 'call') returning id::text", String.class,
        student.userId());
    jdbc.update(
        """
        insert into tutor_live_sessions (user_id, conversation_id, usage_date, reserved_seconds, used_seconds, model, ended_at)
        values (?, ?::uuid, ?, 600, 125, 'm', now())
        """,
        student.userId(), conversation, today());

    mvc.perform(get("/api/admin/ai/usage").header("Authorization", student.bearer())).andExpect(status().isForbidden());

    String email = TestAuth.uniqueEmail();
    TestAuth.Session a = TestAuth.register(mvc, json, email, "Passwort123");
    jdbc.update("insert into user_roles (user_id, role_id) values (?, 3)", a.userId());
    var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("email", email, "password", "Passwort123")))).andReturn().getResponse();
    TestAuth.Session admin = TestAuth.toSession(login, json, email);

    JsonNode report = json.readTree(mvc.perform(get("/api/admin/ai/usage").header("Authorization", admin.bearer()))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    JsonNode voice = feature(report, "VOICE");
    JsonNode live = feature(report, "LIVE");
    // The database is shared by the suite: other tests may add usage, so these are lower bounds.
    assertThat(voice.get("characters").asLong()).isGreaterThanOrEqualTo(345);
    assertThat(voice.get("requests").asLong()).isGreaterThanOrEqualTo(1);
    assertThat(live.get("audioSeconds").asLong()).isGreaterThanOrEqualTo(125);
    assertThat(live.get("requests").asLong()).isGreaterThanOrEqualTo(1);
    // Without configured voice/live prices these rows show usage only.
    assertThat(voice.get("estimatedUsd").asDouble()).isZero();
    assertThat(live.get("estimatedUsd").asDouble()).isZero();
    assertThat(report.get("activeStudents").asLong()).isGreaterThanOrEqualTo(1);
  }

  private static JsonNode feature(JsonNode report, String name) {
    for (JsonNode f : report.get("features")) if (name.equals(f.get("feature").asText())) return f;
    throw new AssertionError("feature " + name + " missing from " + report.get("features"));
  }
}

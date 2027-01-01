package com.deutschpath.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Download and deletion of personal data. */
class PrivacyIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  private void fill(UUID user, String secret) {
    String conversation = jdbc.queryForObject(
        "insert into tutor_conversations (user_id, title) values (?, 'c') returning id::text", String.class, user);
    jdbc.update("insert into tutor_messages (conversation_id, role, content) values (?::uuid, 'STUDENT', ?)", conversation, secret);
    jdbc.update("insert into tutor_live_sessions (user_id, conversation_id, usage_date, reserved_seconds, used_seconds, model) values (?, ?::uuid, current_date, 60, 5, 'm')", user, conversation);
    jdbc.update("insert into study_time_daily (user_id, study_date, seconds, last_ping_at) values (?, current_date, 90, now())", user);
  }

  private ResultActions delete(TestAuth.Session s, String body) throws Exception {
    return mvc.perform(post("/api/auth/delete-account").header("Authorization", s.bearer())
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  @Test
  void exportHoldsOnlyMyDataAndNoSecrets() throws Exception {
    TestAuth.Session me = TestAuth.register(mvc, json);
    TestAuth.Session other = TestAuth.register(mvc, json);
    fill(me.userId(), "my own question");
    fill(other.userId(), "someone else's question");

    String body = mvc.perform(get("/api/student/export").header("Authorization", me.bearer()))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    JsonNode data = json.readTree(body);
    assertThat(data.at("/account/0/email").asText()).isEqualTo(me.email());
    assertThat(data.at("/teacherConversations/0/content").asText()).isEqualTo("my own question");
    assertThat(data.at("/studyTime/0/seconds").asInt()).isEqualTo(90);
    String hash = jdbc.queryForObject("select password_hash from users where id = ?", String.class, me.userId());
    assertThat(body).doesNotContain("someone else", other.email(), hash, "password_hash");
    mvc.perform(get("/api/student/export")).andExpect(status().isUnauthorized());
  }

  @Test
  void deletionNeedsThePasswordAndRemovesEveryLinkedRow() throws Exception {
    TestAuth.Session me = TestAuth.register(mvc, json);
    TestAuth.Session other = TestAuth.register(mvc, json);
    fill(me.userId(), "x");
    fill(other.userId(), "y");

    delete(me, "{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
    delete(me, "{\"password\":\"nope\"}").andExpect(status().isBadRequest());
    delete(me, "{\"password\":\"Passwort123\"}").andExpect(status().isNoContent());

    List<String> tables = jdbc.queryForList(
        "select table_name from information_schema.columns where table_schema = 'public' and column_name = 'user_id'", String.class);
    assertThat(tables).hasSizeGreaterThan(15);
    for (String t : tables) {
      assertThat(jdbc.queryForObject("select count(*) from " + t + " where user_id = ?", Integer.class, me.userId())).as(t).isZero();
    }
    assertThat(jdbc.queryForObject("select count(*) from users where id = ?", Integer.class, me.userId())).isZero();
    mvc.perform(post("/api/auth/refresh").cookie(me.refreshCookie())).andExpect(status().isUnauthorized());
    assertThat(jdbc.queryForObject("select count(*) from tutor_conversations where user_id = ?", Integer.class, other.userId())).isOne();
  }

  @Test
  void googleAccountsConfirmWithTheirEmailAndStaffAreRefused() throws Exception {
    TestAuth.Session google = TestAuth.register(mvc, json);
    jdbc.update("update users set password_hash = null, google_subject = ? where id = ?", "g-" + google.userId(), google.userId());
    delete(google, "{\"email\":\"other@test.tn\"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WRONG_EMAIL"));
    delete(google, "{\"email\":\" " + google.email().toUpperCase() + " \"}").andExpect(status().isNoContent());

    TestAuth.Session staff = TestAuth.register(mvc, json);
    jdbc.update("insert into user_roles (user_id, role_id) values (?, 3)", staff.userId());
    delete(staff, "{\"password\":\"Passwort123\"}").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("STAFF_ACCOUNT"));
  }
}

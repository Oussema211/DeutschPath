package com.deutschpath.games;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Word pool for the games: level filter, nouns filter, auth and the subscription gate. */
class GamesIT extends IntegrationTest {
  static final String L1 = "40000000-0000-4000-8000-000000000001";

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void words() {
    jdbc.update("update lessons set status = 'PUBLISHED' where id = ?::uuid", L1);
    insert("Spielzeugkiste", "die", "NOUN", "A0");
    insert("spielerisch", null, "ADJECTIVE", "A1");
    insert("Spieltheoriemodell", "das", "NOUN", "B2");
  }

  /**
   * The suite shares one database: remove the extra words again, or later suites that complete the
   * sample lesson L1 (LearningJourneyIT) or count non-sample vocabulary (MigrationIT) see them.
   */
  @AfterEach
  void removeWords() {
    // Reviews of these words go with them (ON DELETE CASCADE).
    for (String w : List.of("Spielzeugkiste", "spielerisch", "Spieltheoriemodell")) {
      jdbc.update("delete from vocabulary_items where german = ?", w);
    }
  }

  void insert(String german, String article, String pos, String cefr) {
    jdbc.update(
        """
        insert into vocabulary_items (lesson_id, german, article, part_of_speech, translation_fr, cefr_level)
        select ?::uuid, ?, ?, ?, 'fr', ?
        where not exists (select 1 from vocabulary_items where german = ?)
        """,
        L1, german, article, pos, cefr, german);
  }

  TestAuth.Session student() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(post("/api/student/onboarding").header("Authorization", s.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("learningGoal", "WORK", "dailyMinutes", 10, "startLevel", "A0"))))
        .andExpect(status().isOk());
    return s;
  }

  List<String> germanWords(TestAuth.Session s, String kind) throws Exception {
    String body = mvc.perform(get("/api/games/words").param("kind", kind).param("limit", "80")
            .header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    List<String> out = new ArrayList<>();
    for (JsonNode w : json.readTree(body)) out.add(w.get("german").asText());
    return out;
  }

  @Test
  void poolFollowsTheStudentsLevelAndTheNounsFilter() throws Exception {
    TestAuth.Session s = student();
    List<String> all = germanWords(s, "all");
    assertThat(all).contains("Spielzeugkiste", "spielerisch"); // A0 student also gets A1 words
    assertThat(all).doesNotContain("Spieltheoriemodell"); // never B2 for a beginner

    List<String> nouns = germanWords(s, "nouns");
    assertThat(nouns).contains("Spielzeugkiste").doesNotContain("spielerisch");
  }

  @Test
  void requiresSignInAndAnActiveTrialOrSubscription() throws Exception {
    mvc.perform(get("/api/games/words")).andExpect(status().isUnauthorized());

    TestAuth.Session s = student();
    jdbc.update(
        """
        insert into subscriptions (user_id, trial_ends_at) values (?, ?)
        on conflict (user_id) do update set trial_ends_at = excluded.trial_ends_at, paid_until = null
        """,
        s.userId(), Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)));
    mvc.perform(get("/api/games/words").header("Authorization", s.bearer()))
        .andExpect(status().isPaymentRequired())
        .andExpect(jsonPath("$.code").value("SUBSCRIPTION_REQUIRED"));
  }
}

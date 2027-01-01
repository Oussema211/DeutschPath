package com.deutschpath.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

class SearchIT extends IntegrationTest {
  private static final String L1 = "40000000-0000-4000-8000-000000000001";
  private static final String WORD = "Straßenkünstlerübung";

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void word() {
    jdbc.update("update lessons set status = 'PUBLISHED' where id = ?::uuid", L1);
    jdbc.update(
        """
        insert into vocabulary_items (lesson_id, german, article, part_of_speech, translation_fr, translation_ar, cefr_level)
        values (?::uuid, ?, 'die', 'NOUN', 'répétition zébrée', 'أداء الشارع', 'A0')
        """,
        L1, WORD);
  }

  @AfterEach
  void removeWord() {
    jdbc.update("delete from vocabulary_items where german = ?", WORD);
  }

  private TestAuth.Session student() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(post("/api/student/onboarding").header("Authorization", s.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("learningGoal", "WORK", "dailyMinutes", 10, "startLevel", "A0"))))
        .andExpect(status().isOk());
    return s;
  }

  private JsonNode search(TestAuth.Session s, String q) throws Exception {
    return json.readTree(mvc.perform(get("/api/student/search").param("q", q).header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
  }

  @Test
  void findsWordsWithoutAccentsInEveryLanguage() throws Exception {
    TestAuth.Session s = student();
    for (String q : new String[] {"strassenkunst", "KÜNSTLERÜB", "zebree", "Répétition Z", "اداء الشارع", "أداء"}) {
      JsonNode words = search(s, q).get("words");
      assertThat(words.findValuesAsText("german")).as(q).contains(WORD);
    }
    JsonNode hit = search(s, "strassenkunst").get("words").get(0);
    assertThat(hit.get("lessonId").asText()).isEqualTo(L1);
    assertThat(hit.get("article").asText()).isEqualTo("die");
  }

  @Test
  void findsLessonsAndTreatsWildcardsAsText() throws Exception {
    TestAuth.Session s = student();
    String title = jdbc.queryForObject("select title from lessons where id = ?::uuid", String.class, L1);
    JsonNode lessons = search(s, title.toUpperCase(Locale.ROOT)).get("lessons");
    assertThat(lessons.get(0).get("id").asText()).isEqualTo(L1);
    assertThat(lessons.get(0).get("state").asText()).isNotBlank();

    for (String q : new String[] {"%%", "__", "a", "  ", "x".repeat(500)}) {
      JsonNode r = search(s, q);
      assertThat(r.get("words")).as(q).isEmpty();
      assertThat(r.get("lessons")).as(q).isEmpty();
    }
  }

  @Test
  void needsSignInAndHidesWordsWithoutASubscription() throws Exception {
    mvc.perform(get("/api/student/search").param("q", "test")).andExpect(status().isUnauthorized());
    TestAuth.Session s = student();
    jdbc.update(
        """
        insert into subscriptions (user_id, trial_ends_at) values (?, ?)
        on conflict (user_id) do update set trial_ends_at = excluded.trial_ends_at
        """,
        s.userId(), Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)));
    assertThat(search(s, "strassenkunst").get("words")).isEmpty();
  }
}

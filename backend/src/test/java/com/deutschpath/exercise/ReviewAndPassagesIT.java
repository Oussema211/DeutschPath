package com.deutschpath.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.Answers;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Mixed review of completed lessons, listening passages and the word list of a lesson. */
class ReviewAndPassagesIT extends IntegrationTest {
  private static final UUID L1 = UUID.fromString("40000000-0000-4000-8000-000000000001");
  private static final UUID L2 = UUID.fromString("40000000-0000-4000-8000-000000000002");
  private static final UUID A1 = UUID.fromString("50000000-0000-4000-8000-000000000001");
  private static final UUID P101 = UUID.fromString("60000000-0000-4000-8000-000000000101");
  private static final UUID CHECK_QUESTION = UUID.fromString("60000000-0000-4000-8000-000000000151");
  private static final UUID PASSAGE = UUID.fromString("70000000-0000-4000-8000-0000000000aa");

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  private Answers answers;
  private TestAuth.Session s;

  @BeforeEach
  void setUp() throws Exception {
    answers = new Answers(jdbc, json);
    jdbc.update(
        """
        insert into lesson_passages (id, lesson_id, kind, title, german, audio_url, position)
        values (?, ?, 'LISTENING', 'Am Bahnhof', 'Der Zug kommt um acht.', '/audio/a0/test.mp3', 1)
        """,
        PASSAGE, L1);
    jdbc.update("update exercises set passage_id = ? where id in (?, ?)", PASSAGE, P101, CHECK_QUESTION);
    s = TestAuth.register(mvc, json);
    send("/api/student/onboarding", Map.of("learningGoal", "STUDIUM", "dailyMinutes", 15, "startLevel", "A0"));
  }

  @AfterEach
  void tearDown() {
    jdbc.update("delete from lesson_passages where id = ?", PASSAGE); // exercises.passage_id is set to null
  }

  private void send(String url, Object body) throws Exception {
    mvc.perform(post(url).header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body))).andExpect(status().isOk());
  }

  private JsonNode read(String url) throws Exception {
    return json.readTree(mvc.perform(get(url).header("Authorization", s.bearer())).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
  }

  private List<String> dueIds() throws Exception {
    JsonNode r = read("/api/exercises/review");
    assertThat(r.get("due").asInt()).isEqualTo(r.get("exercises").size());
    return r.get("exercises").findValuesAsText("id").stream()
        .filter(id -> id.startsWith("60000000")).toList();
  }

  private void answer(UUID id, boolean right) throws Exception {
    send("/api/exercises/" + id + "/submit", Map.of("answer", answers.build(id, right)));
  }

  @Test
  void rightAnswersLeaveTheReviewAndComeBackLaterWrongOnesStay() throws Exception {
    assertThat(dueIds()).as("nothing before a lesson is completed").isEmpty();
    send("/api/assessments/" + A1 + "/submit", Map.of("answers", answers.assessment(A1, true)));
    List<String> practice = jdbc.queryForList(
        "select id::text from exercises where lesson_id = ? and type <> 'SHORT_ANSWER'", String.class, L1);
    assertThat(dueIds()).containsExactlyInAnyOrderElementsOf(practice);

    answer(P101, false);
    assertThat(dueIds().get(0)).as("mistakes come first").isEqualTo(P101.toString());
    answer(P101, true);
    assertThat(dueIds()).doesNotContain(P101.toString());

    // One right answer since the mistake: back after 3 days.
    jdbc.update("update student_answers set created_at = created_at - interval '2 days' where exercise_id = ?", P101);
    assertThat(dueIds()).doesNotContain(P101.toString());
    jdbc.update("update student_answers set created_at = created_at - interval '2 days' where exercise_id = ?", P101);
    assertThat(dueIds()).contains(P101.toString());
    // Two in a row: after 10 days.
    answer(P101, true);
    jdbc.update("update student_answers set created_at = created_at - interval '4 days' where exercise_id = ?", P101);
    assertThat(dueIds()).doesNotContain(P101.toString());
  }

  @Test
  void transcriptIsShownInPracticeButNeverDuringTheCheck() throws Exception {
    JsonNode practice = read("/api/lessons/" + L1 + "/exercises");
    JsonNode inPractice = find(practice, P101).get("passage");
    assertThat(inPractice.get("text").asText()).isEqualTo("Der Zug kommt um acht.");
    JsonNode inCheck = find(read("/api/assessments/" + A1).get("exercises"), CHECK_QUESTION).get("passage");
    assertThat(inCheck.get("audioUrl").asText()).isEqualTo("/audio/a0/test.mp3");
    assertThat(inCheck.path("text").isMissingNode() || inCheck.get("text").isNull()).isTrue();
  }

  @Test
  void wordsOfALessonAreListedOnlyWhenItIsOpen() throws Exception {
    JsonNode words = read("/api/vocabulary/lessons/" + L1);
    assertThat(words.size()).isGreaterThanOrEqualTo(4);
    assertThat(words.get(0).get("german").asText()).isNotBlank();
    mvc.perform(get("/api/vocabulary/lessons/" + L2).header("Authorization", s.bearer())).andExpect(status().isForbidden());
  }

  private static JsonNode find(JsonNode list, UUID id) {
    for (JsonNode e : list) if (id.toString().equals(e.get("id").asText())) return e;
    throw new AssertionError("no exercise " + id);
  }
}

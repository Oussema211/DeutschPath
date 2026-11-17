package com.deutschpath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.Answers;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** End-to-end learning journeys through the real API and PostgreSQL. */
class LearningJourneyIT extends IntegrationTest {
  static final UUID L1 = UUID.fromString("40000000-0000-4000-8000-000000000001");
  static final UUID L2 = UUID.fromString("40000000-0000-4000-8000-000000000002");
  static final UUID L4 = UUID.fromString("40000000-0000-4000-8000-000000000004");
  static final UUID A1 = UUID.fromString("50000000-0000-4000-8000-000000000001");
  static final UUID A3 = UUID.fromString("50000000-0000-4000-8000-000000000003");
  static final UUID A4 = UUID.fromString("50000000-0000-4000-8000-000000000004");
  static final UUID P101 = UUID.fromString("60000000-0000-4000-8000-000000000101");
  static final UUID P201 = UUID.fromString("60000000-0000-4000-8000-000000000201");

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  Answers answers;

  @BeforeEach
  void setUp() {
    answers = new Answers(jdbc, json);
  }

  TestAuth.Session student(String level) throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(post("/api/student/onboarding").header("Authorization", s.bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("learningGoal", "STUDIUM", "dailyMinutes", 15, "startLevel", level))))
        .andExpect(status().isOk());
    return s;
  }

  ResultActions postJson(TestAuth.Session s, String url, Object body) throws Exception {
    return mvc.perform(post(url).header("Authorization", s.bearer())
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }

  JsonNode getJson(TestAuth.Session s, String url) throws Exception {
    return json.readTree(mvc.perform(get(url).header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
  }

  @Test
  void newStudentDashboardIsHonestlyEmptyAndRecommendsFirstLesson() throws Exception {
    TestAuth.Session s = student("A0");
    mvc.perform(get("/api/student/dashboard").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.overall.completed").value(0))
        .andExpect(jsonPath("$.overall.total").value(5))
        .andExpect(jsonPath("$.nextLesson.id").value(L1.toString()))
        .andExpect(jsonPath("$.nextLesson.reason").value("START"))
        .andExpect(jsonPath("$.course.sample").value(true))
        .andExpect(jsonPath("$.streakDays").value(0))
        .andExpect(jsonPath("$.weakAreas", hasSize(0)))
        .andExpect(jsonPath("$.vocabulary.total").value(0))
        .andExpect(jsonPath("$.achievements", hasSize(0)));
  }

  @Test
  void exercisesNeverLeakAnswerKeys() throws Exception {
    TestAuth.Session s = student("A0");
    mvc.perform(get("/api/lessons/" + L1 + "/exercises").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(2)))
        .andExpect(content().string(not(containsString("correct"))))
        .andExpect(content().string(not(containsString("matchKey"))))
        .andExpect(content().string(not(containsString("accepted"))));
    mvc.perform(get("/api/assessments/" + A1).header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.exercises", hasSize(4)))
        .andExpect(content().string(not(containsString("accepted"))))
        .andExpect(content().string(not(containsString("isCorrect"))));
  }

  @Test
  void fullLessonJourneyPersistsAcrossLogoutAndLogin() throws Exception {
    TestAuth.Session s = student("A0");

    // Practice: one wrong answer is recorded as a weak area, a correct one gives feedback.
    postJson(s, "/api/exercises/" + P101 + "/submit", Map.of("answer", answers.build(P101, false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.correct").value(false))
        .andExpect(jsonPath("$.correctAnswer").value("Guten Morgen!"))
        .andExpect(jsonPath("$.explanation").isNotEmpty())
        .andExpect(jsonPath("$.objective.description").isNotEmpty());
    postJson(s, "/api/exercises/" + P101 + "/submit", Map.of("answer", answers.build(P101, true)))
        .andExpect(jsonPath("$.result").value("CORRECT"));

    // Completion is refused until the lesson check is passed.
    mvc.perform(post("/api/lessons/" + L1 + "/complete").header("Authorization", s.bearer()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("COMPLETION_REQUIREMENTS_NOT_MET"));

    // Failed check: scored, not completed, mistakes recorded.
    postJson(s, "/api/assessments/" + A1 + "/submit", Map.of("answers", answers.assessment(A1, false)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.scorePercent").value(0))
        .andExpect(jsonPath("$.passed").value(false))
        .andExpect(jsonPath("$.lessonCompleted").value(false))
        .andExpect(jsonPath("$.feedback", hasSize(4)));
    mvc.perform(get("/api/student/dashboard").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.weakAreas[0].tag").exists())
        .andExpect(jsonPath("$.weakAreas[0].lessonId").value(L1.toString()));

    // Passed check: lesson completes automatically, L2 unlocks.
    postJson(s, "/api/assessments/" + A1 + "/submit", Map.of("answers", answers.assessment(A1, true)))
        .andExpect(jsonPath("$.scorePercent").value(100))
        .andExpect(jsonPath("$.passed").value(true))
        .andExpect(jsonPath("$.lessonCompleted").value(true))
        .andExpect(jsonPath("$.attemptsUsed").value(2));
    mvc.perform(get("/api/lessons/" + L2).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.state").value("AVAILABLE"));

    // Vocabulary of the completed lesson is now in the deck and due.
    JsonNode deck = getJson(s, "/api/vocabulary/due");
    assertThat(deck.get("items")).hasSize(4);
    String itemId = deck.get("items").get(0).get("itemId").asText();
    JsonNode session = json.readTree(mvc.perform(post("/api/vocabulary/sessions").header("Authorization", s.bearer()))
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    postJson(s, "/api/vocabulary/review", Map.of("itemId", itemId, "rating", "GOOD", "sessionId", session.get("id").asText()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.intervalDays").value(1))
        .andExpect(jsonPath("$.stats.due").value(3));
    mvc.perform(post("/api/vocabulary/sessions/" + session.get("id").asText() + "/finish").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.itemsReviewed").value(1));

    // Log out, log back in: everything is still there.
    mvc.perform(post("/api/auth/logout").cookie(s.refreshCookie())).andExpect(status().isNoContent());
    String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", s.email(), "password", "Passwort123"))))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    TestAuth.Session again = new TestAuth.Session(json.readTree(login).get("accessToken").asText(), null, s.userId(), s.email());

    mvc.perform(get("/api/student/dashboard").header("Authorization", again.bearer()))
        .andExpect(jsonPath("$.overall.completed").value(1))
        .andExpect(jsonPath("$.nextLesson.id").value(L2.toString()))
        .andExpect(jsonPath("$.nextLesson.reason").value("NEXT_IN_PATH"))
        .andExpect(jsonPath("$.vocabulary.total").value(4))
        .andExpect(jsonPath("$.streakDays").value(1))
        .andExpect(jsonPath("$.achievements[?(@.code == 'FIRST_LESSON')]").exists())
        .andExpect(jsonPath("$.achievements[?(@.code == 'PERFECT_CHECK')]").exists())
        .andExpect(jsonPath("$.achievements[?(@.code == 'FIRST_REVISION')]").exists())
        .andExpect(jsonPath("$.unreadNotifications").value(3))
        .andExpect(jsonPath("$.recentActivity[0].type").exists());

    mvc.perform(get("/api/student/progress").header("Authorization", again.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedLessons[0].id").value(L1.toString()))
        .andExpect(jsonPath("$.completedLessons[0].bestScore").value(100))
        .andExpect(jsonPath("$.objectives.mastered").value(2))
        .andExpect(jsonPath("$.levels[0].completed").value(1))
        .andExpect(jsonPath("$.assessments", hasSize(2)))
        .andExpect(jsonPath("$.skills").isNotEmpty());

    mvc.perform(get("/api/student/revision").header("Authorization", again.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.vocabulary.due").value(3))
        .andExpect(jsonPath("$.recentSessions", hasSize(1)));
  }

  @Test
  void studentsCannotTouchEachOthersData() throws Exception {
    TestAuth.Session a = student("A0");
    TestAuth.Session b = student("A0");

    // A completes L1 → gets vocabulary and a notification.
    postJson(a, "/api/assessments/" + A1 + "/submit", Map.of("answers", answers.assessment(A1, true)))
        .andExpect(jsonPath("$.passed").value(true));
    String aItem = getJson(a, "/api/vocabulary").get("items").get(0).get("itemId").asText();
    String aNotification = getJson(a, "/api/notifications").get("items").get(0).get("id").asText();
    JsonNode aSession = json.readTree(mvc.perform(post("/api/vocabulary/sessions").header("Authorization", a.bearer()))
        .andReturn().getResponse().getContentAsString());

    // B cannot review A's card, read A's notification, or use A's revision session.
    postJson(b, "/api/vocabulary/review", Map.of("itemId", aItem, "rating", "EASY")).andExpect(status().isNotFound());
    mvc.perform(post("/api/notifications/" + aNotification + "/read").header("Authorization", b.bearer()))
        .andExpect(status().isNotFound());
    mvc.perform(post("/api/vocabulary/sessions/" + aSession.get("id").asText() + "/finish").header("Authorization", b.bearer()))
        .andExpect(status().isNotFound());

    // A's progress does not leak into B's views; B is still locked out of L2.
    mvc.perform(get("/api/student/dashboard").header("Authorization", b.bearer()))
        .andExpect(jsonPath("$.overall.completed").value(0))
        .andExpect(jsonPath("$.vocabulary.total").value(0))
        .andExpect(jsonPath("$.unreadNotifications").value(0));
    postJson(b, "/api/exercises/" + P201 + "/submit", Map.of("answer", answers.build(P201, true)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("LESSON_LOCKED"));
  }

  @Test
  void assessmentQuestionsCannotBeSubmittedOneByOneAndChecksMustBeComplete() throws Exception {
    TestAuth.Session s = student("A0");
    UUID assessmentQuestion = UUID.fromString("60000000-0000-4000-8000-000000000151");
    postJson(s, "/api/exercises/" + assessmentQuestion + "/submit", Map.of("answer", answers.build(assessmentQuestion, true)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("USE_ASSESSMENT_SUBMIT"));
    var partial = answers.assessment(A1, true).subList(0, 2);
    postJson(s, "/api/assessments/" + A1 + "/submit", Map.of("answers", partial))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INCOMPLETE_ASSESSMENT"));
  }

  @Test
  void pendingFreeTextAnswersAreExcludedFromTheScore() throws Exception {
    TestAuth.Session s = student("A1");
    postJson(s, "/api/assessments/" + A4 + "/submit", Map.of("answers", answers.assessment(A4, true)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pendingReview").value(true))
        .andExpect(jsonPath("$.scorePercent").value(100))
        .andExpect(jsonPath("$.passed").value(true))
        .andExpect(jsonPath("$.feedback[3].result").value("PENDING_REVIEW"))
        .andExpect(jsonPath("$.feedback[3].correct").value(false));
    mvc.perform(get("/api/lessons/" + L4).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.state").value("COMPLETED"));
  }

  @Test
  void maxAttemptsIsEnforced() throws Exception {
    TestAuth.Session s = student("A0");
    jdbc.update("update assessments set max_attempts = 1 where id = ?", A3);
    try {
      // unlock L3 by completing L1 and L2 for this student
      postJson(s, "/api/assessments/" + A1 + "/submit", Map.of("answers", answers.assessment(A1, true)));
      postJson(s, "/api/assessments/50000000-0000-4000-8000-000000000002/submit",
          Map.of("answers", answers.assessment(UUID.fromString("50000000-0000-4000-8000-000000000002"), true)))
          .andExpect(jsonPath("$.passed").value(true));
      postJson(s, "/api/assessments/" + A3 + "/submit", Map.of("answers", answers.assessment(A3, false)))
          .andExpect(status().isOk());
      postJson(s, "/api/assessments/" + A3 + "/submit", Map.of("answers", answers.assessment(A3, true)))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.code").value("NO_ATTEMPTS_LEFT"));
    } finally {
      jdbc.update("update assessments set max_attempts = null where id = ?", A3);
    }
  }

  @Test
  void malformedAnswersAreRejectedWith400() throws Exception {
    TestAuth.Session s = student("A0");
    postJson(s, "/api/exercises/" + P101 + "/submit", Map.of("answer", Map.of("optionIds", "x")))
        .andExpect(status().isBadRequest());
    postJson(s, "/api/exercises/" + P101 + "/submit", Map.of())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    postJson(s, "/api/vocabulary/review", Map.of("itemId", UUID.randomUUID().toString(), "rating", "PERFECT"))
        .andExpect(status().isBadRequest());
  }
}

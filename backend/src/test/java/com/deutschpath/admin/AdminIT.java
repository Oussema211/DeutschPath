package com.deutschpath.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class AdminIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  /** Registers a user, grants TEACHER in the DB, and logs in again so the token carries the role. */
  TestAuth.Session teacher() throws Exception {
    String email = TestAuth.uniqueEmail();
    TestAuth.Session s = TestAuth.register(mvc, json, email, "Passwort123");
    jdbc.update("insert into user_roles (user_id, role_id) values (?, 2)", s.userId());
    var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", email, "password", "Passwort123"))))
        .andExpect(status().isOk()).andReturn().getResponse();
    return TestAuth.toSession(res, json, email);
  }

  TestAuth.Session student() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    send(s, post("/api/student/onboarding"), Map.of("learningGoal", "WORK", "dailyMinutes", 10, "startLevel", "A0"))
        .andExpect(status().isOk());
    return s;
  }

  ResultActions send(TestAuth.Session s, MockHttpServletRequestBuilder req, Object body) throws Exception {
    return mvc.perform(req.header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body)));
  }

  String id(ResultActions r) throws Exception {
    return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asText();
  }

  @Test
  void studentsAreForbiddenFromEveryAdminEndpoint() throws Exception {
    TestAuth.Session s = student();
    for (String url : List.of("/api/admin/courses", "/api/admin/students",
        "/api/admin/lessons/40000000-0000-4000-8000-000000000001",
        "/api/admin/lessons/40000000-0000-4000-8000-000000000001/exercises")) {
      mvc.perform(get(url).header("Authorization", s.bearer())).andExpect(status().isForbidden());
    }
    send(s, post("/api/admin/courses"), Map.of("slug", "hack", "title", "Hack")).andExpect(status().isForbidden());
    mvc.perform(delete("/api/admin/exercises/60000000-0000-4000-8000-000000000101").header("Authorization", s.bearer()))
        .andExpect(status().isForbidden());
  }

  @Test
  void teacherAuthorsDraftContentThatStudentsSeeOnlyOncePublished() throws Exception {
    TestAuth.Session t = teacher();
    TestAuth.Session s = student();
    String slug = "kurs-" + UUID.randomUUID().toString().substring(0, 8);
    String course = id(send(t, post("/api/admin/courses"), Map.of("slug", slug, "title", "Deutsch A1 (offiziell)")).andExpect(status().isCreated()));
    String level = id(send(t, post("/api/admin/courses/" + course + "/levels"), Map.of("cefr", "A1", "title", "A1")).andExpect(status().isCreated()));
    String module = id(send(t, post("/api/admin/levels/" + level + "/modules"), Map.of("title", "Familie und Freunde")).andExpect(status().isCreated()));
    String lesson = id(send(t, post("/api/admin/modules/" + module + "/lessons"), Map.of("title", "Meine Familie", "estimatedMinutes", 15)).andExpect(status().isCreated()));

    mvc.perform(get("/api/admin/lessons/" + lesson).header("Authorization", t.bearer()))
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.sample").value(false))
        .andExpect(jsonPath("$.slug").value("meine-familie"));
    mvc.perform(get("/api/lessons/" + lesson).header("Authorization", s.bearer())).andExpect(status().isNotFound());

    send(t, put("/api/admin/lessons/" + lesson + "/objectives"),
        Map.of("items", List.of(Map.of("description", "Présenter sa famille.", "skill", "SPEAKING")))).andExpect(status().isOk())
        .andExpect(jsonPath("$.objectives[0].description").value("Présenter sa famille."));
    send(t, put("/api/admin/lessons/" + lesson + "/resources"),
        Map.of("items", List.of(Map.of("type", "VIDEO", "title", "Video", "url", "http://insecure.example"))))
        .andExpect(status().isBadRequest());
    send(t, put("/api/admin/lessons/" + lesson + "/resources"),
        Map.of("items", List.of(Map.of("type", "VIDEO", "title", "Video", "url", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"))))
        .andExpect(jsonPath("$.resources[0].type").value("VIDEO"));
    send(t, put("/api/admin/lessons/" + lesson), Map.of("title", "Meine Familie", "estimatedMinutes", 15,
        "status", "PUBLISHED", "completionRule", "MANUAL", "prerequisiteIds", List.of(lesson)))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PREREQUISITE"));
    send(t, put("/api/admin/lessons/" + lesson), Map.of("title", "Meine Familie", "summary", "Die Familie vorstellen",
        "estimatedMinutes", 15, "status", "PUBLISHED", "completionRule", "MANUAL", "prerequisiteIds", List.of()))
        .andExpect(status().isOk());

    // Still invisible: parent nodes are drafts.
    mvc.perform(get("/api/lessons/" + lesson).header("Authorization", s.bearer())).andExpect(status().isNotFound());
    for (String[] node : new String[][] {{"courses", course}, {"levels", level}, {"modules", module}}) {
      send(t, put("/api/admin/" + node[0] + "/" + node[1]), Map.of("title", "Published", "status", "PUBLISHED")).andExpect(status().isNoContent());
    }
    mvc.perform(get("/api/lessons/" + lesson).header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sample").value(false))
        .andExpect(jsonPath("$.objectives[0].description").value("Présenter sa famille."));
  }

  @Test
  void onlyDraftContentWithoutStudentWorkCanBeDeleted() throws Exception {
    TestAuth.Session t = teacher();
    TestAuth.Session s = student();
    String slug = "loeschen-" + UUID.randomUUID().toString().substring(0, 8);
    String course = id(send(t, post("/api/admin/courses"), Map.of("slug", slug, "title", "Entwurf")).andExpect(status().isCreated()));
    String level = id(send(t, post("/api/admin/courses/" + course + "/levels"), Map.of("cefr", "A1", "title", "A1")).andExpect(status().isCreated()));
    String module = id(send(t, post("/api/admin/levels/" + level + "/modules"), Map.of("title", "Modul")).andExpect(status().isCreated()));
    String lesson = id(send(t, post("/api/admin/modules/" + module + "/lessons"), Map.of("title", "Lektion", "estimatedMinutes", 10)).andExpect(status().isCreated()));

    mvc.perform(delete("/api/admin/lessons/" + lesson).header("Authorization", s.bearer())).andExpect(status().isForbidden());
    mvc.perform(delete("/api/admin/lessons/" + UUID.randomUUID()).header("Authorization", t.bearer())).andExpect(status().isNotFound());

    // Published content is never deleted (students may see it): archive instead.
    jdbc.update("update lessons set status = 'PUBLISHED' where id = ?::uuid", lesson);
    mvc.perform(delete("/api/admin/courses/" + course).header("Authorization", t.bearer()))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTENT_IN_USE"));

    // Back to draft, but a student has progress on it: still refused.
    jdbc.update("update lessons set status = 'DRAFT' where id = ?::uuid", lesson);
    jdbc.update("insert into lesson_progress (user_id, lesson_id, status) values (?, ?::uuid, 'IN_PROGRESS')", s.userId(), lesson);
    mvc.perform(delete("/api/admin/modules/" + module).header("Authorization", t.bearer()))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTENT_IN_USE"));
    assertThat(jdbc.queryForObject("select count(*) from lesson_progress where lesson_id = ?::uuid", Integer.class, lesson)).isOne();

    // Untouched draft content goes, with everything under it.
    jdbc.update("delete from lesson_progress where lesson_id = ?::uuid", lesson);
    mvc.perform(delete("/api/admin/lessons/" + lesson).header("Authorization", t.bearer())).andExpect(status().isNoContent());
    mvc.perform(delete("/api/admin/courses/" + course).header("Authorization", t.bearer())).andExpect(status().isNoContent());
    assertThat(jdbc.queryForObject("select count(*) from modules where id = ?::uuid", Integer.class, module)).isZero();
    assertThat(jdbc.queryForObject("select count(*) from course_levels where id = ?::uuid", Integer.class, level)).isZero();
    mvc.perform(get("/api/admin/lessons/" + lesson).header("Authorization", t.bearer())).andExpect(status().isNotFound());
  }

  @Test
  void exercisesAreValidatedAndAnsweredOnesCannotBeDeleted() throws Exception {
    TestAuth.Session t = teacher();
    String lesson = "40000000-0000-4000-8000-000000000001";
    send(t, post("/api/admin/lessons/" + lesson + "/exercises"), Map.of("target", "PRACTICE", "type", "MULTIPLE_CHOICE",
        "prompt", "Wie spät ist es?", "skill", "LISTENING",
        "options", List.of(Map.of("label", "a", "correct", false), Map.of("label", "b", "correct", false))))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_EXERCISE"));
    send(t, post("/api/admin/lessons/" + lesson + "/exercises"), Map.of("target", "PRACTICE", "type", "FILL_BLANK",
        "prompt", "Guten ___ und ___", "skill", "GRAMMAR", "config", Map.of("blanks", List.of(Map.of("accepted", List.of("Tag"))))))
        .andExpect(status().isBadRequest());
    send(t, post("/api/admin/lessons/" + lesson + "/exercises"), Map.of("target", "PRACTICE", "type", "MULTIPLE_CHOICE",
        "prompt", "Objectif d'une autre leçon", "skill", "GRAMMAR", "objectiveId", "41000000-0000-4000-8000-000000000021",
        "options", List.of(Map.of("label", "a", "correct", true), Map.of("label", "b", "correct", false))))
        .andExpect(status().isBadRequest());

    String exercise = id(send(t, post("/api/admin/lessons/" + lesson + "/exercises"), Map.of("target", "PRACTICE",
        "type", "MULTIPLE_CHOICE", "prompt", "Gute Nacht se dit…", "skill", "VOCABULARY", "errorTag", "greeting_time_of_day",
        "explanation", "Avant d'aller dormir.",
        "options", List.of(Map.of("label", "avant de dormir", "correct", true), Map.of("label", "le matin", "correct", false))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.options[0].correct").value(true)));

    try {
    TestAuth.Session s = student();
    var list = json.readTree(mvc.perform(get("/api/lessons/" + lesson + "/exercises").header("Authorization", s.bearer()))
        .andReturn().getResponse().getContentAsString());
    String correctOption = null;
    for (var ex : list) if (ex.get("id").asText().equals(exercise)) correctOption = ex.get("options").get(0).get("id").asText();
    send(s, post("/api/exercises/" + exercise + "/submit"), Map.of("answer", Map.of("optionIds", List.of(correctOption))))
        .andExpect(jsonPath("$.correct").value(true));

    mvc.perform(delete("/api/admin/exercises/" + exercise).header("Authorization", t.bearer()))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EXERCISE_HAS_ANSWERS"));

    send(t, put("/api/admin/lessons/" + lesson + "/assessment"), Map.of("title", "Contrôle : saluer", "passingScore", 75, "maxAttempts", 5))
        .andExpect(jsonPath("$.maxAttempts").value(5));
    send(t, put("/api/admin/lessons/" + lesson + "/assessment"), Map.of("title", "Contrôle : saluer", "passingScore", 75))
        .andExpect(jsonPath("$.maxAttempts").doesNotExist());
    } finally {
      // Keep the shared sample lesson as seeded for other test classes (cascades the answers).
      jdbc.update("delete from exercises where id = ?::uuid", exercise);
    }
  }

  @Test
  void teacherReviewsStudentProgressButNotStaffAccounts() throws Exception {
    TestAuth.Session t = teacher();
    TestAuth.Session s = student();
    mvc.perform(get("/api/admin/students").param("q", s.email().substring(0, 20)).header("Authorization", t.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total", greaterThanOrEqualTo(1)))
        .andExpect(jsonPath("$.items[0].email").value(s.email()));
    mvc.perform(get("/api/admin/students/" + s.userId()).header("Authorization", t.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.progress.overall.total").value(5))
        .andExpect(jsonPath("$.progress.overall.completed").value(0));
    mvc.perform(get("/api/admin/students/" + UUID.randomUUID()).header("Authorization", t.bearer()))
        .andExpect(status().isNotFound());
  }
}

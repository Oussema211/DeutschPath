package com.deutschpath.curriculum;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

class CurriculumIT extends IntegrationTest {
  static final String COURSE = "10000000-0000-4000-8000-000000000001";
  static final String MODULE_A0 = "30000000-0000-4000-8000-000000000001";
  static final String L1 = "40000000-0000-4000-8000-000000000001";
  static final String L2 = "40000000-0000-4000-8000-000000000002";
  static final String L4 = "40000000-0000-4000-8000-000000000004";

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  private TestAuth.Session onboarded(String startLevel) throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(
            post("/api/student/onboarding")
                .header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(
                    Map.of("learningGoal", "AUSBILDUNG", "dailyMinutes", 20, "startLevel", startLevel))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.onboardingCompleted").value(true))
        .andExpect(jsonPath("$.currentCourseId").value(COURSE));
    return s;
  }

  @Test
  void profileCanBeReadAndUpdatedWithValidation() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(get("/api/student/profile").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(s.userId().toString()))
        .andExpect(jsonPath("$.onboardingCompleted").value(false))
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    mvc.perform(
            put("/api/student/profile")
                .header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of(
                    "displayName", "Amira", "uiLocale", "ar", "derjaScript", "LATIN", "dailyMinutes", 30))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Amira"))
        .andExpect(jsonPath("$.uiLocale").value("ar"))
        .andExpect(jsonPath("$.derjaScript").value("LATIN"));

    mvc.perform(
            put("/api/student/profile")
                .header("Authorization", s.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("displayName", "", "uiLocale", "de", "derjaScript", "X"))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.uiLocale").exists());
  }

  @Test
  void eachStudentOnlySeesTheirOwnProfile() throws Exception {
    TestAuth.Session a = TestAuth.register(mvc, json);
    TestAuth.Session b = TestAuth.register(mvc, json);
    mvc.perform(get("/api/student/profile").header("Authorization", b.bearer()))
        .andExpect(jsonPath("$.id").value(b.userId().toString()))
        .andExpect(jsonPath("$.email").value(b.email()));
    mvc.perform(get("/api/student/profile").header("Authorization", a.bearer()))
        .andExpect(jsonPath("$.email").value(a.email()));
  }

  @Test
  void curriculumLoadsFromPostgresWithLockStates() throws Exception {
    TestAuth.Session s = onboarded("A0");
    mvc.perform(get("/api/courses").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(COURSE))
        .andExpect(jsonPath("$[0].sample").value(true))
        .andExpect(jsonPath("$[0].levels", hasSize(2)))
        .andExpect(jsonPath("$[0].lessons.total").value(5))
        .andExpect(jsonPath("$[0].lessons.completed").value(0));

    mvc.perform(get("/api/courses/" + COURSE).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.nextLessonId").value(L1))
        .andExpect(jsonPath("$.modules", hasSize(2)));

    mvc.perform(get("/api/modules/" + MODULE_A0 + "/lessons").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lessons", hasSize(3)))
        .andExpect(jsonPath("$.lessons[0].state").value("AVAILABLE"))
        .andExpect(jsonPath("$.lessons[0].next").value(true))
        .andExpect(jsonPath("$.lessons[1].state").value("LOCKED"));
  }

  @Test
  void lockedLessonHidesContentAndCannotBeStarted() throws Exception {
    TestAuth.Session s = onboarded("A0");
    mvc.perform(get("/api/lessons/" + L2).header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.locked").value(true))
        .andExpect(jsonPath("$.explanation").doesNotExist())
        .andExpect(jsonPath("$.examples").doesNotExist())
        .andExpect(jsonPath("$.prerequisites[0].id").value(L1))
        .andExpect(jsonPath("$.prerequisites[0].completed").value(false));
    mvc.perform(post("/api/lessons/" + L2 + "/start").header("Authorization", s.bearer()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("LESSON_LOCKED"));
  }

  @Test
  void unlockedLessonReturnsFullContentAndStartIsIdempotent() throws Exception {
    TestAuth.Session s = onboarded("A0");
    mvc.perform(get("/api/lessons/" + L1).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.locked").value(false))
        .andExpect(jsonPath("$.explanation").isNotEmpty())
        .andExpect(jsonPath("$.objectives", hasSize(2)))
        .andExpect(jsonPath("$.examples", hasSize(5)))
        .andExpect(jsonPath("$.next.id").value(L2));
    for (int i = 0; i < 2; i++) {
      mvc.perform(post("/api/lessons/" + L1 + "/start").header("Authorization", s.bearer()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }
    mvc.perform(get("/api/lessons/" + L1).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.state").value("IN_PROGRESS"));
  }

  @Test
  void placementAtA1UnlocksFirstA1LessonAndRecommendsIt() throws Exception {
    TestAuth.Session s = onboarded("A1");
    mvc.perform(get("/api/courses/" + COURSE).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.nextLessonId").value(L4));
    mvc.perform(get("/api/lessons/" + L4).header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.state").value("AVAILABLE"));
  }

  @Test
  void draftLessonsAreInvisibleToStudents() throws Exception {
    UUID draft = UUID.randomUUID();
    jdbc.update(
        "insert into lessons (id, module_id, slug, title, estimated_minutes, position, status) values (?,?,?,?,?,?, 'DRAFT')",
        draft, UUID.fromString(MODULE_A0), "draft-" + draft, "Brouillon", 10, 90);
    try {
      TestAuth.Session s = onboarded("A0");
      mvc.perform(get("/api/lessons/" + draft).header("Authorization", s.bearer()))
          .andExpect(status().isNotFound());
      mvc.perform(get("/api/modules/" + MODULE_A0 + "/lessons").header("Authorization", s.bearer()))
          .andExpect(jsonPath("$.lessons[*].id", not(hasItem(draft.toString()))));
    } finally {
      jdbc.update("delete from lessons where id = ?", draft);
    }
  }

  @Test
  void unknownIdsReturn404AndMalformedIds400() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(get("/api/courses/" + UUID.randomUUID()).header("Authorization", s.bearer()))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/lessons/not-a-uuid").header("Authorization", s.bearer()))
        .andExpect(status().isBadRequest());
  }

  @Test
  void curriculumRequiresAuthentication() throws Exception {
    mvc.perform(get("/api/courses")).andExpect(status().isUnauthorized());
  }
}

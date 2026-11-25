package com.deutschpath.progress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Passing a level exam moves the student to the next level; nothing else does, and never down. */
class LevelProgressionIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired ApplicationEventPublisher events;

  UUID courseId;
  UUID a1;
  UUID a2;
  UUID b1;
  UUID a1Exam;
  UUID a1Lesson;

  /** A dedicated published course A1 → A2 → B1 (created last, so never the default course). */
  @BeforeEach
  void createCourse() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    courseId = jdbc.queryForObject(
        "insert into courses (slug, title, status) values (?, 'Stufenkurs', 'PUBLISHED') returning id", UUID.class, "levels-" + suffix);
    a1 = level("A1", 1);
    a2 = level("A2", 2);
    b1 = level("B1", 3);
    UUID m1 = jdbc.queryForObject(
        "insert into modules (level_id, slug, title, position, status) values (?, 'm', 'M', 1, 'PUBLISHED') returning id", UUID.class, a1);
    a1Lesson = jdbc.queryForObject(
        "insert into lessons (module_id, slug, title, estimated_minutes, position, status) values (?, 'l', 'L', 10, 1, 'PUBLISHED') returning id",
        UUID.class, m1);
    a1Exam = jdbc.queryForObject(
        "insert into lessons (module_id, slug, title, estimated_minutes, position, status, kind) values (?, 'x', 'Prüfung A1', 30, 2, 'PUBLISHED', 'EXAM') returning id",
        UUID.class, m1);
    UUID m2 = jdbc.queryForObject(
        "insert into modules (level_id, slug, title, position, status) values (?, 'm', 'M', 1, 'PUBLISHED') returning id", UUID.class, a2);
    jdbc.update("insert into lessons (module_id, slug, title, estimated_minutes, position, status) values (?, 'l', 'L', 10, 1, 'PUBLISHED')", m2);
  }

  UUID level(String cefr, int position) {
    return jdbc.queryForObject(
        "insert into course_levels (course_id, cefr_code, title, position, status) values (?, ?, ?, ?, 'PUBLISHED') returning id",
        UUID.class, courseId, cefr, cefr, position);
  }

  @AfterEach
  void dropCourse() {
    jdbc.update("update student_profiles set current_course_id = null, current_level_id = null where current_course_id = ?", courseId);
    jdbc.update("delete from courses where id = ?", courseId);
  }

  TestAuth.Session studentAt(UUID levelId) throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(post("/api/student/onboarding").header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("learningGoal", "WORK", "dailyMinutes", 15, "startLevel", "A0"))))
        .andExpect(status().isOk());
    jdbc.update("update student_profiles set current_course_id = ?, current_level_id = ? where user_id = ?", courseId, levelId, s.userId());
    return s;
  }

  UUID currentLevel(TestAuth.Session s) {
    return jdbc.queryForObject("select current_level_id from student_profiles where user_id = ?", UUID.class, s.userId());
  }

  int levelUpNotifications(TestAuth.Session s) {
    return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'LEVEL_UP'", Integer.class, s.userId());
  }

  @Test
  void passingTheLevelExamMovesTheStudentUpOnce() throws Exception {
    TestAuth.Session s = studentAt(a1);
    events.publishEvent(new ProgressEvents.AssessmentSubmitted(s.userId(), a1Exam, 55, false));
    events.publishEvent(new ProgressEvents.AssessmentSubmitted(s.userId(), a1Lesson, 100, true));
    assertThat(currentLevel(s)).as("failed exam / ordinary lesson: no change").isEqualTo(a1);

    events.publishEvent(new ProgressEvents.AssessmentSubmitted(s.userId(), a1Exam, 84, true));
    assertThat(currentLevel(s)).isEqualTo(a2);
    assertThat(levelUpNotifications(s)).isEqualTo(1);

    events.publishEvent(new ProgressEvents.AssessmentSubmitted(s.userId(), a1Exam, 95, true)); // retake
    assertThat(currentLevel(s)).as("a retake does not skip a level").isEqualTo(a2);
    assertThat(levelUpNotifications(s)).isEqualTo(1);
  }

  @Test
  void aStudentPlacedHigherIsNeverMovedDown() throws Exception {
    TestAuth.Session s = studentAt(b1);
    events.publishEvent(new ProgressEvents.AssessmentSubmitted(s.userId(), a1Exam, 90, true));
    assertThat(currentLevel(s)).isEqualTo(b1);
    assertThat(levelUpNotifications(s)).isZero();
  }
}

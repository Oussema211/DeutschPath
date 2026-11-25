package com.deutschpath.certificate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.progress.ProgressEvents;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Level certificates: issued once when a student passes an EXAM lesson, listed privately, and
 * verifiable by anyone holding the code.
 */
class CertificateIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired ApplicationEventPublisher events;

  UUID courseId;
  UUID examLesson;
  UUID plainLesson;

  /**
   * A dedicated published course (A1) with one ordinary lesson and one EXAM lesson. The admin API
   * cannot create exams (they come from content packs), so it is written directly and removed
   * afterwards; it is created last, so it never becomes the default course of other tests.
   */
  @BeforeEach
  void createCourse() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    courseId = jdbc.queryForObject(
        "insert into courses (slug, title, status) values (?, 'Zertifikatskurs', 'PUBLISHED') returning id",
        UUID.class, "cert-" + suffix);
    UUID level = jdbc.queryForObject(
        "insert into course_levels (course_id, cefr_code, title, position, status) values (?, 'A1', 'A1', 1, 'PUBLISHED') returning id",
        UUID.class, courseId);
    UUID module = jdbc.queryForObject(
        "insert into modules (level_id, slug, title, position, status) values (?, 'pruefung', 'Prüfung', 1, 'PUBLISHED') returning id",
        UUID.class, level);
    plainLesson = jdbc.queryForObject(
        """
        insert into lessons (module_id, slug, title, estimated_minutes, position, status)
        values (?, 'wiederholung', 'Wiederholung', 10, 1, 'PUBLISHED') returning id
        """,
        UUID.class, module);
    examLesson = jdbc.queryForObject(
        """
        insert into lessons (module_id, slug, title, estimated_minutes, position, status, kind)
        values (?, 'abschluss', 'Abschlussprüfung A1', 30, 2, 'PUBLISHED', 'EXAM') returning id
        """,
        UUID.class, module);
  }

  @AfterEach
  void dropCourse() {
    jdbc.update("delete from courses where id = ?", courseId);
  }

  void assessed(TestAuth.Session s, UUID lesson, int score, boolean passed) {
    events.publishEvent(new ProgressEvents.AssessmentSubmitted(s.userId(), lesson, score, passed));
  }

  int certificateCount(TestAuth.Session s) {
    return jdbc.queryForObject("select count(*) from certificates where user_id = ?", Integer.class, s.userId());
  }

  @Test
  void onlyAPassedExamIssuesACertificate() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    assessed(s, examLesson, 40, false);
    assessed(s, plainLesson, 95, true);
    assertThat(certificateCount(s)).isZero();

    assessed(s, examLesson, 82, true);
    assessed(s, examLesson, 97, true); // a retake keeps the first certificate
    assertThat(certificateCount(s)).isEqualTo(1);
    assertThat(jdbc.queryForObject(
            "select count(*) from notifications where user_id = ? and type = 'CERTIFICATE'", Integer.class, s.userId()))
        .isEqualTo(1);

    mvc.perform(get("/api/certificates").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].cefr").value("A1"))
        .andExpect(jsonPath("$[0].holderName").value("Test Student"))
        .andExpect(jsonPath("$[0].scorePercent").value(82))
        .andExpect(jsonPath("$[0].courseTitle").value("Zertifikatskurs"));
  }

  @Test
  void anyoneCanVerifyTheCodeButOnlyTheHolderSeesTheCertificate() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    assessed(s, examLesson, 88, true);
    JsonNode cert = json.readTree(mvc.perform(get("/api/certificates").header("Authorization", s.bearer()))
        .andReturn().getResponse().getContentAsString()).get(0);
    String code = cert.get("code").asText();
    String id = cert.get("id").asText();
    assertThat(code).matches("[2-9A-HJKMNP-Z]{10}");

    // Public, unauthenticated; case and surrounding spaces do not matter.
    mvc.perform(get("/api/public/certificates/" + code.toLowerCase(Locale.ROOT)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.valid").value(true))
        .andExpect(jsonPath("$.cefr").value("A1"))
        .andExpect(jsonPath("$.holderName").value("Test Student"))
        .andExpect(jsonPath("$.scorePercent").value(88));
    for (String bad : new String[] {"ZZZZZZZZZZ", "abc", "0000000000"}) {
      mvc.perform(get("/api/public/certificates/" + bad))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.valid").value(false))
          .andExpect(jsonPath("$.holderName").doesNotExist());
    }

    mvc.perform(get("/api/certificates/" + id).header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(code));
    TestAuth.Session other = TestAuth.register(mvc, json);
    mvc.perform(get("/api/certificates/" + id).header("Authorization", other.bearer()))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/certificates")).andExpect(status().isUnauthorized());
  }
}

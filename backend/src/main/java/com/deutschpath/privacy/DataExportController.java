package com.deutschpath.privacy;

import com.deutschpath.common.security.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** "Download my data": everything the student gave or produced, as one JSON file. */
@RestController
@RequestMapping("/api/student/export")
@Tag(name = "Privacy")
@SecurityRequirement(name = "bearer")
public class DataExportController {
  /**
   * Columns are listed on purpose: secrets (password hash, tokens) and internals (placement answer
   * state) must never slip in when a table grows. Payment screenshots are announced, not embedded.
   */
  private static final Map<String, String> SECTIONS = new LinkedHashMap<>();

  static {
    SECTIONS.put("account", "select email, created_at, last_login_at, email_verified, google_subject is not null as google_linked from users where id = ?");
    SECTIONS.put("profile", "select display_name, ui_locale, derja_script, learning_goal, daily_minutes, target_level, target_date, onboarding_completed_at, created_at from student_profiles where user_id = ?");
    SECTIONS.put("lessons", "select l.title, p.status, p.best_score, p.started_at, p.completed_at from lesson_progress p join lessons l on l.id = p.lesson_id where p.user_id = ? order by p.started_at");
    SECTIONS.put("answers", "select exercise_id, answer, result, score, created_at from student_answers where user_id = ? order by created_at");
    SECTIONS.put("assessments", "select a.title, t.submitted_at, t.score_percent, t.passed from assessment_attempts t join assessments a on a.id = t.assessment_id where t.user_id = ? order by t.submitted_at");
    SECTIONS.put("skills", "select skill, score, attempts, correct from student_skills where user_id = ?");
    SECTIONS.put("repeatedMistakes", "select error_tag, occurrences, first_seen_at, last_seen_at, resolved_at from student_errors where user_id = ?");
    SECTIONS.put("vocabulary", "select v.german, r.review_count, r.interval_days, r.due_at, r.last_reviewed_at from vocabulary_reviews r join vocabulary_items v on v.id = r.item_id where r.user_id = ?");
    SECTIONS.put("studyTime", "select study_date, seconds from study_time_daily where user_id = ? order by study_date");
    SECTIONS.put("achievements", "select code, unlocked_at from student_achievements where user_id = ?");
    SECTIONS.put("certificates", "select cefr_code, holder_name, score_percent, code, issued_at from certificates where user_id = ?");
    SECTIONS.put("placementTests", "select status, result, started_at, completed_at from placement_attempts where user_id = ?");
    SECTIONS.put("writing", "select task, text, cefr, score, feedback, created_at from ai_writing_submissions where user_id = ? order by created_at");
    SECTIONS.put("mockExams", "select exam, skill, started_at, submitted_at, answers, evaluations, score, self_assessed from mock_exam_sittings where user_id = ? order by started_at");
    SECTIONS.put("teacherConversations", "select c.title, m.role, m.content, m.created_at from tutor_messages m join tutor_conversations c on c.id = m.conversation_id where c.user_id = ? order by m.created_at");
    SECTIONS.put("teacherNotes", "select notes, updated_at from tutor_memory where user_id = ?");
    SECTIONS.put("subscription", "select trial_ends_at, paid_until from subscriptions where user_id = ?");
    SECTIONS.put("payments", "select method, amount_millimes, months, reference, status, admin_note, created_at, reviewed_at, proof is not null as screenshot_stored from payment_requests where user_id = ? order by created_at");
    SECTIONS.put("notifications", "select title, body, created_at, read_at from notifications where user_id = ? order by created_at");
  }

  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final CurrentUser currentUser;
  private final Clock clock;

  public DataExportController(JdbcTemplate jdbc, ObjectMapper json, CurrentUser currentUser, Clock clock) {
    this.jdbc = jdbc;
    this.json = json;
    this.currentUser = currentUser;
    this.clock = clock;
  }

  @GetMapping
  @Operation(summary = "Download my personal data as JSON")
  @Transactional(readOnly = true)
  public ResponseEntity<byte[]> export() throws JsonProcessingException {
    UUID me = currentUser.id();
    ObjectNode out = json.createObjectNode().put("exportedAt", Instant.now(clock).toString());
    for (var s : SECTIONS.entrySet()) {
      String rows = jdbc.queryForObject(
          "select coalesce(json_agg(row_to_json(t)), '[]')::text from (" + s.getValue() + ") t", String.class, me);
      out.set(s.getKey(), json.readTree(rows));
    }
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"deutschpath-data.json\"")
        .body(json.writerWithDefaultPrettyPrinter().writeValueAsBytes(out));
  }
}

package com.deutschpath.exercise;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.persistence.AuditedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Container for the exercise module's small entity classes. */
final class ExerciseEntities {
  private ExerciseEntities() {}
}

enum ExerciseType {
  MULTIPLE_CHOICE,
  TRUE_FALSE,
  FILL_BLANK,
  SENTENCE_ORDER,
  MATCHING,
  TRANSLATION,
  SHORT_ANSWER
}

enum AnswerResult {
  CORRECT,
  INCORRECT,
  PARTIAL,
  /** Needs human/AI evaluation; never counted as correct. */
  PENDING_REVIEW
}

@Entity
@Table(name = "exercises")
class Exercise extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "lesson_id")
  UUID lessonId;

  @Column(name = "assessment_id")
  UUID assessmentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 24)
  ExerciseType type;

  @Column(nullable = false, columnDefinition = "text")
  String prompt;

  @Column(length = 500)
  String instructions;

  /** Answer key for option-less types. Never serialized to students. */
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  Map<String, Object> config = new HashMap<>();

  @Column(columnDefinition = "text")
  String explanation;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(name = "objective_id")
  UUID objectiveId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  Skill skill;

  @Column(name = "error_tag", length = 60)
  String errorTag;

  /** The listening clip or reading text this question is about, if any. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "passage_id")
  Passage passage;

  @Column(nullable = false)
  Short points = 1;

  @Column(nullable = false)
  Short position;

  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  List<ExerciseOption> options = new ArrayList<>();

  protected Exercise() {}

  String localized(String base, String field) {
    return com.deutschpath.common.i18n.ContentLang.pick(base, translations, field);
  }

  Exercise(ExerciseType type, String prompt, Skill skill, short position) {
    this.type = type;
    this.prompt = prompt;
    this.skill = skill;
    this.position = position;
  }
}

/** A listening clip (german = transcript) or a reading text. Written only by the content importer. */
@Entity
@Table(name = "lesson_passages")
class Passage {
  @Id UUID id;

  @Column(name = "lesson_id", nullable = false)
  UUID lessonId;

  @Column(nullable = false, length = 16)
  String kind;

  @Column(nullable = false, length = 160)
  String title;

  @Column(nullable = false, columnDefinition = "text")
  String german;

  @Column(name = "audio_url", length = 300)
  String audioUrl;

  @Column(nullable = false)
  Short position;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  Map<String, Map<String, String>> translations = new HashMap<>();

  protected Passage() {}
}

@Entity
@Table(name = "exercise_options")
class ExerciseOption {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "exercise_id")
  Exercise exercise;

  @Column(nullable = false, length = 500)
  String label;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(name = "is_correct", nullable = false)
  boolean correct;

  @Column(nullable = false)
  Short position;

  @Column(length = 8)
  String side;

  @Column(name = "match_key", length = 40)
  String matchKey;

  protected ExerciseOption() {}

  /** Label in the request language (German answers simply have no translation). */
  String localizedLabel() {
    return com.deutschpath.common.i18n.ContentLang.pick(label, translations, "label");
  }

  ExerciseOption(Exercise exercise, String label, boolean correct, short position, String side, String matchKey) {
    this.exercise = exercise;
    this.label = label;
    this.correct = correct;
    this.position = position;
    this.side = side;
    this.matchKey = matchKey;
  }
}

@Entity
@Table(name = "assessments")
class Assessment extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "lesson_id", nullable = false, unique = true)
  UUID lessonId;

  @Column(nullable = false, length = 160)
  String title;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(name = "passing_score", nullable = false)
  Short passingScore = 80;

  @Column(name = "max_attempts")
  Short maxAttempts;

  protected Assessment() {}

  String localizedTitle() {
    return com.deutschpath.common.i18n.ContentLang.pick(title, translations, "title");
  }

  Assessment(UUID lessonId, String title, short passingScore) {
    this.lessonId = lessonId;
    this.title = title;
    this.passingScore = passingScore;
  }
}

@Entity
@Table(name = "assessment_attempts")
class AssessmentAttempt {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "assessment_id", nullable = false)
  UUID assessmentId;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(name = "submitted_at", nullable = false)
  Instant submittedAt;

  @Column(name = "earned_points", nullable = false, precision = 7, scale = 2)
  BigDecimal earnedPoints;

  @Column(name = "max_points", nullable = false, precision = 7, scale = 2)
  BigDecimal maxPoints;

  @Column(name = "score_percent", nullable = false)
  Short scorePercent;

  @Column(nullable = false)
  boolean passed;

  @Column(name = "pending_review", nullable = false)
  boolean pendingReview;

  protected AssessmentAttempt() {}

  AssessmentAttempt(UUID assessmentId, UUID userId, Instant at) {
    this.assessmentId = assessmentId;
    this.userId = userId;
    this.submittedAt = at;
  }
}

@Entity
@Table(name = "student_answers")
class StudentAnswer {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(name = "exercise_id", nullable = false)
  UUID exerciseId;

  @Column(name = "attempt_id")
  UUID attemptId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  Map<String, Object> answer;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  AnswerResult result;

  @Column(nullable = false, precision = 4, scale = 3)
  BigDecimal score;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  protected StudentAnswer() {}

  StudentAnswer(UUID userId, UUID exerciseId, UUID attemptId, Map<String, Object> answer,
      AnswerResult result, BigDecimal score, Instant createdAt) {
    this.userId = userId;
    this.exerciseId = exerciseId;
    this.attemptId = attemptId;
    this.answer = answer;
    this.result = result;
    this.score = score;
    this.createdAt = createdAt;
  }
}

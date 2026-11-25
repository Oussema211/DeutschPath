package com.deutschpath.curriculum;

import com.deutschpath.common.domain.Skill;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Child rows of a lesson. Kept in one file because they are small, owned value-like entities. */
final class LessonParts {
  private LessonParts() {}
}

@Entity
@Table(name = "lesson_objectives")
class LessonObjective {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "lesson_id")
  Lesson lesson;

  @Column(nullable = false, unique = true, length = 40)
  String code;

  @Column(nullable = false, length = 500)
  String description;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  Skill skill;

  @Column(nullable = false)
  Short position;

  protected LessonObjective() {}

  LessonObjective(Lesson lesson, String code, String description, Skill skill, short position) {
    this.lesson = lesson;
    this.code = code;
    this.description = description;
    this.skill = skill;
    this.position = position;
  }
}

@Entity
@Table(name = "lesson_resources")
class LessonResource {
  enum Type {
    VIDEO,
    AUDIO,
    IMAGE,
    DOCUMENT,
    LINK
  }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "lesson_id")
  Lesson lesson;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  Type type;

  @Column(nullable = false, length = 160)
  String title;

  @Column(nullable = false, length = 1000)
  String url;

  @Column(length = 40)
  String provider;

  @Column(name = "duration_seconds")
  Integer durationSeconds;

  @Column(columnDefinition = "text")
  String transcript;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(nullable = false)
  Short position;

  @Column(name = "created_at", nullable = false, updatable = false)
  Instant createdAt;

  protected LessonResource() {}

  LessonResource(Lesson lesson, Type type, String title, String url, short position) {
    this.lesson = lesson;
    this.type = type;
    this.title = title;
    this.url = url;
    this.position = position;
  }

  @PrePersist
  void onCreate() {
    if (createdAt == null) createdAt = Instant.now();
  }
}

@Entity
@Table(name = "lesson_examples")
class LessonExample {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "lesson_id")
  Lesson lesson;

  @Column(nullable = false, length = 500)
  String german;

  @Column(name = "translation_fr", length = 500)
  String translationFr;

  @Column(name = "translation_ar", length = 500)
  String translationAr;

  @Column(name = "translation_en", length = 500)
  String translationEn;

  @Column(length = 500)
  String note;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(nullable = false)
  Short position;

  protected LessonExample() {}

  LessonExample(Lesson lesson, String german, short position) {
    this.lesson = lesson;
    this.german = german;
    this.position = position;
  }
}

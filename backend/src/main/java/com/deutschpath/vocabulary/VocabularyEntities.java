package com.deutschpath.vocabulary;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

final class VocabularyEntities {
  private VocabularyEntities() {}
}

@Entity
@Table(name = "vocabulary_items")
class VocabularyItem {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "lesson_id")
  UUID lessonId;

  @Column(nullable = false, length = 160)
  String german;

  @Column(length = 3)
  String article;

  @Column(length = 160)
  String plural;

  @Column(name = "part_of_speech", nullable = false, length = 16)
  String partOfSpeech;

  @Column(name = "translation_fr", nullable = false, length = 255)
  String translationFr;

  @Column(name = "translation_ar", length = 255)
  String translationAr;

  @Column(name = "translation_en", length = 255)
  String translationEn;

  /** {"en": {"exampleTranslation": "…"}, "ar": {…}} */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(name = "example_de", length = 500)
  String exampleDe;

  @Column(name = "example_translation", length = 500)
  String exampleTranslation;

  @Column(name = "audio_url", length = 1000)
  String audioUrl;

  @Column(name = "cefr_level", nullable = false, length = 4)
  String cefrLevel;

  @Column(name = "is_sample", nullable = false)
  boolean sample;

  @Column(nullable = false)
  Short position = 0;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  protected VocabularyItem() {}
}

/** One student's spaced-repetition state for one item. */
@Entity
@Table(name = "vocabulary_reviews")
class VocabularyReview {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(name = "item_id", nullable = false)
  UUID itemId;

  @Column(name = "ease_factor", nullable = false, precision = 4, scale = 2)
  BigDecimal easeFactor = BigDecimal.valueOf(2.5);

  @Column(name = "interval_days", nullable = false)
  Integer intervalDays = 0;

  @Column(nullable = false)
  Integer repetitions = 0;

  @Column(nullable = false)
  Integer lapses = 0;

  @Column(name = "review_count", nullable = false)
  Integer reviewCount = 0;

  @Column(name = "due_at", nullable = false)
  Instant dueAt;

  @Column(name = "last_reviewed_at")
  Instant lastReviewedAt;

  @Column(name = "last_rating", length = 8)
  String lastRating;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  protected VocabularyReview() {}

  VocabularyReview(UUID userId, UUID itemId, Instant now) {
    this.userId = userId;
    this.itemId = itemId;
    this.dueAt = now;
    this.createdAt = now;
  }

  Sm2Scheduler.State state() {
    return new Sm2Scheduler.State(easeFactor.doubleValue(), intervalDays, repetitions, lapses);
  }

  void apply(Sm2Scheduler.Next next, Sm2Scheduler.Rating rating, Instant now) {
    easeFactor = BigDecimal.valueOf(next.state().ease()).setScale(2, RoundingMode.HALF_UP);
    intervalDays = next.state().intervalDays();
    repetitions = next.state().repetitions();
    lapses = next.state().lapses();
    reviewCount++;
    dueAt = next.dueAt();
    lastReviewedAt = now;
    lastRating = rating.name();
  }
}

@Entity
@Table(name = "revision_sessions")
class RevisionSession {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(nullable = false, length = 16)
  String type = "VOCABULARY";

  @Column(name = "started_at", nullable = false)
  Instant startedAt;

  @Column(name = "completed_at")
  Instant completedAt;

  @Column(name = "items_reviewed", nullable = false)
  Integer itemsReviewed = 0;

  @Column(name = "items_correct", nullable = false)
  Integer itemsCorrect = 0;

  protected RevisionSession() {}

  RevisionSession(UUID userId, Instant now) {
    this.userId = userId;
    this.startedAt = now;
  }
}

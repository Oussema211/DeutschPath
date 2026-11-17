package com.deutschpath.progress;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Stored progress of one student in one lesson. Absence of a row means "not started". */
@Entity
@Table(name = "lesson_progress")
public class LessonProgress {
  public enum Status {
    IN_PROGRESS,
    COMPLETED
  }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(name = "lesson_id", nullable = false)
  private UUID lessonId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private Status status = Status.IN_PROGRESS;

  @Column(name = "best_score")
  private Short bestScore;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  @Column(name = "last_activity_at", nullable = false)
  private Instant lastActivityAt;

  protected LessonProgress() {}

  public LessonProgress(UUID userId, UUID lessonId, Instant now) {
    this.userId = userId;
    this.lessonId = lessonId;
    this.startedAt = now;
    this.lastActivityAt = now;
  }

  public UUID getId() { return id; }
  public UUID getUserId() { return userId; }
  public UUID getLessonId() { return lessonId; }
  public Status getStatus() { return status; }
  public Short getBestScore() { return bestScore; }
  public Instant getStartedAt() { return startedAt; }
  public Instant getCompletedAt() { return completedAt; }
  public Instant getLastActivityAt() { return lastActivityAt; }

  public boolean isCompleted() {
    return status == Status.COMPLETED;
  }

  public void touch(Instant now) {
    lastActivityAt = now;
  }

  public void recordScore(int score, Instant now) {
    if (bestScore == null || score > bestScore) bestScore = (short) score;
    touch(now);
  }

  public void complete(Instant now) {
    if (status != Status.COMPLETED) {
      status = Status.COMPLETED;
      completedAt = now;
    }
    touch(now);
  }
}

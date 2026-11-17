package com.deutschpath.progress;

import com.deutschpath.common.domain.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

final class ProgressEntities {
  private ProgressEntities() {}
}

class StudentSkillId implements Serializable {
  UUID userId;
  Skill skill;

  StudentSkillId() {}

  StudentSkillId(UUID userId, Skill skill) {
    this.userId = userId;
    this.skill = skill;
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof StudentSkillId s && Objects.equals(userId, s.userId) && skill == s.skill;
  }

  @Override
  public int hashCode() {
    return Objects.hash(userId, skill);
  }
}

/** Exponentially weighted skill score: recent answers matter more than old ones. */
@Entity
@Table(name = "student_skills")
@IdClass(StudentSkillId.class)
class StudentSkill {
  static final double ALPHA = 0.2;

  @Id
  @Column(name = "user_id")
  UUID userId;

  @Id
  @Enumerated(EnumType.STRING)
  @Column(length = 16)
  Skill skill;

  @Column(nullable = false, precision = 5, scale = 2)
  BigDecimal score = BigDecimal.ZERO;

  @Column(nullable = false)
  Integer attempts = 0;

  @Column(nullable = false)
  Integer correct = 0;

  @Column(name = "updated_at", nullable = false)
  Instant updatedAt;

  protected StudentSkill() {}

  StudentSkill(UUID userId, Skill skill, Instant now) {
    this.userId = userId;
    this.skill = skill;
    this.updatedAt = now;
  }

  void record(double outcome, Instant now) {
    double current = attempts == 0 ? outcome * 100 : score.doubleValue() + ALPHA * (outcome * 100 - score.doubleValue());
    score = BigDecimal.valueOf(Math.max(0, Math.min(100, current))).setScale(2, RoundingMode.HALF_UP);
    attempts++;
    if (outcome >= 0.999) correct++;
    updatedAt = now;
  }
}

@Entity
@Table(name = "student_errors")
class StudentError {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(name = "error_tag", nullable = false, length = 60)
  String errorTag;

  @Column(name = "objective_id")
  UUID objectiveId;

  @Column(name = "last_exercise_id")
  UUID lastExerciseId;

  @Column(nullable = false)
  Integer occurrences = 1;

  @Column(name = "first_seen_at", nullable = false)
  Instant firstSeenAt;

  @Column(name = "last_seen_at", nullable = false)
  Instant lastSeenAt;

  @Column(name = "resolved_at")
  Instant resolvedAt;

  protected StudentError() {}

  StudentError(UUID userId, String errorTag, UUID objectiveId, UUID exerciseId, Instant now) {
    this.userId = userId;
    this.errorTag = errorTag;
    this.objectiveId = objectiveId;
    this.lastExerciseId = exerciseId;
    this.firstSeenAt = now;
    this.lastSeenAt = now;
    this.occurrences = 0;
  }

  void occurred(UUID objectiveId, UUID exerciseId, Instant now) {
    occurrences++;
    lastSeenAt = now;
    lastExerciseId = exerciseId;
    if (objectiveId != null) this.objectiveId = objectiveId;
    resolvedAt = null;
  }

  void resolved(Instant now) {
    if (resolvedAt == null) resolvedAt = now;
  }
}

@Entity
@Table(name = "student_achievements")
class StudentAchievement {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(nullable = false, length = 40)
  String code;

  @Column(name = "unlocked_at", nullable = false)
  Instant unlockedAt;

  protected StudentAchievement() {}

  StudentAchievement(UUID userId, String code, Instant at) {
    this.userId = userId;
    this.code = code;
    this.unlockedAt = at;
  }
}

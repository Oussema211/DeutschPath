package com.deutschpath.user;

import com.deutschpath.common.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Learner preferences and position in the curriculum. References to curriculum rows are plain ids
 * so the user module does not depend on curriculum entities.
 */
@Entity
@Table(name = "student_profiles")
public class StudentProfile extends AuditedEntity {

  public enum DerjaScript {
    ARABIC,
    LATIN
  }

  public enum LearningGoal {
    AUSBILDUNG,
    STUDIUM,
    PFLEGE,
    FAMILY,
    EXAM,
    WORK,
    PERSONAL
  }

  @Id
  @Column(name = "user_id")
  private UUID userId;

  @Column(name = "display_name", nullable = false, length = 80)
  private String displayName;

  @Column(name = "ui_locale", nullable = false, length = 8)
  private String uiLocale = "fr";

  @Enumerated(EnumType.STRING)
  @Column(name = "derja_script", nullable = false, length = 8)
  private DerjaScript derjaScript = DerjaScript.ARABIC;

  @Enumerated(EnumType.STRING)
  @Column(name = "learning_goal", length = 24)
  private LearningGoal learningGoal;

  @Column(name = "daily_minutes")
  private Short dailyMinutes;

  @Column(name = "target_level", length = 4)
  private String targetLevel;

  @Column(name = "target_date")
  private LocalDate targetDate;

  @Column(name = "current_course_id")
  private UUID currentCourseId;

  @Column(name = "current_level_id")
  private UUID currentLevelId;

  @Column(name = "onboarding_completed_at")
  private Instant onboardingCompletedAt;

  protected StudentProfile() {}

  public StudentProfile(UUID userId, String displayName) {
    this.userId = userId;
    this.displayName = displayName;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getUiLocale() {
    return uiLocale;
  }

  public void setUiLocale(String uiLocale) {
    this.uiLocale = uiLocale;
  }

  public DerjaScript getDerjaScript() {
    return derjaScript;
  }

  public void setDerjaScript(DerjaScript derjaScript) {
    this.derjaScript = derjaScript;
  }

  public LearningGoal getLearningGoal() {
    return learningGoal;
  }

  public void setLearningGoal(LearningGoal learningGoal) {
    this.learningGoal = learningGoal;
  }

  public Short getDailyMinutes() {
    return dailyMinutes;
  }

  public void setDailyMinutes(Short dailyMinutes) {
    this.dailyMinutes = dailyMinutes;
  }

  public String getTargetLevel() {
    return targetLevel;
  }

  public void setTargetLevel(String targetLevel) {
    this.targetLevel = targetLevel;
  }

  public LocalDate getTargetDate() {
    return targetDate;
  }

  public void setTargetDate(LocalDate targetDate) {
    this.targetDate = targetDate;
  }

  public UUID getCurrentCourseId() {
    return currentCourseId;
  }

  public UUID getCurrentLevelId() {
    return currentLevelId;
  }

  public void placeIn(UUID courseId, UUID levelId) {
    this.currentCourseId = courseId;
    this.currentLevelId = levelId;
  }

  public Instant getOnboardingCompletedAt() {
    return onboardingCompletedAt;
  }

  public void markOnboardingCompleted(Instant at) {
    if (onboardingCompletedAt == null) onboardingCompletedAt = at;
  }

  public boolean isOnboardingCompleted() {
    return onboardingCompletedAt != null;
  }
}

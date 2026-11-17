package com.deutschpath.dashboard;

import com.deutschpath.progress.AchievementService.AchievementView;
import com.deutschpath.progress.ProgressQueries.SkillScore;
import com.deutschpath.vocabulary.VocabularyService.SessionView;
import com.deutschpath.vocabulary.VocabularyService.Stats;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Student read models. Every number here is computed from stored data; when the student has not
 * done anything yet, values are zero/empty — never invented.
 */
public final class DashboardDtos {
  private DashboardDtos() {}

  public record CourseRef(UUID id, String title, boolean sample) {}

  public record LevelRef(UUID id, String cefr, String title) {}

  public record Overall(int completed, int total, int percent) {}

  public record NextLesson(
      UUID id, String title, String summary, int estimatedMinutes, String state, String moduleTitle, String cefr, String reason) {}

  public record ModuleProgress(UUID id, String title, String cefr, int completed, int total) {}

  public record WeakArea(String tag, String label, int occurrences, Instant lastSeenAt, String objective, UUID lessonId, String lessonTitle) {}

  public record Activity(String type, String title, Instant at, Integer score, UUID lessonId) {}

  public record Dashboard(
      String displayName,
      boolean onboardingCompleted,
      CourseRef course,
      LevelRef currentLevel,
      Overall overall,
      NextLesson nextLesson,
      ModuleProgress currentModule,
      List<WeakArea> weakAreas,
      List<SkillScore> skills,
      Stats vocabulary,
      List<Activity> recentActivity,
      int streakDays,
      int dailyGoalMinutes,
      List<AchievementView> achievements,
      long unreadNotifications) {}

  public record LevelProgress(String cefr, String title, int completed, int total) {}

  public record CompletedLesson(UUID id, String title, String cefr, Integer bestScore, Instant completedAt) {}

  public record Objectives(int mastered, int total) {}

  public record Progress(
      CourseRef course,
      Overall overall,
      List<LevelProgress> levels,
      List<CompletedLesson> completedLessons,
      List<SkillScore> skills,
      Objectives objectives,
      List<WeakArea> weakAreas,
      List<Activity> assessments,
      Stats vocabulary,
      List<LocalDate> activeDays,
      int streakDays,
      List<AchievementView> achievements) {}

  public record LessonToReview(UUID id, String title, Integer bestScore, String reason) {}

  public record Revision(
      Stats vocabulary,
      List<WeakArea> weakAreas,
      List<LessonToReview> lessonsToReview,
      List<SessionView> recentSessions) {}
}

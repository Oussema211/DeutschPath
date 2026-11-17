package com.deutschpath.curriculum;

import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.StudentCourseView;
import java.util.UUID;

/**
 * Extension points implemented by other modules, so curriculum never depends on them
 * (dependency inversion keeps the module graph acyclic).
 */
public final class CurriculumSpi {
  private CurriculumSpi() {}

  /** Implemented by the progress module: per-student lesson states and next recommendation. */
  public interface LessonStateProvider {
    StudentCourseView viewFor(UUID userId, CourseStructure course);
  }

  /** Implemented by the exercise module: what a student can do in a lesson. */
  public interface LessonActivityProvider {
    ActivitySummary summaryFor(UUID userId, UUID lessonId);
  }

  public record AssessmentSummary(
      UUID id,
      String title,
      int passingScore,
      int questionCount,
      Integer maxAttempts,
      int attemptsUsed,
      Integer bestScore,
      boolean passed) {}

  public record ActivitySummary(
      int practiceExerciseCount, int practiceExercisesAttempted, AssessmentSummary assessment) {}
}

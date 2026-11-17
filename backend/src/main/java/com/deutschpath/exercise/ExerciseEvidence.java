package com.deutschpath.exercise;

import com.deutschpath.curriculum.CurriculumSpi.ActivitySummary;
import com.deutschpath.curriculum.CurriculumSpi.AssessmentSummary;
import com.deutschpath.curriculum.CurriculumSpi.LessonActivityProvider;
import com.deutschpath.progress.LessonCompletionService.CompletionEvidence;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Exposes exercise facts to the progress and curriculum modules through their SPIs. */
@Component
@Transactional(readOnly = true)
class ExerciseEvidence implements CompletionEvidence, LessonActivityProvider {
  private final ExerciseRepository exercises;
  private final AssessmentRepository assessments;
  private final AssessmentAttemptRepository attempts;
  private final StudentAnswerRepository answers;

  ExerciseEvidence(
      ExerciseRepository exercises,
      AssessmentRepository assessments,
      AssessmentAttemptRepository attempts,
      StudentAnswerRepository answers) {
    this.exercises = exercises;
    this.assessments = assessments;
    this.attempts = attempts;
    this.answers = answers;
  }

  @Override
  public boolean hasAssessment(UUID lessonId) {
    return assessments.findByLessonId(lessonId).filter(a -> exercises.countByAssessment(a.id) > 0).isPresent();
  }

  @Override
  public boolean assessmentPassed(UUID userId, UUID lessonId) {
    return assessments.findByLessonId(lessonId).map(a -> attempts.hasPassed(userId, a.id)).orElse(false);
  }

  @Override
  public boolean allPracticeAttempted(UUID userId, UUID lessonId) {
    List<UUID> ids = exercises.findPracticeByLesson(lessonId).stream().map(e -> e.id).toList();
    return ids.isEmpty() || answers.countDistinctAnswered(userId, ids) == ids.size();
  }

  @Override
  public ActivitySummary summaryFor(UUID userId, UUID lessonId) {
    List<UUID> practice = exercises.findPracticeByLesson(lessonId).stream().map(e -> e.id).toList();
    int attempted = practice.isEmpty() ? 0 : answers.countDistinctAnswered(userId, practice);
    AssessmentSummary assessment =
        assessments
            .findByLessonId(lessonId)
            .map(a -> {
              Short best = attempts.bestScore(userId, a.id);
              return new AssessmentSummary(
                  a.id, a.title, a.passingScore, exercises.countByAssessment(a.id),
                  a.maxAttempts == null ? null : a.maxAttempts.intValue(),
                  attempts.countByUserIdAndAssessmentId(userId, a.id),
                  best == null ? null : best.intValue(), attempts.hasPassed(userId, a.id));
            })
            .orElse(null);
    return new ActivitySummary(practice.size(), attempted, assessment);
  }
}

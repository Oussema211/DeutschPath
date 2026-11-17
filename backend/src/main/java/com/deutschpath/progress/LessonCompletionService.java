package com.deutschpath.progress;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CompletionRule;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Enforces completion rules server-side; the client can never mark a lesson complete on its own. */
@Service
public class LessonCompletionService {

  /** Implemented by the exercise module (dependency inversion: progress never imports it). */
  public interface CompletionEvidence {
    boolean hasAssessment(UUID lessonId);

    boolean assessmentPassed(UUID userId, UUID lessonId);

    boolean allPracticeAttempted(UUID userId, UUID lessonId);
  }

  private final LessonAccessService access;
  private final LessonProgressRepository progress;
  private final CompletionEvidence evidence;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public LessonCompletionService(
      LessonAccessService access,
      LessonProgressRepository progress,
      CompletionEvidence evidence,
      ApplicationEventPublisher events,
      Clock clock) {
    this.access = access;
    this.progress = progress;
    this.evidence = evidence;
    this.events = events;
    this.clock = clock;
  }

  /** Explicit completion request (POST /api/lessons/{id}/complete). */
  @Transactional
  public LessonProgress complete(UUID userId, UUID lessonId) {
    CourseStructure course = access.requireUnlocked(userId, lessonId);
    LessonNode lesson = course.lesson(lessonId);
    String missing = missingRequirement(userId, lesson);
    if (missing != null) {
      throw ApiException.conflict("COMPLETION_REQUIREMENTS_NOT_MET", missing);
    }
    return markCompleted(userId, lessonId);
  }

  /** Called after a passed assessment: completes the lesson if its rule is now satisfied. */
  @Transactional
  public void completeIfSatisfied(UUID userId, UUID lessonId) {
    CourseStructure course = access.requireUnlocked(userId, lessonId);
    if (missingRequirement(userId, course.lesson(lessonId)) == null) markCompleted(userId, lessonId);
  }

  /** Null when all requirements are met, otherwise a student-readable reason. */
  String missingRequirement(UUID userId, LessonNode lesson) {
    CompletionRule rule = lesson.completionRule();
    if (rule == CompletionRule.ASSESSMENT_PASSED && !evidence.hasAssessment(lesson.id())) {
      rule = CompletionRule.EXERCISES_ATTEMPTED; // no mastery check configured yet
    }
    return switch (rule) {
      case ASSESSMENT_PASSED ->
          evidence.assessmentPassed(userId, lesson.id()) ? null : "Pass the lesson check to complete this lesson.";
      case EXERCISES_ATTEMPTED ->
          evidence.allPracticeAttempted(userId, lesson.id()) ? null : "Answer every practice exercise first.";
      case MANUAL -> null;
    };
  }

  private LessonProgress markCompleted(UUID userId, UUID lessonId) {
    Instant now = Instant.now(clock);
    LessonProgress p =
        progress
            .findByUserIdAndLessonId(userId, lessonId)
            .orElseGet(() -> progress.save(new LessonProgress(userId, lessonId, now)));
    boolean firstTime = !p.isCompleted();
    p.complete(now);
    if (firstTime) {
      progress.flush();
      events.publishEvent(new ProgressEvents.LessonCompleted(userId, lessonId, progress.countCompleted(userId)));
    }
    return p;
  }
}

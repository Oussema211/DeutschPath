package com.deutschpath.exercise;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.exercise.ExerciseDtos.AssessmentAnswer;
import com.deutschpath.exercise.ExerciseDtos.AssessmentResult;
import com.deutschpath.exercise.ExerciseDtos.AssessmentView;
import com.deutschpath.exercise.ExerciseDtos.Feedback;
import com.deutschpath.progress.LearningRecorder;
import com.deutschpath.progress.LessonAccessService;
import com.deutschpath.progress.LessonCompletionService;
import com.deutschpath.progress.ProgressEvents;
import com.deutschpath.progress.LessonProgressRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lesson mastery checks: submitted as a whole, scored on the server, thresholds per assessment. */
@Service
public class AssessmentService {
  private final AssessmentRepository assessments;
  private final AssessmentAttemptRepository attempts;
  private final ExerciseRepository exercises;
  private final ExerciseGrader grader;
  private final ExerciseService exerciseService;
  private final LessonAccessService access;
  private final LearningRecorder recorder;
  private final LessonCompletionService completion;
  private final LessonProgressRepository progress;
  private final CurriculumQueryService curriculum;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public AssessmentService(
      AssessmentRepository assessments,
      AssessmentAttemptRepository attempts,
      ExerciseRepository exercises,
      ExerciseGrader grader,
      ExerciseService exerciseService,
      LessonAccessService access,
      LearningRecorder recorder,
      LessonCompletionService completion,
      LessonProgressRepository progress,
      CurriculumQueryService curriculum,
      ApplicationEventPublisher events,
      Clock clock) {
    this.assessments = assessments;
    this.attempts = attempts;
    this.exercises = exercises;
    this.grader = grader;
    this.exerciseService = exerciseService;
    this.access = access;
    this.recorder = recorder;
    this.completion = completion;
    this.progress = progress;
    this.curriculum = curriculum;
    this.events = events;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public AssessmentView get(UUID userId, UUID assessmentId) {
    Assessment a = assessments.findById(assessmentId).orElseThrow(() -> ApiException.notFound("Assessment"));
    access.requireUnlocked(userId, a.lessonId);
    int used = attempts.countByUserIdAndAssessmentId(userId, a.id);
    Short best = attempts.bestScore(userId, a.id);
    return new AssessmentView(
        a.id, a.lessonId, a.localizedTitle(), a.passingScore,
        a.maxAttempts == null ? null : a.maxAttempts.intValue(), used,
        best == null ? null : best.intValue(), attempts.hasPassed(userId, a.id),
        a.maxAttempts == null || used < a.maxAttempts,
        exercises.findByAssessment(a.id).stream().map(e -> ExerciseService.toView(e, null)).toList());
  }

  @Transactional
  public AssessmentResult submit(UUID userId, UUID assessmentId, List<AssessmentAnswer> submitted) {
    Assessment a = assessments.findById(assessmentId).orElseThrow(() -> ApiException.notFound("Assessment"));
    CourseStructure course = access.requireUnlocked(userId, a.lessonId);
    int used = attempts.countByUserIdAndAssessmentId(userId, a.id);
    if (a.maxAttempts != null && used >= a.maxAttempts) {
      throw new ApiException(HttpStatus.CONFLICT, "NO_ATTEMPTS_LEFT", "You have used all attempts for this check.");
    }

    List<Exercise> questions = exercises.findByAssessment(a.id);
    Map<UUID, Map<String, Object>> byExercise = new HashMap<>();
    for (AssessmentAnswer ans : submitted) {
      if (byExercise.put(ans.exerciseId(), ans.answer()) != null) {
        throw ApiException.badRequest("INVALID_ANSWER", "Each question can only be answered once.");
      }
    }
    var questionIds = new HashSet<UUID>();
    questions.forEach(q -> questionIds.add(q.id));
    if (!questionIds.equals(byExercise.keySet())) {
      throw ApiException.badRequest("INCOMPLETE_ASSESSMENT", "Answer every question of the check.");
    }

    String cefr = course.lesson(a.lessonId).module().level().cefr();
    var objectives = curriculum.objectivesOf(a.lessonId);

    // 1. Grade everything first (no writes), so an invalid answer rejects the whole submission.
    Map<UUID, ExerciseGrader.Grade> grades = new HashMap<>();
    double earned = 0;
    double max = 0;
    boolean pending = false;
    for (Exercise q : questions) {
      ExerciseGrader.Grade g = grader.grade(q, byExercise.get(q.id), cefr, userId);
      grades.put(q.id, g);
      if (g.result() == AnswerResult.PENDING_REVIEW) {
        pending = true; // excluded from the score; never counted as correct
      } else {
        earned += g.score() * q.points;
        max += q.points;
      }
    }
    int score = max == 0 ? 0 : (int) Math.floor(earned * 100 / max + 1e-9);
    boolean passed = max > 0 && score >= a.passingScore;

    // 2. Persist the attempt, then its answers and learning signals.
    AssessmentAttempt attempt = new AssessmentAttempt(a.id, userId, Instant.now(clock));
    attempt.earnedPoints = BigDecimal.valueOf(earned).setScale(2, RoundingMode.HALF_UP);
    attempt.maxPoints = BigDecimal.valueOf(max).setScale(2, RoundingMode.HALF_UP);
    attempt.scorePercent = (short) score;
    attempt.passed = passed;
    attempt.pendingReview = pending;
    attempts.saveAndFlush(attempt);

    List<Feedback> feedback = new ArrayList<>();
    for (Exercise q : questions) {
      ExerciseGrader.Grade g = grades.get(q.id);
      exerciseService.save(userId, q, attempt.id, byExercise.get(q.id), g);
      recorder.record(userId, ExerciseService.signal(q, a.lessonId, g));
      feedback.add(ExerciseService.feedback(q, g, objectives));
    }

    recorder.recordAssessmentScore(userId, a.lessonId, score);
    events.publishEvent(new ProgressEvents.AssessmentSubmitted(userId, a.lessonId, score, passed));
    if (passed) completion.completeIfSatisfied(userId, a.lessonId);
    boolean completed =
        progress.findByUserIdAndLessonId(userId, a.lessonId).map(p -> p.isCompleted()).orElse(false);

    return new AssessmentResult(
        attempt.id, score, a.passingScore, passed, pending, completed, used + 1,
        a.maxAttempts == null ? null : a.maxAttempts.intValue(), feedback);
  }
}

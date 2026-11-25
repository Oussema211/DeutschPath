package com.deutschpath.exercise;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only exercise facts for dashboards, always for one given student. */
@Service
@Transactional(readOnly = true)
public class ExerciseQueries {
  /**
   * An objective is mastered when the student has answered at least two of its exercises (or all,
   * if it has fewer) and ≥ 80% of those latest answers are correct.
   */
  public static final double MASTERY_THRESHOLD = 0.8;

  private final ExerciseRepository exercises;
  private final AssessmentRepository assessments;
  private final AssessmentAttemptRepository attempts;
  private final StudentAnswerRepository answers;

  public ExerciseQueries(
      ExerciseRepository exercises,
      AssessmentRepository assessments,
      AssessmentAttemptRepository attempts,
      StudentAnswerRepository answers) {
    this.exercises = exercises;
    this.assessments = assessments;
    this.attempts = attempts;
    this.answers = answers;
  }

  public record AttemptRecord(UUID lessonId, String assessmentTitle, int scorePercent, boolean passed, Instant submittedAt) {}

  public List<AttemptRecord> recentAttempts(UUID userId, int limit) {
    List<AssessmentAttempt> list = attempts.findByUserIdOrderBySubmittedAtDesc(userId, PageRequest.of(0, limit));
    Map<UUID, Assessment> byId = new HashMap<>();
    assessments.findAllById(list.stream().map(a -> a.assessmentId).distinct().toList()).forEach(a -> byId.put(a.id, a));
    return list.stream()
        .filter(a -> byId.containsKey(a.assessmentId))
        .map(a -> new AttemptRecord(byId.get(a.assessmentId).lessonId, byId.get(a.assessmentId).localizedTitle(),
            a.scorePercent, a.passed, a.submittedAt))
        .toList();
  }

  /** Lesson an exercise belongs to (directly, or through its assessment). */
  public Optional<UUID> lessonOf(UUID exerciseId) {
    return exercises.findById(exerciseId).flatMap(e -> e.lessonId != null
        ? Optional.of(e.lessonId)
        : assessments.findById(e.assessmentId).map(a -> a.lessonId));
  }

  /** Objective ids (of the given lessons) this student has mastered. */
  public Set<UUID> masteredObjectives(UUID userId, Collection<UUID> lessonIds) {
    if (lessonIds.isEmpty()) return Set.of();
    List<Exercise> all = new java.util.ArrayList<>();
    for (UUID lessonId : lessonIds) {
      all.addAll(exercises.findPracticeByLesson(lessonId));
      assessments.findByLessonId(lessonId).ifPresent(a -> all.addAll(exercises.findByAssessment(a.id)));
    }
    List<Exercise> withObjective = all.stream().filter(e -> e.objectiveId != null).toList();
    if (withObjective.isEmpty()) return Set.of();
    Map<UUID, AnswerResult> latest = new HashMap<>();
    answers.latestPerExercise(userId, withObjective.stream().map(e -> e.id).toList())
        .forEach(a -> latest.put(a.exerciseId, a.result));

    Map<UUID, int[]> perObjective = new HashMap<>(); // [correct, answered, total]
    for (Exercise e : withObjective) {
      int[] c = perObjective.computeIfAbsent(e.objectiveId, k -> new int[3]);
      c[2]++;
      AnswerResult r = latest.get(e.id);
      if (r != null && r != AnswerResult.PENDING_REVIEW) {
        c[1]++;
        if (r == AnswerResult.CORRECT) c[0]++;
      }
    }
    Set<UUID> mastered = new HashSet<>();
    perObjective.forEach((id, c) -> {
      int required = Math.min(2, c[2]);
      if (c[1] >= required && c[1] > 0 && (double) c[0] / c[1] >= MASTERY_THRESHOLD) mastered.add(id);
    });
    return mastered;
  }

  public List<Instant> answerTimestamps(UUID userId, Instant since) {
    return answers.activityTimestamps(userId, since);
  }
}

package com.deutschpath.exercise;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Student-facing exercise shapes. Never contain correctness flags, match keys or answer keys. */
public final class ExerciseDtos {
  private ExerciseDtos() {}

  public record OptionView(UUID id, String label, String side) {}

  /** text is null for a listening clip inside a check: the transcript would give the answers away. */
  public record PassageView(UUID id, String kind, String title, String text, String audioUrl) {}

  public record ExerciseView(
      UUID id,
      String type,
      String prompt,
      String instructions,
      String skill,
      int points,
      int position,
      UUID objectiveId,
      List<OptionView> options,
      Integer blankCount,
      LastAnswer lastAnswer,
      PassageView passage) {}

  /** The student's own latest result on a practice exercise (no answer key). */
  public record LastAnswer(String result, Instant answeredAt) {}

  public record ObjectiveRef(UUID id, String description) {}

  public record Feedback(
      UUID exerciseId,
      String result,
      double score,
      boolean correct,
      String correctAnswer,
      String explanation,
      String evaluatorFeedback,
      ObjectiveRef objective) {}

  public record SubmitRequest(@NotNull(message = "Answer is required.") Map<String, Object> answer) {}

  public record AssessmentAnswer(@NotNull UUID exerciseId, @NotNull Map<String, Object> answer) {}

  public record AssessmentSubmitRequest(
      @NotEmpty(message = "Answer every question.") @Size(max = 100) List<@Valid AssessmentAnswer> answers) {}

  public record AttemptView(UUID id, Instant submittedAt, int scorePercent, boolean passed, boolean pendingReview) {}

  public record AssessmentView(
      UUID id,
      UUID lessonId,
      String title,
      int passingScore,
      Integer maxAttempts,
      int attemptsUsed,
      Integer bestScore,
      boolean passed,
      boolean canAttempt,
      List<ExerciseView> exercises) {}

  public record AssessmentResult(
      UUID attemptId,
      int scorePercent,
      int passingScore,
      boolean passed,
      boolean pendingReview,
      boolean lessonCompleted,
      int attemptsUsed,
      Integer maxAttempts,
      List<Feedback> feedback) {}

  /** {@code due}: how many questions are waiting in total, {@code exercises}: this round. */
  public record Review(int due, List<ExerciseView> exercises) {}
}

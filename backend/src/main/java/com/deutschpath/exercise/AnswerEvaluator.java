package com.deutschpath.exercise;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Evaluation of free-text answers that cannot be graded deterministically: SHORT_ANSWER (against
 * the teacher's rubric / sample answer) and TRANSLATION answers that match none of the accepted
 * translations exactly. An implementation must return a verdict only when confident; otherwise
 * empty, and the deterministic result stands. It must never invent grading criteria.
 */
public interface AnswerEvaluator {

  enum Kind {
    SHORT_ANSWER,
    TRANSLATION
  }

  /**
   * @param userId who answered (quota accounting); null disables AI evaluation
   * @param acceptedAnswers teacher-provided correct answers (the answer key)
   */
  record Request(
      UUID userId,
      UUID exerciseId,
      Kind kind,
      String prompt,
      String rubric,
      String sampleAnswer,
      List<String> acceptedAnswers,
      String studentAnswer,
      String cefrLevel) {
    public Request {
      acceptedAnswers = acceptedAnswers == null ? List.of() : List.copyOf(acceptedAnswers);
    }
  }

  record Verdict(boolean correct, double score, String feedback) {}

  Optional<Verdict> evaluate(Request request);

  boolean available();
}

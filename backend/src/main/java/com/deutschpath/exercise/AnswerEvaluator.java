package com.deutschpath.exercise;

import java.util.Optional;

/**
 * Evaluation of free-text answers that cannot be graded deterministically (SHORT_ANSWER). A future
 * AI implementation must return a verdict only when confident; otherwise empty, and the answer
 * stays PENDING_REVIEW. It must never upgrade an answer to correct without evidence.
 */
public interface AnswerEvaluator {

  record Request(String prompt, String rubric, String sampleAnswer, String studentAnswer, String cefrLevel) {}

  record Verdict(boolean correct, double score, String feedback) {}

  Optional<Verdict> evaluate(Request request);

  boolean available();
}

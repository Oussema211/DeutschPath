package com.deutschpath.curriculum;

/** What a student must do before a lesson counts as completed. Enforced server-side. */
public enum CompletionRule {
  /** The lesson's mastery check must be passed (score ≥ assessment passing score). */
  ASSESSMENT_PASSED,
  /** Every practice exercise must have been answered at least once. */
  EXERCISES_ATTEMPTED,
  /** Content-only lesson (e.g. an introduction video): the student confirms completion. */
  MANUAL
}

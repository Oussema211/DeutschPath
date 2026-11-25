package com.deutschpath.progress;

import com.deutschpath.common.domain.Skill;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records the learning signal of each graded answer: lesson activity, skill scores and repeated
 * mistakes. Pending (unevaluated) answers carry no signal and are ignored.
 */
@Service
public class LearningRecorder {
  private final LessonProgressRepository progress;
  private final StudentSkillRepository skills;
  private final StudentErrorRepository errors;
  private final Clock clock;

  public LearningRecorder(
      LessonProgressRepository progress,
      StudentSkillRepository skills,
      StudentErrorRepository errors,
      Clock clock) {
    this.progress = progress;
    this.skills = skills;
    this.errors = errors;
    this.clock = clock;
  }

  public enum Outcome {
    CORRECT,
    PARTIAL,
    INCORRECT,
    PENDING
  }

  public record AnswerSignal(
      UUID lessonId, UUID exerciseId, UUID objectiveId, Skill skill, String errorTag, Outcome outcome, double score) {}

  @Transactional
  public void record(UUID userId, AnswerSignal s) {
    Instant now = Instant.now(clock);
    progress
        .findByUserIdAndLessonId(userId, s.lessonId())
        .orElseGet(() -> progress.save(new LessonProgress(userId, s.lessonId(), now)))
        .touch(now);

    if (s.outcome() == Outcome.PENDING) return;

    StudentSkill skill =
        skills
            .findById(new StudentSkillId(userId, s.skill()))
            .orElseGet(() -> skills.save(new StudentSkill(userId, s.skill(), now)));
    skill.record(s.score(), now);

    if (s.errorTag() == null || s.errorTag().isBlank()) return;
    if (s.outcome() == Outcome.CORRECT) {
      errors.findByUserIdAndErrorTag(userId, s.errorTag()).ifPresent(e -> e.resolved(now));
    } else {
      StudentError e =
          errors
              .findByUserIdAndErrorTag(userId, s.errorTag())
              .orElseGet(() -> errors.save(new StudentError(userId, s.errorTag(), s.objectiveId(), s.exerciseId(), now)));
      e.occurred(s.objectiveId(), s.exerciseId(), now);
    }
  }

  /**
   * Learning signal from work outside a lesson (AI writing/speaking feedback, generated practice):
   * updates the skill score and adds each detected mistake to the student's repeated errors, which
   * the revision center and the AI tutor read.
   */
  @Transactional
  public void recordFreePractice(UUID userId, Skill skill, double score, java.util.Collection<String> errorTags) {
    Instant now = Instant.now(clock);
    StudentSkill s =
        skills
            .findById(new StudentSkillId(userId, skill))
            .orElseGet(() -> skills.save(new StudentSkill(userId, skill, now)));
    s.record(Math.max(0, Math.min(1, score)), now);
    for (String tag : new java.util.LinkedHashSet<>(errorTags)) {
      if (tag == null || tag.isBlank()) continue;
      errors
          .findByUserIdAndErrorTag(userId, tag)
          .ifPresentOrElse(
              e -> e.occurred(null, null, now),
              () -> errors.save(new StudentError(userId, tag, null, null, now)));
    }
  }

  /** Stores the best assessment score on the lesson. */
  @Transactional
  public void recordAssessmentScore(UUID userId, UUID lessonId, int scorePercent) {
    Instant now = Instant.now(clock);
    progress
        .findByUserIdAndLessonId(userId, lessonId)
        .orElseGet(() -> progress.save(new LessonProgress(userId, lessonId, now)))
        .recordScore(scorePercent, now);
  }
}

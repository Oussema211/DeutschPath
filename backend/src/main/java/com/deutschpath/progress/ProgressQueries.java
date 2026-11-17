package com.deutschpath.progress;

import com.deutschpath.common.domain.Skill;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only progress facts for dashboards. Every query is scoped by the caller's user id. */
@Service
@Transactional(readOnly = true)
public class ProgressQueries {
  private final StudentSkillRepository skills;
  private final StudentErrorRepository errors;
  private final LessonProgressRepository lessons;

  public ProgressQueries(StudentSkillRepository skills, StudentErrorRepository errors, LessonProgressRepository lessons) {
    this.skills = skills;
    this.errors = errors;
    this.lessons = lessons;
  }

  public record SkillScore(Skill skill, double score, int attempts, int correct) {}

  public record OpenError(String tag, int occurrences, Instant lastSeenAt, UUID objectiveId, UUID lastExerciseId) {}

  public record LessonActivity(UUID lessonId, String status, Integer bestScore, Instant startedAt, Instant completedAt, Instant lastActivityAt) {}

  public List<SkillScore> skills(UUID userId) {
    return skills.findByUserId(userId).stream()
        .map(s -> new SkillScore(s.skill, s.score.doubleValue(), s.attempts, s.correct))
        .sorted((a, b) -> a.skill().compareTo(b.skill()))
        .toList();
  }

  public List<OpenError> openErrors(UUID userId, int limit) {
    return errors.findOpen(userId).stream()
        .limit(limit)
        .map(e -> new OpenError(e.errorTag, e.occurrences, e.lastSeenAt, e.objectiveId, e.lastExerciseId))
        .toList();
  }

  public List<LessonActivity> lessonActivity(UUID userId) {
    return lessons.findByUserIdOrderByLastActivityAtDesc(userId).stream()
        .map(p -> new LessonActivity(
            p.getLessonId(), p.getStatus().name(),
            p.getBestScore() == null ? null : p.getBestScore().intValue(),
            p.getStartedAt(), p.getCompletedAt(), p.getLastActivityAt()))
        .toList();
  }
}

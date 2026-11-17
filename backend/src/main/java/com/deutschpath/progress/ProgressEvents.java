package com.deutschpath.progress;

import java.util.UUID;

/** Domain events published by the progress module (consumed synchronously, same transaction). */
public final class ProgressEvents {
  private ProgressEvents() {}

  public record LessonCompleted(UUID userId, UUID lessonId, long totalCompleted) {}

  public record AssessmentSubmitted(UUID userId, UUID lessonId, int scorePercent, boolean passed) {}

  public record RevisionSessionCompleted(UUID userId, int itemsReviewed) {}
}

package com.deutschpath.curriculum;

import com.deutschpath.curriculum.CurriculumSpi.ActivitySummary;
import com.deutschpath.curriculum.CurriculumViews.ExampleView;
import com.deutschpath.curriculum.CurriculumViews.LessonState;
import com.deutschpath.curriculum.CurriculumViews.ObjectiveView;
import com.deutschpath.curriculum.CurriculumViews.ResourceView;
import java.util.List;
import java.util.UUID;

/** Student-facing curriculum API shapes, enriched with that student's progress. */
public final class CurriculumDtos {
  private CurriculumDtos() {}

  public record Counts(int completed, int total) {}

  public record LevelItem(UUID id, String cefr, String title, String description, int position, Counts lessons) {}

  public record CourseItem(
      UUID id, String slug, String title, String description, boolean sample, List<LevelItem> levels, Counts lessons) {}

  public record LevelRef(UUID id, String cefr, String title) {}

  public record ModuleItem(
      UUID id,
      String slug,
      String title,
      String description,
      int position,
      LevelRef level,
      Counts lessons,
      LessonState state,
      int estimatedMinutes) {}

  public record CourseDetail(
      UUID id,
      String slug,
      String title,
      String description,
      boolean sample,
      List<LevelItem> levels,
      List<ModuleItem> modules,
      Counts lessons,
      UUID nextLessonId) {}

  public record LessonItem(
      UUID id,
      String slug,
      String title,
      String summary,
      int estimatedMinutes,
      int position,
      LessonState state,
      Integer bestScore,
      boolean next,
      boolean sample,
      String kind) {}

  public record ModuleLessons(UUID courseId, ModuleItem module, List<LessonItem> lessons) {}

  public record PrerequisiteRef(UUID id, String title, boolean completed) {}

  public record Neighbor(UUID id, String title, LessonState state) {}

  /** Content fields are null while the lesson is locked. */
  public record LessonDetail(
      UUID id,
      String slug,
      String title,
      String summary,
      int estimatedMinutes,
      LessonState state,
      boolean locked,
      boolean sample,
      CompletionRule completionRule,
      UUID courseId,
      String courseTitle,
      ModuleItem module,
      List<PrerequisiteRef> prerequisites,
      String explanation,
      List<ObjectiveView> objectives,
      List<ExampleView> examples,
      List<ResourceView> resources,
      ActivitySummary activities,
      Neighbor previous,
      Neighbor next,
      /* True when the trial is over and no payment covers today: content is withheld. */
      boolean subscriptionRequired,
      String kind) {}
}

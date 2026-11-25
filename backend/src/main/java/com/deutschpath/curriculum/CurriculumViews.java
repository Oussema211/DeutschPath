package com.deutschpath.curriculum;

import com.deutschpath.common.domain.Skill;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Immutable read models of published curriculum, shared with other modules. */
public final class CurriculumViews {
  private CurriculumViews() {}

  public record LevelNode(UUID id, String cefr, String title, String description, int position) {}

  public record ModuleNode(
      UUID id, String slug, String title, String description, int position, LevelNode level) {}

  public record LessonNode(
      UUID id,
      String slug,
      String title,
      String summary,
      int estimatedMinutes,
      int position,
      ModuleNode module,
      Set<UUID> prerequisiteIds,
      CompletionRule completionRule,
      boolean sample,
      /* LESSON or EXAM (level exam that issues a certificate). */
      String kind) {

    public LessonNode(
        UUID id, String slug, String title, String summary, int estimatedMinutes, int position,
        ModuleNode module, Set<UUID> prerequisiteIds, CompletionRule completionRule, boolean sample) {
      this(id, slug, title, summary, estimatedMinutes, position, module, prerequisiteIds, completionRule, sample, "LESSON");
    }

    public boolean exam() {
      return "EXAM".equals(kind);
    }
  }

  /** A published course with its published levels/modules/lessons in curriculum order. */
  public record CourseStructure(
      UUID id,
      String slug,
      String title,
      String description,
      boolean sample,
      List<LevelNode> levels,
      List<ModuleNode> modules,
      List<LessonNode> lessons) {

    public LessonNode lesson(UUID lessonId) {
      return lessons.stream().filter(l -> l.id().equals(lessonId)).findFirst().orElse(null);
    }

    public List<LessonNode> lessonsOf(UUID moduleId) {
      return lessons.stream().filter(l -> l.module().id().equals(moduleId)).toList();
    }
  }

  public record ObjectiveView(UUID id, String code, String description, Skill skill) {}

  public record ResourceView(
      UUID id, String type, String title, String url, String provider, Integer durationSeconds, String transcript) {}

  public record ExampleView(
      String german, String translationFr, String translationAr, String translationEn, String note) {}

  public record LessonContent(
      String explanation,
      List<ObjectiveView> objectives,
      List<ResourceView> resources,
      List<ExampleView> examples) {}

  /** Per-student state of a lesson; LOCKED/AVAILABLE are derived, never stored. */
  public enum LessonState {
    LOCKED,
    AVAILABLE,
    IN_PROGRESS,
    COMPLETED
  }

  public record StudentCourseView(
      Map<UUID, LessonState> states, Map<UUID, Integer> bestScores, UUID nextLessonId) {
    public LessonState stateOf(UUID lessonId) {
      return states.getOrDefault(lessonId, LessonState.LOCKED);
    }
  }
}

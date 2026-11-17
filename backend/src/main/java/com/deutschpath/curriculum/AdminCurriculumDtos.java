package com.deutschpath.curriculum;

import com.deutschpath.common.domain.Skill;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Staff-facing curriculum shapes (all statuses visible). */
public final class AdminCurriculumDtos {
  private AdminCurriculumDtos() {}

  static final String SLUG = "^[a-z0-9]+(-[a-z0-9]+)*$";

  public record LessonRef(UUID id, String title, int position, ContentStatus status, boolean sample) {}

  public record ModuleRef(UUID id, String title, int position, ContentStatus status, List<LessonRef> lessons) {}

  public record LevelRef(UUID id, String cefr, String title, int position, ContentStatus status, List<ModuleRef> modules) {}

  public record CourseTree(UUID id, String slug, String title, String description, ContentStatus status, boolean sample, List<LevelRef> levels) {}

  public record CreateCourse(
      @NotBlank @Size(max = 80) @Pattern(regexp = SLUG, message = "Use lowercase letters, digits and dashes.") String slug,
      @NotBlank @Size(max = 160) String title,
      @Size(max = 5000) String description) {}

  public record UpdateNode(
      @NotBlank @Size(max = 160) String title, @Size(max = 5000) String description, @NotNull ContentStatus status) {}

  public record CreateLevel(
      @NotNull @Pattern(regexp = "A0|A1|A2|B1|B2|C1|C2", message = "Unknown CEFR level.") String cefr,
      @NotBlank @Size(max = 160) String title,
      @Size(max = 5000) String description) {}

  public record CreateModule(
      @Size(max = 80) @Pattern(regexp = SLUG, message = "Use lowercase letters, digits and dashes.") String slug,
      @NotBlank @Size(max = 160) String title,
      @Size(max = 5000) String description) {}

  public record CreateLesson(
      @Size(max = 80) @Pattern(regexp = SLUG, message = "Use lowercase letters, digits and dashes.") String slug,
      @NotBlank @Size(max = 160) String title,
      @NotNull @Min(1) @Max(240) Integer estimatedMinutes) {}

  public record UpdateLesson(
      @NotBlank @Size(max = 160) String title,
      @Size(max = 500) String summary,
      @Size(max = 50000) String explanation,
      @NotNull @Min(1) @Max(240) Integer estimatedMinutes,
      @NotNull ContentStatus status,
      @NotNull CompletionRule completionRule,
      @NotNull Set<UUID> prerequisiteIds) {}

  public record ObjectiveInput(@NotBlank @Size(max = 500) String description, @NotNull Skill skill) {}

  public record ExampleInput(
      @NotBlank @Size(max = 500) String german,
      @Size(max = 500) String translationFr,
      @Size(max = 500) String translationAr,
      @Size(max = 500) String note) {}

  public record ResourceInput(
      @NotNull @Pattern(regexp = "VIDEO|AUDIO|IMAGE|DOCUMENT|LINK") String type,
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 1000) @Pattern(regexp = "^https://.+", message = "Resources must use https://") String url,
      @Size(max = 40) String provider,
      @Min(1) Integer durationSeconds,
      @Size(max = 50000) String transcript) {}

  public record ObjectiveItem(UUID id, String code, String description, Skill skill) {}

  public record ExampleItem(String german, String translationFr, String translationAr, String note) {}

  public record ResourceItem(UUID id, String type, String title, String url, String provider, Integer durationSeconds, String transcript) {}

  public record LessonEditor(
      UUID id,
      UUID moduleId,
      String moduleTitle,
      String cefr,
      String slug,
      String title,
      String summary,
      String explanation,
      int estimatedMinutes,
      ContentStatus status,
      CompletionRule completionRule,
      boolean sample,
      Set<UUID> prerequisiteIds,
      List<ObjectiveItem> objectives,
      List<ExampleItem> examples,
      List<ResourceItem> resources) {}

  public record ReplaceObjectives(@NotNull @Size(max = 20) List<@Valid ObjectiveInput> items) {}

  public record ReplaceExamples(@NotNull @Size(max = 50) List<@Valid ExampleInput> items) {}

  public record ReplaceResources(@NotNull @Size(max = 20) List<@Valid ResourceInput> items) {}
}

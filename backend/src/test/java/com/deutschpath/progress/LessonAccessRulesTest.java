package com.deutschpath.progress;

import static org.assertj.core.api.Assertions.assertThat;

import com.deutschpath.curriculum.CompletionRule;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LessonState;
import com.deutschpath.curriculum.CurriculumViews.LevelNode;
import com.deutschpath.curriculum.CurriculumViews.ModuleNode;
import com.deutschpath.curriculum.CurriculumViews.StudentCourseView;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LessonAccessRulesTest {
  final LevelNode a0 = new LevelNode(UUID.randomUUID(), "A0", "A0", null, 1);
  final LevelNode a1 = new LevelNode(UUID.randomUUID(), "A1", "A1", null, 2);
  final ModuleNode m0 = new ModuleNode(UUID.randomUUID(), "m0", "M0", null, 1, a0);
  final ModuleNode m1 = new ModuleNode(UUID.randomUUID(), "m1", "M1", null, 1, a1);
  final UUID id1 = UUID.randomUUID(), id2 = UUID.randomUUID(), id3 = UUID.randomUUID();
  final UUID ghost = UUID.randomUUID(); // unpublished prerequisite

  final CourseStructure course =
      new CourseStructure(
          UUID.randomUUID(), "c", "C", null, true, List.of(a0, a1), List.of(m0, m1),
          List.of(
              lesson(id1, m0, Set.of()),
              lesson(id2, m0, Set.of(id1)),
              lesson(id3, m1, Set.of(id2, ghost))));

  static LessonNode lesson(UUID id, ModuleNode m, Set<UUID> prereqs) {
    return new LessonNode(id, "s", "t", null, 10, 1, m, prereqs, CompletionRule.ASSESSMENT_PASSED, true);
  }

  LessonProgress progress(UUID lesson, boolean completed, Instant activity) {
    LessonProgress p = new LessonProgress(UUID.randomUUID(), lesson, activity);
    if (completed) p.complete(activity);
    return p;
  }

  @Test
  void newStudentHasOnlyFirstLessonAvailable() {
    StudentCourseView v = LessonAccessService.compute(course, Map.of(), 0);
    assertThat(v.stateOf(id1)).isEqualTo(LessonState.AVAILABLE);
    assertThat(v.stateOf(id2)).isEqualTo(LessonState.LOCKED);
    assertThat(v.stateOf(id3)).isEqualTo(LessonState.LOCKED);
    assertThat(v.nextLessonId()).isEqualTo(id1);
  }

  @Test
  void completingAPrerequisiteUnlocksTheNextLessonAndUnpublishedPrereqsAreIgnored() {
    Map<UUID, LessonProgress> p = new HashMap<>();
    p.put(id1, progress(id1, true, Instant.parse("2026-01-01T00:00:00Z")));
    p.put(id2, progress(id2, true, Instant.parse("2026-01-02T00:00:00Z")));
    StudentCourseView v = LessonAccessService.compute(course, p, 0);
    assertThat(v.stateOf(id3)).isEqualTo(LessonState.AVAILABLE);
    assertThat(v.nextLessonId()).isEqualTo(id3);
  }

  @Test
  void inProgressLessonIsRecommendedFirst() {
    Map<UUID, LessonProgress> p = new HashMap<>();
    p.put(id1, progress(id1, false, Instant.parse("2026-01-01T00:00:00Z")));
    StudentCourseView v = LessonAccessService.compute(course, p, 0);
    assertThat(v.stateOf(id1)).isEqualTo(LessonState.IN_PROGRESS);
    assertThat(v.nextLessonId()).isEqualTo(id1);
  }

  @Test
  void placementAboveALevelSatisfiesItsPrerequisitesAndRecommendsThePlacedLevel() {
    StudentCourseView v = LessonAccessService.compute(course, Map.of(), 2);
    assertThat(v.stateOf(id3)).isEqualTo(LessonState.AVAILABLE);
    assertThat(v.stateOf(id2)).isEqualTo(LessonState.AVAILABLE); // review of lower level allowed
    assertThat(v.nextLessonId()).isEqualTo(id3);
  }
}

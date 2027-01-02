package com.deutschpath.progress;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumSpi.LessonStateProvider;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LessonState;
import com.deutschpath.curriculum.CurriculumViews.LevelNode;
import com.deutschpath.curriculum.CurriculumViews.StudentCourseView;
import com.deutschpath.user.ProfileService;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Progression rules. A lesson is unlocked when every PUBLISHED prerequisite is completed, or
 * belongs to a level below the student's placement level (placement skips earlier levels).
 * Unpublished prerequisites are ignored so a draft can never block students.
 */
@Service
public class LessonAccessService implements LessonStateProvider {
  private final LessonProgressRepository progressRepo;
  private final ProfileService profiles;
  private final CurriculumQueryService curriculum;
  private final Clock clock;
  private final com.deutschpath.billing.BillingService billing;

  public LessonAccessService(
      LessonProgressRepository progressRepo,
      ProfileService profiles,
      CurriculumQueryService curriculum,
      Clock clock,
      com.deutschpath.billing.BillingService billing) {
    this.progressRepo = progressRepo;
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.clock = clock;
    this.billing = billing;
  }

  @Override
  @Transactional(readOnly = true)
  public StudentCourseView viewFor(UUID userId, CourseStructure course) {
    Map<UUID, LessonProgress> progress =
        progressRepo
            .findByUserIdAndLessonIdIn(userId, course.lessons().stream().map(LessonNode::id).toList())
            .stream()
            .collect(Collectors.toMap(LessonProgress::getLessonId, Function.identity()));
    return compute(course, progress, placedLevelPosition(userId, course));
  }

  /** Pure function: easy to unit test. */
  static StudentCourseView compute(
      CourseStructure course, Map<UUID, LessonProgress> progress, int placedLevelPosition) {
    Map<UUID, LessonNode> byId = new HashMap<>();
    course.lessons().forEach(l -> byId.put(l.id(), l));

    Map<UUID, LessonState> states = new LinkedHashMap<>();
    Map<UUID, Integer> scores = new HashMap<>();
    for (LessonNode lesson : course.lessons()) {
      LessonProgress p = progress.get(lesson.id());
      if (p != null && p.getBestScore() != null) scores.put(lesson.id(), p.getBestScore().intValue());
      if (p != null && p.isCompleted()) {
        states.put(lesson.id(), LessonState.COMPLETED);
        continue;
      }
      boolean unlocked =
          lesson.prerequisiteIds().stream()
              .map(byId::get)
              .filter(Objects::nonNull) // unpublished prerequisite → ignored
              .allMatch(
                  pre -> {
                    LessonProgress pp = progress.get(pre.id());
                    return (pp != null && pp.isCompleted())
                        || pre.module().level().position() < placedLevelPosition;
                  });
      states.put(
          lesson.id(),
          !unlocked ? LessonState.LOCKED : p != null ? LessonState.IN_PROGRESS : LessonState.AVAILABLE);
    }

    UUID next =
        course.lessons().stream()
            .filter(l -> states.get(l.id()) == LessonState.IN_PROGRESS)
            .max(Comparator.comparing(l -> progress.get(l.id()).getLastActivityAt()))
            .map(LessonNode::id)
            .or(
                () ->
                    course.lessons().stream()
                        .filter(l -> states.get(l.id()) == LessonState.AVAILABLE)
                        .filter(l -> l.module().level().position() >= placedLevelPosition)
                        .findFirst()
                        .map(LessonNode::id))
            .or(
                () ->
                    course.lessons().stream()
                        .filter(l -> states.get(l.id()) == LessonState.AVAILABLE)
                        .findFirst()
                        .map(LessonNode::id))
            .orElse(null);
    return new StudentCourseView(Map.copyOf(states), Map.copyOf(scores), next);
  }

  /** Throws 403 LESSON_LOCKED unless the student may work on this lesson. Returns its course. */
  @Transactional(readOnly = true)
  public CourseStructure requireUnlocked(UUID userId, UUID lessonId) {
    CourseStructure course = curriculum.courseOfLesson(lessonId);
    billing.requireAccess(userId);
    if (viewFor(userId, course).stateOf(lessonId) == LessonState.LOCKED) {
      throw new ApiException(
          HttpStatus.FORBIDDEN, "LESSON_LOCKED", "Complete the previous lessons to unlock this one.");
    }
    return course;
  }

  /** Throws unless the student's trial or subscription is active. */
  public void requireAccess(UUID userId) {
    billing.requireAccess(userId);
  }

  /** Marks a lesson as started (idempotent). */
  @Transactional
  public LessonProgress start(UUID userId, UUID lessonId) {
    requireUnlocked(userId, lessonId);
    Instant now = Instant.now(clock);
    LessonProgress p =
        progressRepo
            .findByUserIdAndLessonId(userId, lessonId)
            .orElseGet(() -> progressRepo.save(new LessonProgress(userId, lessonId, now)));
    p.touch(now);
    return p;
  }

  private int placedLevelPosition(UUID userId, CourseStructure course) {
    ProfileService.Placement placement = profiles.placement(userId);
    if (placement.levelId() == null || !course.id().equals(placement.courseId())) return 0;
    return course.levels().stream()
        .filter(l -> l.id().equals(placement.levelId()))
        .map(LevelNode::position)
        .findFirst()
        .orElse(0);
  }
}

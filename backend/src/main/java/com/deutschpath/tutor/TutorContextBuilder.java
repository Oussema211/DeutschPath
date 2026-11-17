package com.deutschpath.tutor;

import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonContent;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.dashboard.ErrorTagLabels;
import com.deutschpath.exercise.ExerciseQueries;
import com.deutschpath.progress.ProgressQueries;
import com.deutschpath.user.ProfileDtos.ProfileResponse;
import com.deutschpath.user.ProfileService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the tutor's view of ONE student from the database: level, goal, script preference,
 * current lesson (objectives, explanation, examples), mastered objectives, repeated mistakes and
 * recently completed lessons. Nothing from other students is ever read here, and the context is
 * kept compact (bounded lists, truncated explanation) to control cost.
 */
@Component
class TutorContextBuilder {
  static final int MAX_EXPLANATION_CHARS = 1800;

  private final ProfileService profiles;
  private final CurriculumQueryService curriculum;
  private final ProgressQueries progress;
  private final ExerciseQueries exercises;

  TutorContextBuilder(
      ProfileService profiles,
      CurriculumQueryService curriculum,
      ProgressQueries progress,
      ExerciseQueries exercises) {
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.progress = progress;
    this.exercises = exercises;
  }

  @Transactional(readOnly = true)
  String build(UUID userId, UUID lessonId) {
    ProfileResponse p = profiles.get(userId);
    StringBuilder sb = new StringBuilder("STUDENT CONTEXT (from the DeutschPath database)\n");
    sb.append("- First name: ").append(p.displayName()).append('\n');
    sb.append("- Derja script: ")
        .append("LATIN".equals(p.derjaScript()) ? "Arabizi (Latin letters)" : "Arabic letters")
        .append('\n');
    sb.append("- App language: ").append(p.uiLocale()).append('\n');
    if (p.learningGoal() != null) sb.append("- Goal: ").append(p.learningGoal()).append('\n');
    if (p.targetLevel() != null) sb.append("- Target level: ").append(p.targetLevel()).append('\n');

    Optional<CourseStructure> course = curriculum.courseIfPublished(p.currentCourseId());
    String level =
        course
            .flatMap(c -> c.levels().stream().filter(l -> l.id().equals(p.currentLevelId())).findFirst())
            .map(l -> l.cefr())
            .orElse("A0");

    LessonNode lesson = null;
    if (lessonId != null) {
      CourseStructure lessonCourse = curriculum.courseOfLesson(lessonId);
      lesson = lessonCourse.lesson(lessonId);
      level = lesson.module().level().cefr();
    }
    sb.append("- Current level: ").append(level).append('\n');

    if (lesson != null) {
      LessonContent content = curriculum.content(lessonId);
      Set<UUID> mastered = exercises.masteredObjectives(userId, List.of(lessonId));
      sb.append("\nCURRENT LESSON: ").append(lesson.title());
      sb.append(" (").append(lesson.module().title()).append(", ").append(level).append(")\n");
      if (lesson.summary() != null) sb.append("Summary: ").append(lesson.summary()).append('\n');
      sb.append("Objectives:\n");
      content.objectives().forEach(o ->
          sb.append("- ").append(o.description())
              .append(mastered.contains(o.id()) ? " [mastered by the student]" : " [not mastered yet]")
              .append('\n'));
      if (content.explanation() != null) {
        String expl = content.explanation();
        if (expl.length() > MAX_EXPLANATION_CHARS) expl = expl.substring(0, MAX_EXPLANATION_CHARS) + " …";
        sb.append("Lesson explanation shown to the student:\n").append(expl).append('\n');
      }
      if (!content.examples().isEmpty()) {
        sb.append("Lesson examples:\n");
        content.examples().stream().limit(8).forEach(e ->
            sb.append("- ").append(e.german())
                .append(e.translationFr() != null ? " = " + e.translationFr() : "").append('\n'));
      }
    }

    var errors = progress.openErrors(userId, 5);
    if (!errors.isEmpty()) {
      sb.append("\nREPEATED MISTAKES (not yet resolved):\n");
      errors.forEach(e ->
          sb.append("- ").append(ErrorTagLabels.label(e.tag())).append(" (")
              .append(e.occurrences()).append(" times)\n"));
    }

    if (course.isPresent()) {
      CourseStructure c = course.get();
      List<String> done =
          progress.lessonActivity(userId).stream()
              .filter(a -> "COMPLETED".equals(a.status()))
              .map(a -> c.lesson(a.lessonId()))
              .filter(java.util.Objects::nonNull)
              .map(LessonNode::title)
              .limit(8)
              .toList();
      sb.append("\nCOMPLETED LESSONS: ").append(done.isEmpty() ? "none yet" : String.join("; ", done)).append('\n');
      sb.append("COURSE: ").append(c.title());
      if (c.sample()) sb.append(" (sample content, not yet teacher-approved)");
      sb.append('\n');
    } else {
      sb.append("\nCOURSE: none published yet\n");
    }
    return sb.toString();
  }
}

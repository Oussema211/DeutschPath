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
  private final com.deutschpath.vocabulary.VocabularyService vocabulary;
  private final TutorMemoryService memory;

  TutorContextBuilder(
      ProfileService profiles,
      CurriculumQueryService curriculum,
      ProgressQueries progress,
      ExerciseQueries exercises,
      com.deutschpath.vocabulary.VocabularyService vocabulary,
      TutorMemoryService memory) {
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.progress = progress;
    this.exercises = exercises;
    this.vocabulary = vocabulary;
    this.memory = memory;
  }

  /** How much German to use, by CEFR level: the teacher must talk at the student's level. */
  static String levelGuide(String cefr) {
    return switch (cefr) {
      case "A0" -> "Absolute beginner. Almost everything in the explanation language. German only as single words or 2-4 word phrases, always translated right away. One new thing at a time.";
      case "A1" -> "Beginner. Explain in the explanation language. German sentences of at most 6-8 words, present tense, everyday words (family, food, numbers, time, shopping), each translated.";
      case "A2" -> "Elementary. Mix: short simple German sentences (Perfekt allowed, common connectors weil/dann), explanation language for grammar and anything new.";
      case "B1" -> "Intermediate. Mostly simple German; switch to the explanation language only for tricky grammar or when the student is lost.";
      default -> "Upper intermediate or above. Talk in German at a natural but clear pace; the explanation language only on request.";
    };
  }

  @Transactional(readOnly = true)
  String build(UUID userId, UUID lessonId) {
    ProfileResponse p = profiles.get(userId);
    StringBuilder sb = new StringBuilder("STUDENT CONTEXT (from the DeutschPath database)\n");
    // Only the first given name is shared with the model: never the full name, email or phone.
    String firstName = com.deutschpath.common.privacy.PiiRedactor.firstName(p.displayName());
    if (!firstName.isEmpty()) sb.append("- First name: ").append(firstName).append('\n');
    sb.append("- Derja script: ")
        .append("LATIN".equals(p.derjaScript()) ? "Arabizi (Latin letters)" : "Arabic letters")
        .append('\n');
    sb.append("- Explanation language: ")
        .append(switch (p.uiLocale()) {
          case "en" -> "English";
          case "ar" -> "Tunisian Derja";
          default -> "French";
        })
        .append(" (the language the student chose in the app)\n");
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
    sb.append("- How to talk to this student: ").append(levelGuide(level)).append('\n');
    memory.notes(userId).ifPresent(n ->
        sb.append("\nYOUR NOTES ABOUT THIS STUDENT (from earlier conversations; use them, do not read them out):\n")
            .append(n).append('\n'));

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

    var skillScores = progress.skills(userId).stream().filter(s -> s.attempts() >= 3).toList();
    if (!skillScores.isEmpty()) {
      sb.append("\nSKILL SCORES (0-100, from exercises, writing and speaking feedback): ");
      sb.append(String.join(", ", skillScores.stream()
          .map(s -> s.skill().name().toLowerCase(java.util.Locale.ROOT) + " " + Math.round(s.score()))
          .toList()));
      sb.append('\n');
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
      var activity = progress.lessonActivity(userId); // most recent first
      Set<UUID> completed = activity.stream().filter(a -> "COMPLETED".equals(a.status()))
          .map(a -> a.lessonId()).collect(java.util.stream.Collectors.toSet());
      List<String> done =
          activity.stream()
              .filter(a -> "COMPLETED".equals(a.status()))
              .map(a -> c.lesson(a.lessonId()))
              .filter(java.util.Objects::nonNull)
              .map(LessonNode::title)
              .limit(8)
              .toList();
      sb.append("\nPROGRESS: ").append(completed.size()).append(" of ").append(c.lessons().size())
          .append(" lessons completed\n");
      sb.append("RECENTLY COMPLETED (newest first): ").append(done.isEmpty() ? "none yet" : String.join("; ", done)).append('\n');
      activity.stream()
          .filter(a -> !"COMPLETED".equals(a.status()))
          .map(a -> c.lesson(a.lessonId()))
          .filter(java.util.Objects::nonNull)
          .findFirst()
          .ifPresent(l -> sb.append("IN PROGRESS: ").append(l.title()).append('\n'));
      c.lessons().stream().filter(l -> !completed.contains(l.id())).findFirst()
          .ifPresent(l -> sb.append("NEXT LESSON ON THEIR PATH: ").append(l.title())
              .append(" (").append(l.module().level().cefr()).append(")\n"));
      sb.append("COURSE: ").append(c.title());
      if (c.sample()) sb.append(" (sample content, not yet teacher-approved)");
      sb.append('\n');
    } else {
      sb.append("\nCOURSE: none published yet\n");
    }

    var vocab = vocabulary.stats(userId);
    if (vocab.total() > 0) {
      sb.append("VOCABULARY: ").append(vocab.learned()).append(" words learned, ").append(vocab.due())
          .append(" due for review");
      List<String> due = vocabulary.due(userId, 6).stream()
          .map(w -> (w.article() == null || w.article().isBlank() ? "" : w.article() + " ") + w.german())
          .toList();
      if (!due.isEmpty()) sb.append(" (e.g. ").append(String.join(", ", due)).append(": reuse them when it fits)");
      sb.append('\n');
    }
    return sb.toString();
  }
}

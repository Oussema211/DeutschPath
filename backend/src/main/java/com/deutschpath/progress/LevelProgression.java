package com.deutschpath.progress;

import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LevelNode;
import com.deutschpath.notification.NotificationService;
import com.deutschpath.user.ProfileService;
import java.util.Comparator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Real level tracking: passing a level exam (lesson of kind EXAM) moves the student's current level
 * to the next level of the course, so the dashboard, the AI teacher (which talks at the student's
 * level) and the "next lesson" all follow their actual progress. Never moves a student down.
 */
@Component
class LevelProgression {
  private static final Logger log = LoggerFactory.getLogger(LevelProgression.class);

  private final CurriculumQueryService curriculum;
  private final ProfileService profiles;
  private final NotificationService notifications;

  LevelProgression(CurriculumQueryService curriculum, ProfileService profiles, NotificationService notifications) {
    this.curriculum = curriculum;
    this.profiles = profiles;
    this.notifications = notifications;
  }

  @EventListener
  @Transactional
  public void onAssessment(ProgressEvents.AssessmentSubmitted e) {
    if (!e.passed()) return;
    CourseStructure course = curriculum.courseOfLesson(e.lessonId());
    LessonNode lesson = course.lesson(e.lessonId());
    if (lesson == null || !lesson.exam()) return;
    int examPosition = lesson.module().level().position();
    LevelNode next = course.levels().stream()
        .filter(l -> l.position() > examPosition)
        .min(Comparator.comparingInt(LevelNode::position))
        .orElse(null);
    if (next == null) return; // last level of the course: the path is complete

    ProfileService.Placement placement = profiles.placement(e.userId());
    int currentPosition = course.id().equals(placement.courseId())
        ? course.levels().stream().filter(l -> l.id().equals(placement.levelId()))
            .map(LevelNode::position).findFirst().orElse(0)
        : 0;
    if (!profiles.advanceAfterExam(e.userId(), course.id(), next.id(), examPosition, currentPosition)) return;

    String passed = lesson.module().level().cefr();
    String[] t = switch (placement.uiLocale() == null ? "fr" : placement.uiLocale()) {
      case "en" -> new String[] {"Welcome to level " + next.cefr() + "!",
          "You passed the " + passed + " exam. Your new lessons are unlocked."};
      case "ar" -> new String[] {"مرحبا بيك في مستوى " + next.cefr() + "!",
          "نجحت في امتحان " + passed + ". الدروس الجديدة تحلّت."};
      default -> new String[] {"Bienvenue au niveau " + next.cefr() + " !",
          "Tu as réussi l’examen " + passed + ". Tes nouvelles leçons sont débloquées."};
    };
    notifications.create(e.userId(), "LEVEL_UP", t[0], t[1], "/app/path");
    log.info("Student moved up from {} to {}", passed, next.cefr());
  }
}

package com.deutschpath.progress;

import com.deutschpath.notification.NotificationService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Milestones earned from real activity only. Each is unlocked once and announced once. */
@Service
public class AchievementService {

  public enum Achievement {
    FIRST_LESSON("Première leçon terminée", "Tu as terminé ta première leçon. Bravo !"),
    FIVE_LESSONS("5 leçons terminées", "Cinq leçons terminées : tu prends le rythme."),
    PERFECT_CHECK("Sans faute", "100 % à un contrôle de leçon."),
    FIRST_REVISION("Première révision", "Tu as terminé ta première séance de révision.");

    final String title;
    final String body;

    Achievement(String title, String body) {
      this.title = title;
      this.body = body;
    }

    public String title() {
      return title;
    }
  }

  public record AchievementView(String code, String title, Instant unlockedAt) {}

  private final StudentAchievementRepository repo;
  private final NotificationService notifications;
  private final Clock clock;

  public AchievementService(StudentAchievementRepository repo, NotificationService notifications, Clock clock) {
    this.repo = repo;
    this.notifications = notifications;
    this.clock = clock;
  }

  @EventListener
  @Transactional
  public void onLessonCompleted(ProgressEvents.LessonCompleted e) {
    if (e.totalCompleted() >= 1) unlock(e.userId(), Achievement.FIRST_LESSON, "/app/progress");
    if (e.totalCompleted() >= 5) unlock(e.userId(), Achievement.FIVE_LESSONS, "/app/progress");
  }

  @EventListener
  @Transactional
  public void onAssessment(ProgressEvents.AssessmentSubmitted e) {
    if (e.scorePercent() == 100) unlock(e.userId(), Achievement.PERFECT_CHECK, "/app/progress");
  }

  @EventListener
  @Transactional
  public void onRevision(ProgressEvents.RevisionSessionCompleted e) {
    if (e.itemsReviewed() > 0) unlock(e.userId(), Achievement.FIRST_REVISION, "/app/revision");
  }

  @Transactional(readOnly = true)
  public List<AchievementView> list(UUID userId) {
    return repo.findByUserIdOrderByUnlockedAtDesc(userId).stream()
        .map(a -> new AchievementView(a.code, titleOf(a.code), a.unlockedAt))
        .toList();
  }

  private static String titleOf(String code) {
    try {
      return Achievement.valueOf(code).title;
    } catch (IllegalArgumentException e) {
      return code;
    }
  }

  private void unlock(UUID userId, Achievement a, String link) {
    if (repo.existsByUserIdAndCode(userId, a.name())) return;
    repo.save(new StudentAchievement(userId, a.name(), Instant.now(clock)));
    notifications.create(userId, "ACHIEVEMENT", a.title, a.body, link);
  }
}

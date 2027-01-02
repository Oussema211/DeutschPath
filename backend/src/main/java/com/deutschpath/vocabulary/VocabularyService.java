package com.deutschpath.vocabulary;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.progress.LessonAccessService;
import com.deutschpath.progress.ProgressEvents;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A student's vocabulary deck. Words are added when the lesson that introduces them is completed,
 * so the deck only ever contains vocabulary the student has actually studied.
 */
@Service
public class VocabularyService {
  private final VocabularyItemRepository items;
  private final VocabularyReviewRepository reviews;
  private final RevisionSessionRepository sessions;
  private final ApplicationEventPublisher events;
  private final LessonAccessService access;
  private final Clock clock;

  public VocabularyService(
      VocabularyItemRepository items,
      VocabularyReviewRepository reviews,
      RevisionSessionRepository sessions,
      ApplicationEventPublisher events,
      LessonAccessService access,
      Clock clock) {
    this.items = items;
    this.reviews = reviews;
    this.sessions = sessions;
    this.events = events;
    this.access = access;
    this.clock = clock;
  }

  public record Card(
      UUID itemId,
      String german,
      String article,
      String plural,
      String partOfSpeech,
      String translationFr,
      String translationAr,
      String translationEn,
      String exampleDe,
      String exampleTranslation,
      String audioUrl,
      String cefrLevel,
      boolean sample,
      Instant dueAt,
      int intervalDays,
      int reviewCount,
      boolean learned) {}

  public record Word(
      UUID id, String german, String article, String plural, String partOfSpeech, String translationFr,
      String translationAr, String translationEn, String exampleDe, String exampleTranslation) {}

  public record Stats(long total, long due, long learned, Instant nextDueAt) {}

  public record ReviewResult(UUID itemId, Instant nextDueAt, int intervalDays, Stats stats) {}

  public record SessionView(UUID id, String type, Instant startedAt, Instant completedAt, int itemsReviewed, int itemsCorrect) {}

  static final int NEW_WORDS_PER_DAY = 20;

  @EventListener
  @Transactional
  public void onLessonCompleted(ProgressEvents.LessonCompleted e) {
    Instant now = Instant.now(clock);
    int added = 0;
    for (VocabularyItem item : items.findByLessonIdOrderByPositionAsc(e.lessonId())) {
      if (!reviews.existsByUserIdAndItemId(e.userId(), item.id)) {
        // Long lists (theme lessons have about 50 words) arrive over several days.
        Instant due = now.plus(java.time.Duration.ofDays(added++ / NEW_WORDS_PER_DAY));
        reviews.save(new VocabularyReview(e.userId(), item.id, due));
      }
    }
  }

  /** Words of one lesson, shown before the student practises them (403/404 when it is locked). */
  @Transactional(readOnly = true)
  public List<Word> wordsOf(UUID userId, UUID lessonId) {
    access.requireUnlocked(userId, lessonId);
    return items.findByLessonIdOrderByPositionAsc(lessonId).stream()
        .map(i -> new Word(i.id, i.german, i.article, i.plural, i.partOfSpeech, i.translationFr, i.translationAr,
            i.translationEn, i.exampleDe,
            com.deutschpath.common.i18n.ContentLang.pick(i.exampleTranslation, i.translations, "exampleTranslation")))
        .toList();
  }

  @Transactional(readOnly = true)
  public List<Card> deck(UUID userId) {
    return cards(reviews.findByUserIdOrderByDueAtAsc(userId));
  }

  @Transactional(readOnly = true)
  public List<Card> due(UUID userId, int limit) {
    return cards(reviews.findDue(userId, Instant.now(clock), PageRequest.of(0, Math.max(1, Math.min(limit, 50)))));
  }

  @Transactional(readOnly = true)
  public Stats stats(UUID userId) {
    Instant now = Instant.now(clock);
    return new Stats(
        reviews.countByUserId(userId),
        reviews.countDue(userId, now),
        reviews.countLearned(userId, Sm2Scheduler.LEARNED_INTERVAL_DAYS),
        reviews.nextDue(userId, now));
  }

  @Transactional
  public SessionView startSession(UUID userId) {
    return view(sessions.save(new RevisionSession(userId, Instant.now(clock))));
  }

  @Transactional
  public SessionView finishSession(UUID userId, UUID sessionId) {
    RevisionSession s = ownedSession(userId, sessionId);
    if (s.completedAt == null) {
      s.completedAt = Instant.now(clock);
      events.publishEvent(new ProgressEvents.RevisionSessionCompleted(userId, s.itemsReviewed));
    }
    return view(s);
  }

  @Transactional(readOnly = true)
  public List<SessionView> recentSessions(UUID userId, int limit) {
    return sessions.findByUserIdOrderByStartedAtDesc(userId, PageRequest.of(0, limit)).stream().map(VocabularyService::view).toList();
  }

  /** Only items in the student's own deck can be reviewed (404 otherwise). */
  @Transactional
  public ReviewResult review(UUID userId, UUID itemId, Sm2Scheduler.Rating rating, UUID sessionId) {
    VocabularyReview r =
        reviews.findByUserIdAndItemId(userId, itemId).orElseThrow(() -> ApiException.notFound("Vocabulary item"));
    Instant now = Instant.now(clock);
    r.apply(Sm2Scheduler.schedule(r.state(), rating, now), rating, now);
    if (sessionId != null) {
      RevisionSession s = ownedSession(userId, sessionId);
      if (s.completedAt != null) throw ApiException.conflict("SESSION_CLOSED", "This revision session is finished.");
      s.itemsReviewed++;
      if (rating != Sm2Scheduler.Rating.AGAIN) s.itemsCorrect++;
    }
    reviews.flush();
    return new ReviewResult(itemId, r.dueAt, r.intervalDays, stats(userId));
  }

  private RevisionSession ownedSession(UUID userId, UUID sessionId) {
    return sessions.findByIdAndUserId(sessionId, userId).orElseThrow(() -> ApiException.notFound("Revision session"));
  }

  private List<Card> cards(List<VocabularyReview> rs) {
    if (rs.isEmpty()) return List.of();
    Map<UUID, VocabularyItem> byId =
        items.findAllById(rs.stream().map(r -> r.itemId).toList()).stream()
            .collect(Collectors.toMap(i -> i.id, Function.identity()));
    return rs.stream()
        .filter(r -> byId.containsKey(r.itemId))
        .map(r -> {
          VocabularyItem i = byId.get(r.itemId);
          return new Card(i.id, i.german, i.article, i.plural, i.partOfSpeech, i.translationFr, i.translationAr,
              i.translationEn, i.exampleDe,
              com.deutschpath.common.i18n.ContentLang.pick(i.exampleTranslation, i.translations, "exampleTranslation"), i.audioUrl, i.cefrLevel, i.sample, r.dueAt, r.intervalDays,
              r.reviewCount, r.intervalDays >= Sm2Scheduler.LEARNED_INTERVAL_DAYS);
        })
        .toList();
  }

  private static SessionView view(RevisionSession s) {
    return new SessionView(s.id, s.type, s.startedAt, s.completedAt, s.itemsReviewed, s.itemsCorrect);
  }
}

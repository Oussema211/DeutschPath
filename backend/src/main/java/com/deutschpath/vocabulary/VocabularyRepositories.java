package com.deutschpath.vocabulary;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface VocabularyItemRepository extends JpaRepository<VocabularyItem, UUID> {
  List<VocabularyItem> findByLessonId(UUID lessonId);

  List<VocabularyItem> findByLessonIdOrderByPositionAsc(UUID lessonId);
}

interface VocabularyReviewRepository extends JpaRepository<VocabularyReview, UUID> {
  Optional<VocabularyReview> findByUserIdAndItemId(UUID userId, UUID itemId);

  boolean existsByUserIdAndItemId(UUID userId, UUID itemId);

  List<VocabularyReview> findByUserIdOrderByDueAtAsc(UUID userId);

  @Query("select r from VocabularyReview r where r.userId = :userId and r.dueAt <= :now order by r.dueAt asc")
  List<VocabularyReview> findDue(UUID userId, Instant now, Pageable page);

  @Query("select count(r) from VocabularyReview r where r.userId = :userId and r.dueAt <= :now")
  long countDue(UUID userId, Instant now);

  @Query("select count(r) from VocabularyReview r where r.userId = :userId and r.intervalDays >= :days")
  long countLearned(UUID userId, int days);

  long countByUserId(UUID userId);

  @Query("select min(r.dueAt) from VocabularyReview r where r.userId = :userId and r.dueAt > :now")
  Instant nextDue(UUID userId, Instant now);
}

interface RevisionSessionRepository extends JpaRepository<RevisionSession, UUID> {
  Optional<RevisionSession> findByIdAndUserId(UUID id, UUID userId);

  List<RevisionSession> findByUserIdOrderByStartedAtDesc(UUID userId, Pageable page);
}

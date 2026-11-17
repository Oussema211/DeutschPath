package com.deutschpath.tutor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

final class TutorEntities {
  private TutorEntities() {}
}

@Entity
@Table(name = "tutor_conversations")
class TutorConversation {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(name = "lesson_id")
  UUID lessonId;

  @Column(nullable = false, length = 160)
  String title;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  Instant updatedAt;

  protected TutorConversation() {}

  TutorConversation(UUID userId, UUID lessonId, String title, Instant now) {
    this.userId = userId;
    this.lessonId = lessonId;
    this.title = title;
    this.createdAt = now;
    this.updatedAt = now;
  }
}

@Entity
@Table(name = "tutor_messages")
class TutorMessage {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "conversation_id", nullable = false)
  UUID conversationId;

  /** STUDENT or TUTOR. */
  @Column(nullable = false, length = 16)
  String role;

  @Column(nullable = false, columnDefinition = "text")
  String content;

  @Column(nullable = false, length = 16)
  String status = "OK";

  @Column(length = 32)
  String provider;

  @Column(length = 64)
  String model;

  @Column(name = "input_tokens")
  Integer inputTokens;

  @Column(name = "output_tokens")
  Integer outputTokens;

  @Column(name = "latency_ms")
  Integer latencyMs;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  protected TutorMessage() {}

  TutorMessage(UUID conversationId, String role, String content, Instant createdAt) {
    this.conversationId = conversationId;
    this.role = role;
    this.content = content;
    this.createdAt = createdAt;
  }
}

interface TutorConversationRepository extends JpaRepository<TutorConversation, UUID> {
  Optional<TutorConversation> findByIdAndUserId(UUID id, UUID userId);

  List<TutorConversation> findByUserIdOrderByUpdatedAtDesc(UUID userId, Pageable page);
}

interface TutorMessageRepository extends JpaRepository<TutorMessage, UUID> {
  List<TutorMessage> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);

  /** Newest first; callers reverse to chronological order. */
  List<TutorMessage> findByConversationIdOrderByCreatedAtDesc(UUID conversationId, Pageable page);
}

/** Daily usage counters (native upserts keep the quota check atomic under concurrency). */
interface TutorUsageRepository extends JpaRepository<TutorConversation, UUID> {

  /** Upsert + RETURNING runs as a query (not @Modifying) so the new count can be read back. */
  @Query(
      value =
          """
          insert into tutor_usage_daily (user_id, usage_date, messages) values (:userId, :day, 1)
          on conflict (user_id, usage_date) do update set messages = tutor_usage_daily.messages + 1
          returning messages
          """,
      nativeQuery = true)
  int reserveMessage(UUID userId, LocalDate day);

  @Modifying
  @Query(
      value = "update tutor_usage_daily set messages = greatest(messages - 1, 0) where user_id = :userId and usage_date = :day",
      nativeQuery = true)
  int releaseMessage(UUID userId, LocalDate day);

  @Modifying
  @Query(
      value =
          """
          update tutor_usage_daily set input_tokens = input_tokens + :in, output_tokens = output_tokens + :out
          where user_id = :userId and usage_date = :day
          """,
      nativeQuery = true)
  int addTokens(UUID userId, LocalDate day, long in, long out);

  @Query(
      value =
          "select coalesce(max(messages),0) from tutor_usage_daily where user_id = :userId and usage_date = :day",
      nativeQuery = true)
  int messagesOn(UUID userId, LocalDate day);

  @Query(
      value =
          "select coalesce(max(input_tokens + output_tokens),0) from tutor_usage_daily where user_id = :userId and usage_date = :day",
      nativeQuery = true)
  long tokensOn(UUID userId, LocalDate day);

  @Query(
      value =
          "select coalesce(sum(input_tokens + output_tokens),0) from tutor_usage_daily where usage_date >= :from",
      nativeQuery = true)
  long tokensSince(LocalDate from);
}

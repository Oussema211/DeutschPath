package com.deutschpath.notification;

import com.deutschpath.common.error.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** In-app notifications (achievements, reminders). Always scoped to the owning user. */
@Service
public class NotificationService {
  private final NotificationRepository repo;
  private final Clock clock;

  public NotificationService(NotificationRepository repo, Clock clock) {
    this.repo = repo;
    this.clock = clock;
  }

  public record NotificationView(UUID id, String type, String title, String body, String link, Instant createdAt, boolean read) {}

  @Transactional
  public void create(UUID userId, String type, String title, String body, String link) {
    repo.save(new Notification(userId, type, title, body, link, Instant.now(clock)));
  }

  @Transactional(readOnly = true)
  public List<NotificationView> recent(UUID userId, int limit) {
    return repo.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, Math.min(limit, 50))).stream()
        .map(NotificationService::view)
        .toList();
  }

  @Transactional(readOnly = true)
  public long unreadCount(UUID userId) {
    return repo.countByUserIdAndReadAtIsNull(userId);
  }

  /** 404 (not 403) for someone else's notification, so ids cannot be probed. */
  @Transactional
  public void markRead(UUID userId, UUID id) {
    Notification n = repo.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Notification"));
    if (n.readAt == null) n.readAt = Instant.now(clock);
  }

  @Transactional
  public int markAllRead(UUID userId) {
    return repo.markAllRead(userId, Instant.now(clock));
  }

  private static NotificationView view(Notification n) {
    return new NotificationView(n.id, n.type, n.title, n.body, n.link, n.createdAt, n.readAt != null);
  }
}

@Entity
@Table(name = "notifications")
class Notification {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  @Column(name = "user_id", nullable = false)
  UUID userId;

  @Column(nullable = false, length = 32)
  String type;

  @Column(nullable = false, length = 160)
  String title;

  @Column(length = 500)
  String body;

  @Column(length = 255)
  String link;

  @Column(name = "read_at")
  Instant readAt;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  protected Notification() {}

  Notification(UUID userId, String type, String title, String body, String link, Instant createdAt) {
    this.userId = userId;
    this.type = type;
    this.title = title;
    this.body = body;
    this.link = link;
    this.createdAt = createdAt;
  }
}

interface NotificationRepository extends JpaRepository<Notification, UUID> {
  List<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable page);

  Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

  long countByUserIdAndReadAtIsNull(UUID userId);

  @Modifying
  @Query("update Notification n set n.readAt = :at where n.userId = :userId and n.readAt is null")
  int markAllRead(UUID userId, Instant at);
}

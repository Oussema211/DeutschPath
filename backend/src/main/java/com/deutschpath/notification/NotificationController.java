package com.deutschpath.notification;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.notification.NotificationService.NotificationView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications")
@SecurityRequirement(name = "bearer")
public class NotificationController {
  private final NotificationService service;
  private final CurrentUser currentUser;

  public NotificationController(NotificationService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  public record NotificationList(List<NotificationView> items, long unread) {}

  @GetMapping
  @Operation(summary = "My latest notifications")
  public NotificationList list() {
    UUID me = currentUser.id();
    return new NotificationList(service.recent(me, 30), service.unreadCount(me));
  }

  @PostMapping("/{id}/read")
  @Operation(summary = "Mark one of my notifications as read")
  public ResponseEntity<Void> read(@PathVariable UUID id) {
    service.markRead(currentUser.id(), id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/read-all")
  @Operation(summary = "Mark all my notifications as read")
  public ResponseEntity<Void> readAll() {
    service.markAllRead(currentUser.id());
    return ResponseEntity.noContent().build();
  }
}

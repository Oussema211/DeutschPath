package com.deutschpath.tutor;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.tutor.TutorService.ConversationView;
import com.deutschpath.tutor.TutorService.Exchange;
import com.deutschpath.tutor.TutorService.MessageView;
import com.deutschpath.tutor.TutorService.Status;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tutor")
@Tag(name = "AI tutor")
@SecurityRequirement(name = "bearer")
public class TutorController {
  private final TutorService service;
  private final CurrentUser currentUser;

  public TutorController(TutorService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  public record CreateConversationRequest(UUID lessonId, @Size(max = 160) String title) {}

  public record SendMessageRequest(@NotBlank(message = "Write a message first.") @Size(max = 4000) String content) {}

  @GetMapping("/status")
  @Operation(summary = "Whether the AI teacher is available and my remaining messages today")
  public Status status() {
    return service.status(currentUser.id());
  }

  @PostMapping("/conversations")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Start a conversation, optionally about one of my unlocked lessons")
  public ConversationView create(@Valid @RequestBody(required = false) CreateConversationRequest req) {
    return service.create(currentUser.id(), req == null ? null : req.lessonId(), req == null ? null : req.title());
  }

  @GetMapping("/conversations")
  @Operation(summary = "My conversations, most recent first")
  public List<ConversationView> list() {
    return service.list(currentUser.id());
  }

  @GetMapping("/conversations/{id}/messages")
  @Operation(summary = "Messages of one of my conversations")
  public List<MessageView> messages(@PathVariable UUID id) {
    return service.messages(currentUser.id(), id);
  }

  @PostMapping("/conversations/{id}/messages")
  @Operation(summary = "Ask the AI teacher. 503 TUTOR_UNAVAILABLE when no provider is configured; 429 when over quota.")
  public Exchange send(@PathVariable UUID id, @Valid @RequestBody SendMessageRequest req) {
    return service.send(currentUser.id(), id, req.content());
  }

  @DeleteMapping("/conversations/{id}")
  @Operation(summary = "Delete one of my conversations")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(currentUser.id(), id);
    return ResponseEntity.noContent().build();
  }
}

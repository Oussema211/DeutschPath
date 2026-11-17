package com.deutschpath.progress;

import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/lessons")
@Tag(name = "Progress")
@SecurityRequirement(name = "bearer")
public class LessonProgressController {
  private final LessonAccessService access;
  private final LessonCompletionService completion;
  private final CurrentUser currentUser;

  public LessonProgressController(
      LessonAccessService access, LessonCompletionService completion, CurrentUser currentUser) {
    this.access = access;
    this.completion = completion;
    this.currentUser = currentUser;
  }

  public record LessonProgressResponse(UUID lessonId, String status, Integer bestScore, Instant startedAt, Instant completedAt) {
    static LessonProgressResponse of(LessonProgress p) {
      return new LessonProgressResponse(
          p.getLessonId(), p.getStatus().name(),
          p.getBestScore() == null ? null : p.getBestScore().intValue(), p.getStartedAt(), p.getCompletedAt());
    }
  }

  @PostMapping("/{id}/start")
  @Operation(summary = "Mark a lesson as started (idempotent). 403 LESSON_LOCKED if prerequisites are missing.")
  public LessonProgressResponse start(@PathVariable UUID id) {
    return LessonProgressResponse.of(access.start(currentUser.id(), id));
  }

  @PostMapping("/{id}/complete")
  @Operation(
      summary = "Complete a lesson. 409 COMPLETION_REQUIREMENTS_NOT_MET until its rule is satisfied.")
  public LessonProgressResponse complete(@PathVariable UUID id) {
    return LessonProgressResponse.of(completion.complete(currentUser.id(), id));
  }
}

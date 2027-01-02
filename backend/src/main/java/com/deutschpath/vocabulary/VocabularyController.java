package com.deutschpath.vocabulary;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.vocabulary.VocabularyService.Card;
import com.deutschpath.vocabulary.VocabularyService.ReviewResult;
import com.deutschpath.vocabulary.VocabularyService.SessionView;
import com.deutschpath.vocabulary.VocabularyService.Stats;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vocabulary")
@Tag(name = "Vocabulary & revision")
@SecurityRequirement(name = "bearer")
public class VocabularyController {
  private final VocabularyService service;
  private final CurrentUser currentUser;

  public VocabularyController(VocabularyService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  public record Deck(List<Card> items, Stats stats) {}

  public record ReviewRequest(@NotNull UUID itemId, @NotNull Sm2Scheduler.Rating rating, UUID sessionId) {}

  @GetMapping
  @Operation(summary = "My vocabulary deck (words from completed lessons)")
  public Deck deck() {
    UUID me = currentUser.id();
    return new Deck(service.deck(me), service.stats(me));
  }

  @GetMapping("/due")
  @Operation(summary = "Cards due for review now")
  public Deck due(@RequestParam(defaultValue = "20") int limit) {
    UUID me = currentUser.id();
    return new Deck(service.due(me, limit), service.stats(me));
  }

  @GetMapping("/lessons/{lessonId}")
  @Operation(summary = "Words taught by one lesson (must be unlocked)")
  public List<VocabularyService.Word> lessonWords(@PathVariable UUID lessonId) {
    return service.wordsOf(currentUser.id(), lessonId);
  }

  @PostMapping("/review")
  @Operation(summary = "Rate a card (AGAIN, HARD, GOOD, EASY); schedules the next review")
  public ReviewResult review(@Valid @RequestBody ReviewRequest req) {
    return service.review(currentUser.id(), req.itemId(), req.rating(), req.sessionId());
  }

  @PostMapping("/sessions")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Start a revision session")
  public SessionView start() {
    return service.startSession(currentUser.id());
  }

  @PostMapping("/sessions/{id}/finish")
  @Operation(summary = "Finish one of my revision sessions")
  public SessionView finish(@PathVariable UUID id) {
    return service.finishSession(currentUser.id(), id);
  }
}

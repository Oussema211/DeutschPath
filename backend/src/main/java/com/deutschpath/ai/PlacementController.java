package com.deutschpath.ai;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/placement")
@Tag(name = "Placement test")
@SecurityRequirement(name = "bearer")
public class PlacementController {
  private final PlacementService placement;
  private final CurrentUser currentUser;

  public PlacementController(PlacementService placement, CurrentUser currentUser) {
    this.placement = placement;
    this.currentUser = currentUser;
  }

  public record AnswerRequest(@NotBlank @Size(max = 40) String itemId, Integer choice) {}

  public record WritingRequest(@NotBlank @Size(max = 4000) String text, @Pattern(regexp = AiController.LANG) String explainIn) {}

  @GetMapping
  @Operation(summary = "My running placement test (if any) and my latest result")
  public PlacementService.Overview overview() {
    return placement.overview(currentUser.id());
  }

  @PostMapping("/start")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Start a placement test (abandons an unfinished one)")
  public PlacementService.Progress start() {
    return placement.start(currentUser.id());
  }

  @PostMapping("/answer")
  @Operation(summary = "Answer the current question; choice=null means \"I don't know\"")
  public PlacementService.Progress answer(@Valid @RequestBody AnswerRequest req) {
    return placement.answer(currentUser.id(), req.itemId(), req.choice());
  }

  @PostMapping("/writing")
  @Operation(summary = "Optional writing sample (AI-estimated level), then finish")
  public PlacementService.Result writing(@Valid @RequestBody WritingRequest req) {
    return placement.submitWriting(currentUser.id(), req.text(), req.explainIn());
  }

  @PostMapping("/finish")
  @Operation(summary = "Finish without a writing sample")
  public PlacementService.Result finish() {
    return placement.finish(currentUser.id());
  }

  @GetMapping("/result")
  @Operation(summary = "My latest placement result")
  public PlacementService.Result result() {
    return placement.latestResult(currentUser.id()).orElseThrow(() -> ApiException.notFound("Placement result"));
  }
}

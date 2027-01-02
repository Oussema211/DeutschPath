package com.deutschpath.mockexam;

import com.deutschpath.ai.AiController;
import com.deutschpath.ai.SpeakingCoach;
import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.mockexam.MockExamService.Sitting;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Full B1 and B2 mock exams: four timed modules, each passed with 60 %. */
@RestController
@RequestMapping("/api/mock-exams")
@Tag(name = "Mock exams")
@SecurityRequirement(name = "bearer")
public class MockExamController {
  private final MockExamService service;
  private final CurrentUser currentUser;

  public MockExamController(MockExamService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  public record AnswersRequest(@NotNull @Size(max = 80) Map<String, String> answers) {}

  public record SelfRequest(@NotNull @Size(min = 4, max = 4) List<Integer> scores) {}

  @GetMapping
  @Operation(summary = "All mock exams with my best result per module")
  public List<MockExamService.Summary> list() {
    return service.list(currentUser.id());
  }

  @PostMapping("/{slug}/{skill}/start")
  @Operation(summary = "Start a module (the clock starts) or continue the open one")
  public Sitting start(@PathVariable String slug, @PathVariable MockExams.Module skill) {
    return service.start(currentUser.id(), slug, skill);
  }

  @GetMapping("/sittings/{id}")
  public Sitting get(@PathVariable UUID id) {
    return service.get(currentUser.id(), id);
  }

  @PutMapping("/sittings/{id}/answers")
  @Operation(summary = "Save my answers while the clock runs")
  public ResponseEntity<Void> save(@PathVariable UUID id, @Valid @RequestBody AnswersRequest req) {
    service.save(currentUser.id(), id, req.answers());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/sittings/{id}/submit")
  @Operation(summary = "Hand in; reading and listening are graded at once")
  public Sitting submit(@PathVariable UUID id, @Valid @RequestBody AnswersRequest req) {
    return service.submit(currentUser.id(), id, req.answers());
  }

  @PostMapping("/sittings/{id}/parts/{part}/writing")
  @Operation(summary = "AI correction of one written part")
  public Sitting writing(
      @PathVariable UUID id, @PathVariable int part,
      @RequestParam(required = false) @Pattern(regexp = AiController.LANG) String explainIn) {
    return service.gradeWriting(currentUser.id(), id, part, explainIn);
  }

  /** The body is a 16-bit PCM WAV recording; it is analysed and discarded, never stored. */
  @PostMapping(value = "/sittings/{id}/parts/{part}/speaking", consumes = {"audio/wav", "audio/x-wav", "audio/wave"})
  @Operation(summary = "AI feedback on one speaking part")
  public MockExamService.SpeakingResult speaking(
      @PathVariable UUID id, @PathVariable int part,
      @RequestParam(required = false) @Pattern(regexp = AiController.LANG) String explainIn,
      HttpServletRequest request) {
    return service.gradeSpeaking(
        currentUser.id(), id, part, AiController.readBounded(request, SpeakingCoach.MAX_BYTES), explainIn);
  }

  @GetMapping("/sittings/{id}/parts/{part}/model")
  @Operation(summary = "Model answer of a part, to assess myself")
  public List<String> model(@PathVariable UUID id, @PathVariable int part) {
    return service.model(currentUser.id(), id, part);
  }

  @PostMapping("/sittings/{id}/parts/{part}/self")
  @Operation(summary = "Assess a part myself: 0 to 5 for task, structure, vocabulary, grammar")
  public Sitting self(@PathVariable UUID id, @PathVariable int part, @Valid @RequestBody SelfRequest req) {
    return service.gradeMyself(currentUser.id(), id, part, req.scores());
  }
}

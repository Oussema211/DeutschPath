package com.deutschpath.ai;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Student-facing AI learning features. All provider calls happen server-side. */
@RestController
@RequestMapping("/api/ai")
@Tag(name = "AI learning")
@SecurityRequirement(name = "bearer")
public class AiController {
  private final AiGateway gateway;
  private final WritingCoach writing;
  private final SpeakingCoach speaking;
  private final PracticeGenerator practice;
  private final CurrentUser currentUser;
  private final com.deutschpath.common.config.AiProperties props;

  public AiController(
      AiGateway gateway,
      WritingCoach writing,
      SpeakingCoach speaking,
      PracticeGenerator practice,
      CurrentUser currentUser,
      com.deutschpath.common.config.AiProperties props) {
    this.gateway = gateway;
    this.writing = writing;
    this.speaking = speaking;
    this.practice = practice;
    this.currentUser = currentUser;
    this.props = props;
  }

  public static final String LANG = "fr|en|ar|de";

  public record Status(
      boolean available, List<AiGateway.Remaining> remaining, int speakingSecondsLeft, int maxRecordingSeconds, int maxWritingChars) {}

  public record WritingRequest(
      @NotNull(message = "Write your text first.") @Size(max = 10000) String text,
      @Size(max = 600) String task,
      @Pattern(regexp = LANG) String explainIn) {}

  public record PracticeRequest(@NotNull Skill skill, @Size(max = 60) String topic, @Pattern(regexp = LANG) String explainIn) {}

  public record PracticeSubmit(@NotNull @Size(max = 10) List<PracticeGenerator.Answer> answers) {}

  @GetMapping("/status")
  @Operation(summary = "Whether AI features are available and my remaining requests today")
  public Status status() {
    UUID id = currentUser.id();
    return new Status(gateway.available(), gateway.remaining(id), gateway.speakingSecondsLeft(id),
        props.limits().maxRecordingSeconds(), props.limits().maxWritingChars());
  }

  // ------------------------------------------------------------------ writing ----------

  @PostMapping("/writing")
  @Operation(summary = "Correct my German text (grammar, vocabulary, spelling, structure) with explanations")
  public WritingCoach.Submission correct(@Valid @RequestBody WritingRequest req) {
    return writing.correct(currentUser.id(), req.text(), req.task(), req.explainIn());
  }

  @GetMapping("/writing")
  @Operation(summary = "My last 20 corrected texts")
  public List<WritingCoach.SubmissionSummary> writingHistory() {
    return writing.history(currentUser.id());
  }

  @GetMapping("/writing/{id}")
  public WritingCoach.Submission writingSubmission(@PathVariable UUID id) {
    return writing.get(currentUser.id(), id);
  }

  @DeleteMapping("/writing/{id}")
  public ResponseEntity<Void> deleteWriting(@PathVariable UUID id) {
    writing.delete(currentUser.id(), id);
    return ResponseEntity.noContent().build();
  }

  // ------------------------------------------------------------------ speaking ---------

  @GetMapping("/speaking/tasks")
  @Operation(summary = "Speaking tasks (read aloud / free answer) by level")
  public List<SpeakingCoach.Task> speakingTasks() {
    return speaking.tasks();
  }

  /**
   * The body is the raw recording: 16-bit PCM WAV (the web app records 16 kHz mono). It is analysed
   * and discarded, never stored.
   */
  @PostMapping(value = "/speaking/feedback", consumes = {"audio/wav", "audio/x-wav", "audio/wave"})
  @Operation(summary = "Pronunciation, fluency and grammar feedback on my recording (WAV body)")
  public SpeakingCoach.Feedback speakingFeedback(
      @RequestParam String taskId,
      @RequestParam(required = false) @Pattern(regexp = LANG) String explainIn,
      HttpServletRequest request) {
    return speaking.evaluate(currentUser.id(), taskId, readBounded(request, SpeakingCoach.MAX_BYTES), explainIn);
  }

  /** Reads at most {@code max} bytes; larger bodies are rejected without buffering them. */
  public static byte[] readBounded(HttpServletRequest request, int max) {
    long declared = request.getContentLengthLong();
    if (declared > max) throw ApiException.badRequest("AUDIO_TOO_LARGE", "The recording is too large.");
    try (InputStream in = request.getInputStream()) {
      byte[] data = in.readNBytes(max + 1);
      if (data.length > max) throw ApiException.badRequest("AUDIO_TOO_LARGE", "The recording is too large.");
      return data;
    } catch (IOException e) {
      throw ApiException.badRequest("INVALID_AUDIO", "The recording could not be read.");
    }
  }

  // ------------------------------------------------------------------ practice ---------

  @GetMapping("/practice/topics")
  @Operation(summary = "Practice topics for my level, and the grammar point I should practise most")
  public PracticeGenerator.Topics topics() {
    return practice.topics(currentUser.id());
  }

  @PostMapping("/practice/sets")
  @Operation(summary = "Get a practice set for my level (reused if available, generated otherwise)")
  public PracticeGenerator.SetView nextSet(@Valid @RequestBody PracticeRequest req) {
    return practice.next(currentUser.id(), req.skill(), req.topic(), req.explainIn());
  }

  @PostMapping("/practice/sets/{id}/submit")
  @Operation(summary = "Submit my answers; graded against the stored answer key")
  public PracticeGenerator.Result submit(@PathVariable UUID id, @Valid @RequestBody PracticeSubmit req) {
    return practice.submit(currentUser.id(), id, req.answers());
  }

  @PostMapping("/practice/sets/{id}/report")
  @Operation(summary = "Report a wrong or unclear exercise set")
  public ResponseEntity<Void> report(@PathVariable UUID id) {
    practice.report(currentUser.id(), id);
    return ResponseEntity.noContent().build();
  }
}

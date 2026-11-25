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
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.deutschpath.common.error.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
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
  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(TutorController.class);

  private final TutorService service;
  private final SpeechService speech;
  private final CurrentUser currentUser;
  private final ObjectMapper json;
  private final LiveTutorService live;

  public TutorController(
      TutorService service, SpeechService speech, CurrentUser currentUser, ObjectMapper json, LiveTutorService live) {
    this.service = service;
    this.speech = speech;
    this.currentUser = currentUser;
    this.json = json;
    this.live = live;
  }

  /** Status plus how replies can be spoken ("gemini" / "elevenlabs" / "openai" or "browser") and live voice. */
  public record StatusView(boolean available, String model, int dailyMessageLimit, int messagesUsedToday,
      int remainingToday, String voice, LiveTutorService.LiveStatus live) {}

  public record StartLiveRequest(
      UUID conversationId,
      UUID lessonId,
      @Pattern(regexp = "ar-TN|fr-FR|de-DE", message = "Unknown voice language.") String voiceLang) {}

  public record LiveTurn(@Pattern(regexp = "STUDENT|TUTOR") String role, @Size(max = 8000) String text) {}

  public record EndLiveRequest(@jakarta.validation.constraints.Min(0) Integer seconds, @Size(max = 600) List<@Valid LiveTurn> turns) {}

  public record StreamMessageRequest(
      @NotBlank(message = "Write a message first.") @Size(max = 4000) String content,
      boolean voice,
      @Pattern(regexp = "ar-TN|fr-FR|de-DE", message = "Unknown voice language.") String voiceLang) {}

  public record SpeechRequest(@NotBlank @Size(max = 2000) String text) {}

  public record CreateConversationRequest(UUID lessonId, @Size(max = 160) String title) {}

  public record SendMessageRequest(@NotBlank(message = "Write a message first.") @Size(max = 4000) String content) {}

  @GetMapping("/status")
  @Operation(summary = "Whether the AI teacher is available and my remaining messages today")
  public StatusView status() {
    Status s = service.status(currentUser.id());
    return new StatusView(s.available(), s.model(), s.dailyMessageLimit(), s.messagesUsedToday(),
        s.remainingToday(), speech.mode(), live.status(currentUser.id()));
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

  /**
   * Streams the reply as NDJSON: {"type":"delta","text":…}* then {"type":"done","exchange":…} or
   * {"type":"error","code":…}. Validation and quota errors happen before streaming and are ordinary
   * problem responses.
   */
  @PostMapping(value = "/conversations/{id}/messages/stream", produces = "application/x-ndjson")
  @Operation(summary = "Ask the AI teacher and receive the reply token by token (NDJSON). voice=true asks for a short spoken answer.")
  public ResponseEntity<StreamingResponseBody> stream(@PathVariable UUID id, @Valid @RequestBody StreamMessageRequest req) {
    TutorService.Prepared prepared = service.prepare(currentUser.id(), id, req.content(), req.voice(), req.voiceLang());
    StreamingResponseBody body =
        out -> {
          try {
            Exchange ex =
                service.execute(prepared, text -> write(out, Map.of("type", "delta", "text", text)));
            write(out, Map.of("type", "done", "exchange", ex));
          } catch (ApiException e) {
            write(out, Map.of("type", "error", "code", e.code()));
          } catch (UncheckedIOException e) {
            log.debug("Tutor stream closed by client");
          }
        };
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("application/x-ndjson"))
        .header("Cache-Control", "no-cache")
        .header("X-Accel-Buffering", "no")
        .body(body);
  }

  @PostMapping("/live/sessions")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Start a real-time voice call: returns a single-use token for the Gemini Live WebSocket. 429 LIVE_QUOTA_EXCEEDED when today's minutes are used.")
  public LiveTutorService.Session startLive(@Valid @RequestBody(required = false) StartLiveRequest req) {
    return live.start(currentUser.id(), req == null ? null : req.conversationId(),
        req == null ? null : req.lessonId(), req == null ? null : req.voiceLang());
  }

  @PostMapping("/live/sessions/{id}/end")
  @Operation(summary = "End a voice call: settles the time used and saves the transcript into the conversation")
  public LiveTutorService.Ended endLive(@PathVariable UUID id, @Valid @RequestBody EndLiveRequest req) {
    List<LiveTutorService.Turn> turns = req.turns() == null ? List.of()
        : req.turns().stream().map(t -> new LiveTutorService.Turn(t.role(), t.text())).toList();
    return live.end(currentUser.id(), id, req.seconds(), turns);
  }

  @PostMapping("/speech")
  @Operation(summary = "Speak a teacher reply with the server voice (WAV for Gemini, MP3 otherwise). 503 VOICE_UNAVAILABLE when the browser should speak instead.")
  public ResponseEntity<byte[]> speech(@Valid @RequestBody SpeechRequest req) {
    byte[] audio = speech.speak(currentUser.id(), req.text());
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(speech.mimeType()))
        .header("Cache-Control", "private, max-age=3600")
        .body(audio);
  }

  private void write(java.io.OutputStream out, Object event) {
    try {
      out.write(json.writeValueAsBytes(event));
      out.write('\n');
      out.flush();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @DeleteMapping("/conversations/{id}")
  @Operation(summary = "Delete one of my conversations")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(currentUser.id(), id);
    return ResponseEntity.noContent().build();
  }
}

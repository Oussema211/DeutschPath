package com.deutschpath.tutor;

import com.deutschpath.common.privacy.PiiRedactor;
import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.error.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Real-time voice calls with the AI teacher through Gemini Live.
 *
 * <p>The browser talks to Google directly (lowest latency) with a single-use token that this
 * service creates. The token locks the model, voice and the full system instruction (teacher rules +
 * this student's level, progress and notes), so a student cannot repurpose it, and it expires when
 * the session's reserved time runs out. Seconds are reserved up front and settled when the call
 * ends; the transcript is saved into the conversation and feeds the teacher's memory.
 */
@Service
public class LiveTutorService {
  private static final Logger log = LoggerFactory.getLogger(LiveTutorService.class);
  static final int MIN_SECONDS_TO_START = 30;
  static final int MAX_TURNS = 400;
  static final int MAX_TURN_CHARS = 4000;
  private static final int RECENT_MESSAGES = 12;

  private final LiveProperties cfg;
  private final AiProperties ai;
  private final TutorService tutor;
  private final TutorContextBuilder contextBuilder;
  private final TutorConversationRepository conversations;
  private final TutorMessageRepository messages;
  private final TutorMemoryService memory;
  private final com.deutschpath.billing.BillingService billing;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final TransactionTemplate tx;
  private final Clock clock;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  public LiveTutorService(
      LiveProperties cfg,
      AiProperties ai,
      TutorService tutor,
      TutorContextBuilder contextBuilder,
      TutorConversationRepository conversations,
      TutorMessageRepository messages,
      TutorMemoryService memory,
      com.deutschpath.billing.BillingService billing,
      JdbcTemplate jdbc,
      ObjectMapper json,
      PlatformTransactionManager txManager,
      Clock clock) {
    this.cfg = cfg;
    this.ai = ai;
    this.tutor = tutor;
    this.contextBuilder = contextBuilder;
    this.conversations = conversations;
    this.messages = messages;
    this.memory = memory;
    this.billing = billing;
    this.jdbc = jdbc;
    this.json = json;
    this.tx = new TransactionTemplate(txManager);
    this.clock = clock;
  }

  public record LiveStatus(boolean available, String model, int dailySeconds, int secondsLeftToday, int maxSessionSeconds) {}

  public record Session(
      UUID sessionId, UUID conversationId, String token, String websocketUrl, String model,
      int maxSeconds, int secondsLeftToday, Instant expiresAt) {}

  public record Turn(String role, String text) {}

  public record Ended(int usedSeconds, int secondsLeftToday, int savedTurns) {}

  public boolean available() {
    return cfg.enabled() && ai.geminiConfigured();
  }

  public LiveStatus status(UUID userId) {
    return new LiveStatus(available(), cfg.model(), cfg.dailySecondsPerStudent(), secondsLeft(userId),
        cfg.maxSessionSeconds());
  }

  /** Seconds of live voice left today (reserved seconds of unfinished calls count as used). */
  int secondsLeft(UUID userId) {
    Integer used = jdbc.queryForObject(
        "select coalesce(sum(coalesce(used_seconds, reserved_seconds)), 0) from tutor_live_sessions where user_id = ? and usage_date = ?",
        Integer.class, userId, today());
    return Math.max(0, cfg.dailySecondsPerStudent() - (used == null ? 0 : used));
  }

  public Session start(UUID userId, UUID conversationId, UUID lessonId, String voiceLang) {
    billing.requireAccess(userId);
    if (!available()) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LIVE_UNAVAILABLE", "Live voice is not available on this server.");
    }
    int left = secondsLeft(userId);
    if (left < MIN_SECONDS_TO_START) {
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "LIVE_QUOTA_EXCEEDED", "No live voice time left today. Come back tomorrow.");
    }
    int reserve = Math.min(left, cfg.maxSessionSeconds());
    Integer open = jdbc.queryForObject(
        "select count(distinct user_id) from tutor_live_sessions where user_id <> ? and ended_at is null and started_at + reserved_seconds * interval '1 second' > ?",
        Integer.class, userId, Timestamp.from(Instant.now(clock)));
    if (open != null && open >= cfg.maxConcurrent()) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LIVE_BUSY", "All live lines are busy. Try again in a few minutes.");
    }

    TutorConversation conversation = conversationId != null
        ? conversations.findByIdAndUserId(conversationId, userId).orElseThrow(() -> ApiException.notFound("Conversation"))
        : conversations.findById(tutor.create(userId, lessonId, null).id()).orElseThrow();

    String instruction = systemInstruction(userId, conversation, voiceLang);
    Instant now = Instant.now(clock);
    Instant expires = now.plusSeconds(reserve + 30L);
    String token = createToken(instruction, now, expires);

    UUID sessionId = jdbc.queryForObject(
        """
        insert into tutor_live_sessions (user_id, conversation_id, usage_date, reserved_seconds, model, started_at)
        values (?, ?, ?, ?, ?, ?) returning id
        """,
        UUID.class, userId, conversation.id, today(), reserve, cfg.model(), Timestamp.from(now));
    return new Session(sessionId, conversation.id, token, cfg.websocketUrl(), cfg.model(), reserve, left, expires);
  }

  /** Settles the reserved time and saves the call transcript into the conversation. */
  public Ended end(UUID userId, UUID sessionId, Integer reportedSeconds, List<Turn> turns) {
    record Row(UUID conversationId, int reserved, Instant startedAt, boolean ended) {}
    Row row = jdbc.query(
            "select conversation_id, reserved_seconds, started_at, ended_at is not null from tutor_live_sessions where id = ? and user_id = ?",
            (rs, i) -> new Row(rs.getObject(1, UUID.class), rs.getInt(2), rs.getTimestamp(3).toInstant(), rs.getBoolean(4)),
            sessionId, userId)
        .stream().findFirst().orElseThrow(() -> ApiException.notFound("Session"));
    if (row.ended()) throw ApiException.conflict("SESSION_ENDED", "This call was already ended.");

    Instant now = Instant.now(clock);
    long elapsed = Math.max(0, ChronoUnit.SECONDS.between(row.startedAt(), now));
    int reported = reportedSeconds == null ? (int) elapsed : Math.max(0, reportedSeconds);
    // Never more than what really elapsed (+ small clock slack), never more than reserved.
    int used = (int) Math.min(row.reserved(), Math.min(reported, elapsed + 5));

    List<Turn> clean = new ArrayList<>();
    if (turns != null) {
      for (Turn t : turns) {
        if (t == null || t.text() == null || t.text().isBlank()) continue;
        String role = "STUDENT".equalsIgnoreCase(t.role()) ? "STUDENT" : "TUTOR";
        String text = t.text().strip();
        clean.add(new Turn(role, text.length() > MAX_TURN_CHARS ? text.substring(0, MAX_TURN_CHARS) : text));
        if (clean.size() >= MAX_TURNS) break;
      }
    }

    tx.executeWithoutResult(s -> {
      int updated = jdbc.update(
          "update tutor_live_sessions set used_seconds = ?, ended_at = ? where id = ? and ended_at is null",
          used, Timestamp.from(now), sessionId);
      if (updated == 0) throw ApiException.conflict("SESSION_ENDED", "This call was already ended.");
      Instant at = row.startedAt().isAfter(now) ? now : row.startedAt();
      for (Turn t : clean) {
        at = at.plusMillis(1);
        TutorMessage m = new TutorMessage(row.conversationId(), t.role(), t.text(), at);
        if ("TUTOR".equals(t.role())) {
          m.provider = "gemini-live";
          m.model = cfg.model();
        }
        messages.save(m);
      }
      if (!clean.isEmpty()) {
        TutorConversation c = conversations.findById(row.conversationId()).orElseThrow();
        c.updatedAt = now;
        if ("Nouvelle conversation".equals(c.title)) {
          String first = clean.stream().filter(t -> "STUDENT".equals(t.role())).map(Turn::text).findFirst().orElse("Appel vocal");
          c.title = first.length() > 60 ? first.substring(0, 60) : first;
        }
      }
    });
    if (!clean.isEmpty()) memory.refreshSoon(userId, true);
    return new Ended(used, secondsLeft(userId), clean.size());
  }

  // ------------------------------------------------------------------ internals ---------

  String systemInstruction(UUID userId, TutorConversation conversation, String voiceLang) {
    // Context and history are redacted here: the browser opens the Live session itself, so this is
    // the last point where the server controls what the model receives.
    StringBuilder sb = new StringBuilder(TutorPrompt.INSTRUCTIONS).append("\n\n")
        .append(PiiRedactor.redact(contextBuilder.build(userId, conversation.lessonId)));
    List<TutorMessage> recent = new ArrayList<>(
        messages.findByConversationIdOrderByCreatedAtDesc(conversation.id, PageRequest.of(0, RECENT_MESSAGES)));
    Collections.reverse(recent);
    recent.removeIf(m -> !"OK".equals(m.status));
    if (!recent.isEmpty()) {
      sb.append("\nEARLIER IN THIS CONVERSATION (continue from here, do not repeat it):\n");
      for (TutorMessage m : recent) {
        String text = m.content.length() > 500 ? m.content.substring(0, 500) + " …" : m.content;
        sb.append("STUDENT".equals(m.role) ? "Student: " : "Teacher: ").append(PiiRedactor.redact(text)).append('\n');
      }
    }
    sb.append("\n").append(TutorPrompt.LIVE_MODE).append(TutorPrompt.spokenLanguage(voiceLang));
    return sb.toString();
  }

  /** Locked, single-use Live token (POST {base}/auth_tokens). The API key never leaves the server. */
  String createToken(String instruction, Instant now, Instant expires) {
    Map<String, Object> setup = new LinkedHashMap<>();
    setup.put("model", "models/" + cfg.model());
    setup.put("generationConfig", Map.of(
        "responseModalities", List.of("AUDIO"),
        "speechConfig", Map.of("voiceConfig", Map.of("prebuiltVoiceConfig", Map.of("voiceName", cfg.voice())))));
    setup.put("systemInstruction", Map.of("parts", List.of(Map.of("text", instruction))));
    setup.put("inputAudioTranscription", Map.of());
    setup.put("outputAudioTranscription", Map.of());
    setup.put("contextWindowCompression", Map.of("slidingWindow", Map.of()));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("uses", 1);
    body.put("expireTime", expires.truncatedTo(ChronoUnit.SECONDS).toString());
    body.put("newSessionExpireTime", now.plusSeconds(60).truncatedTo(ChronoUnit.SECONDS).toString());
    body.put("bidiGenerateContentSetup", setup);
    body.put("fieldMask", String.join(",", setup.keySet()));

    String base = ai.gemini().baseUrl().endsWith("/")
        ? ai.gemini().baseUrl().substring(0, ai.gemini().baseUrl().length() - 1) : ai.gemini().baseUrl();
    try {
      HttpResponse<String> res = http.send(
          HttpRequest.newBuilder(URI.create(base + "/auth_tokens"))
              .timeout(Duration.ofSeconds(15))
              .header("Content-Type", "application/json")
              .header("x-goog-api-key", ai.gemini().apiKey())
              .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)))
              .build(),
          HttpResponse.BodyHandlers.ofString());
      if (res.statusCode() / 100 != 2) {
        log.warn("Live token request answered HTTP {}", res.statusCode());
        throw new ApiException(HttpStatus.BAD_GATEWAY, "LIVE_FAILED", "The live call could not be started. Try again.");
      }
      JsonNode node = json.readTree(res.body());
      String name = node.path("name").asText("");
      if (name.isBlank()) throw new ApiException(HttpStatus.BAD_GATEWAY, "LIVE_FAILED", "The live call could not be started. Try again.");
      return name;
    } catch (IOException e) {
      log.warn("Live token request failed: {}", e.getMessage());
      throw new ApiException(HttpStatus.BAD_GATEWAY, "LIVE_FAILED", "The live call could not be started. Try again.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ApiException(HttpStatus.BAD_GATEWAY, "LIVE_FAILED", "The live call could not be started. Try again.");
    }
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(TutorService.ZONE));
  }
}

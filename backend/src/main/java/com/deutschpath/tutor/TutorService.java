package com.deutschpath.tutor;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.progress.LessonAccessService;
import com.deutschpath.tutor.LlmClient.Finish;
import com.deutschpath.tutor.LlmClient.Turn;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI tutor orchestration: ownership checks, quotas, context retrieval, the provider call (outside
 * any DB transaction) and persistence of both turns with token usage.
 */
@Service
public class TutorService {
  private static final Logger log = LoggerFactory.getLogger(TutorService.class);
  static final ZoneId ZONE = ZoneId.of("Africa/Tunis");

  private final TutorConversationRepository conversations;
  private final TutorMessageRepository messages;
  private final TutorUsageRepository usage;
  private final TutorContextBuilder contextBuilder;
  private final LessonAccessService lessonAccess;
  private final LlmClient llm;
  private final AppProperties.Tutor cfg;
  private final TransactionTemplate tx;
  private final Clock clock;
  private final com.deutschpath.billing.BillingService billing;
  private final TutorMemoryService memory;
  private final com.deutschpath.ai.GeminiQuota quota;

  public TutorService(
      TutorConversationRepository conversations,
      TutorMessageRepository messages,
      TutorUsageRepository usage,
      TutorContextBuilder contextBuilder,
      LessonAccessService lessonAccess,
      LlmClient llm,
      AppProperties props,
      PlatformTransactionManager txManager,
      Clock clock,
      com.deutschpath.billing.BillingService billing,
      TutorMemoryService memory,
      com.deutschpath.ai.GeminiQuota quota) {
    this.quota = quota;
    this.billing = billing;
    this.memory = memory;
    this.conversations = conversations;
    this.messages = messages;
    this.usage = usage;
    this.contextBuilder = contextBuilder;
    this.lessonAccess = lessonAccess;
    this.llm = llm;
    this.cfg = props.tutor();
    this.tx = new TransactionTemplate(txManager);
    this.clock = clock;
  }

  public record Status(boolean available, String model, int dailyMessageLimit, int messagesUsedToday, int remainingToday) {}

  public record ConversationView(UUID id, String title, UUID lessonId, Instant createdAt, Instant updatedAt) {}

  public record MessageView(UUID id, String role, String content, Instant createdAt) {}

  public record Exchange(MessageView student, MessageView tutor, boolean truncated, int remainingToday) {}

  // ------------------------------------------------------------------ queries ----------

  public Status status(UUID userId) {
    int used = usage.messagesOn(userId, today());
    return new Status(llm.available(), llm.available() ? llm.model() : null,
        cfg.dailyMessageLimit(), used, Math.max(0, Math.min(cfg.dailyMessageLimit() - used, share(userId, today()).left())));
  }

  public List<ConversationView> list(UUID userId) {
    return conversations.findByUserIdOrderByUpdatedAtDesc(userId, PageRequest.of(0, 50)).stream()
        .map(TutorService::view).toList();
  }

  public List<MessageView> messages(UUID userId, UUID conversationId) {
    owned(userId, conversationId);
    return messages.findByConversationIdOrderByCreatedAtAsc(conversationId).stream().map(TutorService::view).toList();
  }

  // ------------------------------------------------------------------ commands ---------

  public ConversationView create(UUID userId, UUID lessonId, String title) {
    String finalTitle = title == null || title.isBlank() ? null : title.trim();
    if (lessonId != null) {
      // Only lessons the student may open can be discussed (also hides drafts: 404).
      var course = lessonAccess.requireUnlocked(userId, lessonId);
      if (finalTitle == null) finalTitle = course.lesson(lessonId).title();
    }
    String t = finalTitle == null ? "Nouvelle conversation" : finalTitle;
    return tx.execute(s -> view(conversations.save(new TutorConversation(userId, lessonId, truncate(t, 160), Instant.now(clock)))));
  }

  public void delete(UUID userId, UUID conversationId) {
    tx.executeWithoutResult(s -> conversations.delete(owned(userId, conversationId)));
  }

  /** A validated, quota-reserved request, ready to be sent to the provider. */
  public record Prepared(UUID userId, UUID conversationId, String content, LocalDate day, int used, LlmClient.Request request) {}

  /** Blocking variant: prepare + execute without streaming. */
  public Exchange send(UUID userId, UUID conversationId, String rawContent) {
    return execute(prepare(userId, conversationId, rawContent, false, null), null);
  }

  /**
   * Validates the message, checks ownership and budgets and reserves one message of today's quota.
   * Runs before any streaming starts, so every rejection is still a normal HTTP error response.
   *
   * @param voice the reply will be read aloud: ask for a short, speakable answer
   * @param voiceLang language the student speaks in voice mode (ar-TN, fr-FR, de-DE), or null
   */
  public Prepared prepare(UUID userId, UUID conversationId, String rawContent, boolean voice, String voiceLang) {
    billing.requireAccess(userId);
    String content = rawContent == null ? "" : rawContent.strip();
    if (content.isEmpty()) throw ApiException.badRequest("EMPTY_MESSAGE", "Write a message first.");
    if (content.length() > cfg.maxMessageChars()) {
      throw ApiException.badRequest("MESSAGE_TOO_LONG", "Your message is too long.");
    }
    TutorConversation conversation = owned(userId, conversationId);
    if (!llm.available()) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "TUTOR_UNAVAILABLE", "The AI teacher is not available on this server.");
    }

    // 1. Budget checks, then reserve one message atomically (released again if the call fails).
    LocalDate day = today();
    LocalDate monthStart = day.withDayOfMonth(1);
    if (usage.tokensSince(monthStart) >= cfg.monthlyTokenBudget()) {
      log.warn("Monthly tutor token budget reached");
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TUTOR_BUDGET_EXHAUSTED", "The AI teacher has reached its monthly limit.");
    }
    if (usage.tokensOn(userId, day) >= cfg.dailyTokenLimitPerStudent()) {
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TUTOR_QUOTA_EXCEEDED", "Daily limit reached. Come back tomorrow.");
    }
    var share = share(userId, day);
    if (share.dayFull()) throw dayFull();
    if (share.left() <= 0) {
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TUTOR_QUOTA_EXCEEDED", "Daily limit reached. Come back tomorrow.");
    }
    int used = tx.execute(s -> usage.reserveMessage(userId, day));
    if (used > cfg.dailyMessageLimit()) {
      tx.executeWithoutResult(s -> usage.releaseMessage(userId, day));
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TUTOR_QUOTA_EXCEEDED", "Daily limit reached. Come back tomorrow.");
    }

    // 2. Context from the database + bounded history (no DB transaction held during the call).
    String context = contextBuilder.build(userId, conversation.lessonId);
    if (voice) context = context + "\n\n" + TutorPrompt.VOICE_MODE + TutorPrompt.spokenLanguage(voiceLang);
    List<TutorMessage> recent =
        new ArrayList<>(messages.findByConversationIdOrderByCreatedAtDesc(conversationId, PageRequest.of(0, cfg.historyMessages())));
    Collections.reverse(recent);
    List<Turn> turns = new ArrayList<>();
    for (TutorMessage m : recent) {
      if (!"OK".equals(m.status)) continue;
      turns.add(new Turn("STUDENT".equals(m.role) ? LlmClient.Role.USER : LlmClient.Role.ASSISTANT, m.content));
    }
    // The API expects alternating turns starting with the user: drop a leading assistant turn.
    while (!turns.isEmpty() && turns.get(0).role() == LlmClient.Role.ASSISTANT) turns.remove(0);
    turns.add(new Turn(LlmClient.Role.USER, content));
    int maxTokens = voice ? Math.min(cfg.maxOutputTokens(), 600) : cfg.maxOutputTokens();
    return new Prepared(userId, conversationId, content, day, used,
        new LlmClient.Request(TutorPrompt.INSTRUCTIONS, context, turns, maxTokens));
  }

  /**
   * Calls the provider (streaming text to {@code onText} when given) and persists both turns with
   * token usage. On provider failure the reserved message is released.
   */
  public Exchange execute(Prepared p, java.util.function.Consumer<String> onText) {
    UUID userId = p.userId();
    UUID conversationId = p.conversationId();
    String content = p.content();
    LocalDate day = p.day();
    long started = System.nanoTime();
    LlmClient.Result result;
    try {
      result = onText == null ? llm.complete(p.request()) : llm.stream(p.request(), onText);
    } catch (LlmClient.LlmException e) {
      tx.executeWithoutResult(s -> usage.releaseMessage(userId, day));
      log.warn("Tutor call failed: {}", e.getMessage());
      if (e instanceof com.deutschpath.ai.GeminiQuota.QuotaExhausted q && q.dayFull()) throw dayFull();
      throw new ApiException(
          e.retryable() ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY,
          "TUTOR_FAILED",
          "The AI teacher could not answer. Please try again.");
    } catch (RuntimeException e) {
      // e.g. the client disconnected mid-stream: give the reserved message back.
      tx.executeWithoutResult(s -> usage.releaseMessage(userId, day));
      throw e;
    }
    int latency = (int) ((System.nanoTime() - started) / 1_000_000);

    String reply = result.text();
    if (result.finish() == Finish.REFUSED || reply.isBlank()) {
      reply = REFUSAL_REPLY;
    }
    String finalReply = reply;

    // 3. Persist both turns and the usage in one transaction, then let the teacher update its notes.
    Exchange saved = tx.execute(s -> {
      Instant now = Instant.now(clock);
      TutorMessage student = messages.save(new TutorMessage(conversationId, "STUDENT", content, now));
      TutorMessage tutor = new TutorMessage(conversationId, "TUTOR", truncate(finalReply, 20000), now.plusMillis(1));
      tutor.provider = result.provider();
      tutor.model = truncate(result.model(), 64);
      tutor.inputTokens = (int) Math.min(Integer.MAX_VALUE, result.inputTokens() + result.cacheReadTokens() + result.cacheWriteTokens());
      tutor.outputTokens = (int) Math.min(Integer.MAX_VALUE, result.outputTokens());
      tutor.latencyMs = latency;
      messages.save(tutor);
      usage.addTokens(userId, day, result.inputTokens() + result.cacheReadTokens() + result.cacheWriteTokens(), result.outputTokens());
      TutorConversation c = conversations.findById(conversationId).orElseThrow();
      c.updatedAt = now;
      if ("Nouvelle conversation".equals(c.title)) c.title = truncate(content, 60);
      return new Exchange(view(student), view(tutor), result.finish() == Finish.TRUNCATED,
          Math.max(0, Math.min(cfg.dailyMessageLimit() - p.used(), share(userId, day).left())));
    });
    memory.refreshSoon(userId, false);
    return saved;
  }

  static final String REFUSAL_REPLY =
      "سامحني، ما نجمش نجاوب على السؤال هذا. خلّينا نرجعو للألماني: شنوّة تحب تفهم في الدرس؟";

  // ------------------------------------------------------------------ helpers ----------

  private TutorConversation owned(UUID userId, UUID conversationId) {
    return conversations.findByIdAndUserId(conversationId, userId).orElseThrow(() -> ApiException.notFound("Conversation"));
  }

  /** The student's part of the shared free allowance (unlimited with a paid key or another provider). */
  private com.deutschpath.ai.GeminiQuota.Share share(UUID userId, LocalDate day) {
    if (!"gemini".equals(llm.provider())) return new com.deutschpath.ai.GeminiQuota.Share(Integer.MAX_VALUE, false);
    return quota.share(userId, day, false);
  }

  private static ApiException dayFull() {
    return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TUTOR_DAY_FULL", "The AI teacher has reached today's limit for everyone. Come back tomorrow.");
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(ZONE));
  }

  private static String truncate(String s, int max) {
    if (s == null) return null;
    return s.length() <= max ? s : s.substring(0, max);
  }

  private static ConversationView view(TutorConversation c) {
    return new ConversationView(c.id, c.title, c.lessonId, c.createdAt, c.updatedAt);
  }

  private static MessageView view(TutorMessage m) {
    return new MessageView(m.id, m.role, m.content, m.createdAt);
  }
}

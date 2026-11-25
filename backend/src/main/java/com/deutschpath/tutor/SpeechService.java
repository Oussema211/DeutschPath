package com.deutschpath.tutor;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.error.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Speaks the teacher's replies with the configured provider, enforcing a per-student daily character
 * budget. The budget is kept in memory (resets on restart; one counter per instance) — enough to stop
 * runaway cost from a single account without another table.
 */
@Service
public class SpeechService {
  private static final Logger log = LoggerFactory.getLogger(SpeechService.class);

  private final SpeechClient speech;
  private final int dailyCharLimit;
  private final int maxCharsPerRequest;
  private final Clock clock;
  private final Map<UUID, Usage> usage = new ConcurrentHashMap<>();

  private record Usage(LocalDate day, int chars) {}

  public SpeechService(SpeechClient speech, AppProperties props, Clock clock) {
    this.speech = speech;
    AppProperties.Voice v = props.voice();
    this.dailyCharLimit = v == null ? 20000 : v.dailyCharLimit();
    this.maxCharsPerRequest = v == null ? 600 : v.maxCharsPerRequest();
    this.clock = clock;
  }

  /** "gemini" / "elevenlabs" / "openai" when server voices are available, otherwise "browser". */
  public String mode() {
    return speech.available() ? speech.provider() : "browser";
  }

  /** Media type of the audio returned by {@link #speak}. */
  public String mimeType() {
    return speech.mimeType();
  }

  public byte[] speak(UUID userId, String rawText) {
    if (!speech.available()) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "VOICE_UNAVAILABLE", "Server voice is not configured.");
    }
    String text = SpeechClient.speakable(rawText == null ? "" : rawText);
    if (text.isEmpty()) throw ApiException.badRequest("EMPTY_TEXT", "Nothing to say.");
    if (text.length() > maxCharsPerRequest) {
      throw ApiException.badRequest("TEXT_TOO_LONG", "Text too long for one utterance.");
    }
    LocalDate today = LocalDate.now(clock.withZone(TutorService.ZONE));
    Usage after =
        usage.compute(userId, (id, u) -> {
          int used = u == null || !u.day().equals(today) ? 0 : u.chars();
          return new Usage(today, used + text.length());
        });
    if (after.chars() > dailyCharLimit) {
      usage.computeIfPresent(userId, (id, u) -> new Usage(u.day(), u.chars() - text.length()));
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "VOICE_QUOTA_EXCEEDED", "Daily voice limit reached.");
    }
    try {
      return speech.synthesize(text);
    } catch (SpeechClient.SpeechException e) {
      usage.computeIfPresent(userId, (id, u) -> new Usage(u.day(), Math.max(0, u.chars() - text.length())));
      log.warn("Speech synthesis failed: {}", e.getMessage());
      throw new ApiException(HttpStatus.BAD_GATEWAY, "VOICE_FAILED", "The voice could not be generated.");
    }
  }
}

package com.deutschpath.tutor;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.error.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Speaks the teacher's replies with the configured provider, enforcing a per-student daily character
 * budget. Usage is stored per day in the database ({@link VoiceUsage}), so the limit survives restarts
 * and holds across instances, and the admin AI dashboard can report it.
 */
@Service
public class SpeechService {
  private static final Logger log = LoggerFactory.getLogger(SpeechService.class);

  private final SpeechClient speech;
  private final int dailyCharLimit;
  private final int maxCharsPerRequest;
  private final Clock clock;
  private final VoiceUsage usage;

  public SpeechService(SpeechClient speech, AppProperties props, Clock clock, VoiceUsage usage) {
    this.speech = speech;
    this.usage = usage;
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
    if (usage.reserve(userId, today, text.length()) > dailyCharLimit) {
      usage.release(userId, today, text.length());
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "VOICE_QUOTA_EXCEEDED", "Daily voice limit reached.");
    }
    try {
      return speech.synthesize(text);
    } catch (SpeechClient.SpeechException e) {
      usage.release(userId, today, text.length());
      log.warn("Speech synthesis failed: {}", e.getMessage());
      throw new ApiException(HttpStatus.BAD_GATEWAY, "VOICE_FAILED", "The voice could not be generated.");
    }
  }
}

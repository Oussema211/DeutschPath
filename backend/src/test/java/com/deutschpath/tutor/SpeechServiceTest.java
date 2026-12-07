package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SpeechServiceTest {

  static class FakeSpeech implements SpeechClient {
    final List<String> spoken = new ArrayList<>();
    boolean fail;

    public boolean available() { return true; }
    public String provider() { return "fake"; }

    public byte[] synthesize(String text) {
      if (fail) throw new SpeechException("down", null);
      spoken.add(text);
      return new byte[] {1, 2, 3};
    }
  }

  /** Same contract as the JDBC store (VoiceUsageIT checks that one against PostgreSQL). */
  static class MemoryUsage implements VoiceUsage {
    final java.util.Map<String, Integer> chars = new java.util.HashMap<>();

    public int reserve(UUID userId, java.time.LocalDate day, int n) {
      return chars.merge(userId + "|" + day, n, Integer::sum);
    }

    public void release(UUID userId, java.time.LocalDate day, int n) {
      chars.computeIfPresent(userId + "|" + day, (k, v) -> Math.max(0, v - n));
    }
  }

  static SpeechService service(FakeSpeech fake, int dailyLimit) {
    AppProperties props = new AppProperties(null, null, null, null, null,
        new AppProperties.Voice("fake", "k", null, null, dailyLimit, 50));
    return new SpeechService(fake, props, Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC),
        new MemoryUsage());
  }

  @Test
  void stripsGermanMarkersBeforeSpeaking() {
    assertThat(SpeechClient.speakable("قول ⟦Guten   Morgen⟧ الصباح")).isEqualTo("قول Guten Morgen الصباح");
  }

  @Test
  void enforcesTheDailyCharacterBudgetPerStudent() {
    FakeSpeech fake = new FakeSpeech();
    SpeechService svc = service(fake, 20);
    UUID a = UUID.randomUUID();
    svc.speak(a, "0123456789");
    svc.speak(a, "0123456789");
    assertThatThrownBy(() -> svc.speak(a, "x"))
        .isInstanceOf(ApiException.class)
        .extracting(e -> ((ApiException) e).code()).isEqualTo("VOICE_QUOTA_EXCEEDED");
    svc.speak(UUID.randomUUID(), "not shared");
    assertThat(fake.spoken).hasSize(3);
  }

  @Test
  void failedSynthesisDoesNotConsumeBudgetAndTooLongIsRejected() {
    FakeSpeech fake = new FakeSpeech();
    SpeechService svc = service(fake, 10);
    UUID a = UUID.randomUUID();
    fake.fail = true;
    assertThatThrownBy(() -> svc.speak(a, "0123456789")).extracting(e -> ((ApiException) e).code()).isEqualTo("VOICE_FAILED");
    fake.fail = false;
    svc.speak(a, "0123456789");
    assertThatThrownBy(() -> svc.speak(a, "y".repeat(51))).extracting(e -> ((ApiException) e).code()).isEqualTo("TEXT_TOO_LONG");
  }
}

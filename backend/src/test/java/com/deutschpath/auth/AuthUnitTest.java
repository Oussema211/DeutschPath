package com.deutschpath.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AuthUnitTest {

  static final Instant NOW = Instant.parse("2026-11-17T10:00:00Z");

  /** Mutable clock for time-window tests. */
  static final class TestClock extends Clock {
    Instant now = NOW;

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  @Test
  void rateLimiterBlocksAfterMaxFailuresAndForgetsAfterWindow() {
    TestClock clock = new TestClock();
    LoginRateLimiter limiter = new LoginRateLimiter(clock);
    for (int i = 0; i < LoginRateLimiter.MAX_FAILURES_PER_EMAIL; i++) limiter.recordFailure("a@b.tn", "1.1.1.1");

    assertThatThrownBy(() -> limiter.checkAllowed("a@b.tn", "2.2.2.2"))
        .isInstanceOf(ApiException.class)
        .extracting("code")
        .isEqualTo("TOO_MANY_ATTEMPTS");
    limiter.checkAllowed("other@b.tn", "3.3.3.3"); // other users unaffected

    clock.now = NOW.plus(LoginRateLimiter.WINDOW).plusSeconds(1);
    limiter.checkAllowed("a@b.tn", "2.2.2.2"); // window elapsed
  }

  @Test
  void successfulLoginResetsEmailCounter() {
    LoginRateLimiter limiter = new LoginRateLimiter(new TestClock());
    for (int i = 0; i < LoginRateLimiter.MAX_FAILURES_PER_EMAIL - 1; i++) limiter.recordFailure("a@b.tn", "ip");
    limiter.recordSuccess("a@b.tn");
    limiter.recordFailure("a@b.tn", "ip");
    limiter.checkAllowed("a@b.tn", "ip");
  }

  @Test
  void tokenHashIsStableSha256Hex() {
    assertThat(RefreshTokenService.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }

  @Test
  void expiredRefreshTokenIsRejected() {
    RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
    RefreshToken expired =
        new RefreshToken(UUID.randomUUID(), "h", UUID.randomUUID(), NOW.minusSeconds(100), NOW.minusSeconds(1));
    when(repo.findByHashForUpdate(any())).thenReturn(Optional.of(expired));
    RefreshTokenService service = new RefreshTokenService(repo, props(), Clock.fixed(NOW, ZoneOffset.UTC));

    assertThatThrownBy(() -> service.rotate("raw"))
        .isInstanceOf(ApiException.class)
        .extracting("code")
        .isEqualTo("INVALID_REFRESH_TOKEN");
  }

  @Test
  void revokedRefreshTokenTriggersFamilyRevocation() {
    RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
    UUID family = UUID.randomUUID();
    RefreshToken used = new RefreshToken(UUID.randomUUID(), "h", family, NOW.minusSeconds(100), NOW.plusSeconds(1000));
    ReflectionTestUtils.setField(used, "revokedAt", NOW.minusSeconds(10));
    when(repo.findByHashForUpdate(any())).thenReturn(Optional.of(used));
    RefreshTokenService service = new RefreshTokenService(repo, props(), Clock.fixed(NOW, ZoneOffset.UTC));

    assertThatThrownBy(() -> service.rotate("raw")).isInstanceOf(ApiException.class);
    verify(repo).revokeFamily(family, NOW);
  }

  private static AppProperties props() {
    return new AppProperties(
        new AppProperties.Jwt("x", "deutschpath", Duration.ofMinutes(15), Duration.ofDays(30)),
        new AppProperties.Cors(List.of("http://localhost:4200")),
        new AppProperties.RefreshCookie("dp_refresh", "/api/auth", true, "Strict"),
        new AppProperties.Tutor("none", "", "m", "https://x", "low", 100, 1, 1, 1, 1, 100, Duration.ofSeconds(5)),
        null,
        null);
  }
}

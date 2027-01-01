package com.deutschpath.auth;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.common.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opaque refresh tokens with rotation and reuse detection.
 *
 * <p>Each successful refresh revokes the presented token and issues a new one in the same family.
 * Presenting an already-revoked token means it was copied: the whole family is revoked, which
 * logs out both the attacker and the legitimate session.
 */
@Service
public class RefreshTokenService {
  private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
  private static final SecureRandom RANDOM = new SecureRandom();

  /**
   * A page reloaded (or a second tab opened) while a refresh is in flight sends the previous token
   * again. Within this window that is a lost response, not theft. Kept short: it is also how long a
   * stolen, just-rotated token stays usable.
   */
  static final Duration REUSE_GRACE = Duration.ofSeconds(30);

  private final RefreshTokenRepository repo;
  private final Duration ttl;
  private final Clock clock;

  public RefreshTokenService(RefreshTokenRepository repo, AppProperties props, Clock clock) {
    this.repo = repo;
    this.ttl = props.jwt().refreshTokenTtl();
    this.clock = clock;
  }

  public record Issued(String rawToken, UUID userId, Instant expiresAt) {}

  @Transactional
  public Issued issue(UUID userId) {
    return create(userId, UUID.randomUUID()).issued();
  }

  /**
   * Validates and rotates. Throws 401 INVALID_REFRESH_TOKEN on any problem. The transaction still
   * commits on that exception so a reuse-triggered family revocation is persisted.
   */
  @Transactional(noRollbackFor = ApiException.class)
  public Issued rotate(String rawToken) {
    RefreshToken current =
        repo.findByHashForUpdate(hash(rawToken)).orElseThrow(RefreshTokenService::invalid);
    Instant now = Instant.now(clock);
    if (current.isRevoked()) {
      // Signing out (or a detected reuse) revokes the whole family, which also ends the grace.
      if (current.rotatedSince(now.minus(REUSE_GRACE))
          && current.getExpiresAt().isAfter(now)
          && repo.existsByFamilyIdAndRevokedAtIsNull(current.getFamilyId())) {
        return create(current.getUserId(), current.getFamilyId()).issued();
      }
      log.warn("Refresh token reuse detected; revoking token family");
      repo.revokeFamily(current.getFamilyId(), now);
      throw invalid();
    }
    if (!current.getExpiresAt().isAfter(now)) throw invalid();

    Created next = create(current.getUserId(), current.getFamilyId());
    current.revoke(now, next.entity().getId());
    return next.issued();
  }

  @Transactional
  public void revoke(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) return;
    repo.findByHashForUpdate(hash(rawToken)).ifPresent(t -> repo.revokeFamily(t.getFamilyId(), Instant.now(clock)));
  }

  @Transactional
  public void revokeAllForUser(UUID userId) {
    repo.revokeAllForUser(userId, Instant.now(clock));
  }

  /** Housekeeping: drop tokens expired for more than a week. */
  @Scheduled(cron = "0 17 3 * * *")
  @Transactional
  public void purgeExpired() {
    int n = repo.deleteExpiredBefore(Instant.now(clock).minus(Duration.ofDays(7)));
    if (n > 0) log.info("Purged {} expired refresh tokens", n);
  }

  private record Created(RefreshToken entity, Issued issued) {}

  private Created create(UUID userId, UUID familyId) {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant now = Instant.now(clock);
    RefreshToken entity = repo.save(new RefreshToken(userId, hash(raw), familyId, now, now.plus(ttl)));
    return new Created(entity, new Issued(raw, userId, entity.getExpiresAt()));
  }

  static String hash(String raw) {
    if (raw == null) return "";
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static ApiException invalid() {
    return ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Session expired. Please sign in again.");
  }
}

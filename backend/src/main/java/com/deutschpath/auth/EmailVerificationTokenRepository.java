package com.deutschpath.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationTokenRepository
    extends JpaRepository<EmailVerificationToken, UUID> {

  Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

  /** Most recent token of a kind, used or not (send cooldown). */
  Optional<EmailVerificationToken> findFirstByUserIdAndTokenTypeOrderByCreatedAtDesc(
      UUID userId, String tokenType);

  Optional<EmailVerificationToken>
      findFirstByUserIdAndCodeAndTokenTypeAndUsedAtIsNullOrderByCreatedAtDesc(
          UUID userId, String code, String tokenType);


  @Modifying
  @Query(
      "update EmailVerificationToken t set t.usedAt = :now where t.userId = :userId and t.tokenType = :type and t.usedAt is null")
  void invalidatePreviousForUser(
      @Param("userId") UUID userId, @Param("type") String type, @Param("now") Instant now);

  @Modifying
  @Query("delete from EmailVerificationToken t where t.expiresAt < :cutoff")
  int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}

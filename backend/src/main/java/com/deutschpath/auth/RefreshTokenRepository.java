package com.deutschpath.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

  /** Row lock: two concurrent refreshes with the same token cannot both succeed. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from RefreshToken t where t.tokenHash = :hash")
  Optional<RefreshToken> findByHashForUpdate(String hash);

  boolean existsByFamilyIdAndRevokedAtIsNull(UUID familyId);

  @Modifying
  @Query("update RefreshToken t set t.revokedAt = :at where t.familyId = :family and t.revokedAt is null")
  int revokeFamily(UUID family, Instant at);

  @Modifying
  @Query("update RefreshToken t set t.revokedAt = :at where t.userId = :userId and t.revokedAt is null")
  int revokeAllForUser(UUID userId, Instant at);

  @Modifying
  @Query("delete from RefreshToken t where t.expiresAt < :before")
  int deleteExpiredBefore(Instant before);
}

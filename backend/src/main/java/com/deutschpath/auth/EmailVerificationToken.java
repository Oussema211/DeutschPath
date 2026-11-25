package com.deutschpath.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "email_verification_tokens")
public class EmailVerificationToken {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(name = "token_hash", nullable = false, length = 64, unique = true)
  private String tokenHash;

  @Column(nullable = false, length = 6)
  private String code;

  @Column(name = "token_type", nullable = false, length = 32)
  private String tokenType = "EMAIL_CONFIRMATION";

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "used_at")
  private Instant usedAt;

  protected EmailVerificationToken() {}

  public EmailVerificationToken(
      UUID userId, String tokenHash, String code, String tokenType, Instant expiresAt, Instant createdAt) {
    this.userId = userId;
    this.tokenHash = tokenHash;
    this.code = code;
    this.tokenType = tokenType;
    this.expiresAt = expiresAt;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public String getCode() {
    return code;
  }

  public String getTokenType() {
    return tokenType;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUsedAt() {
    return usedAt;
  }

  public void markUsed(Instant at) {
    this.usedAt = at;
  }

  public boolean isValid(Instant now) {
    return usedAt == null && expiresAt.isAfter(now);
  }
}

package com.deutschpath.user;

import com.deutschpath.common.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "users")
public class User extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false, length = 254)
  private String email;

  /** Null for accounts created with Google until the student sets a password. */
  @Column(name = "password_hash", length = 100)
  private String passwordHash;

  /** Google account id ("sub"), set once the account is linked to Google sign-in. */
  @Column(name = "google_subject", length = 255)
  private String googleSubject;

  @Column(nullable = false)
  private boolean enabled = true;

  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified = false;

  @Column(name = "last_login_at")
  private Instant lastLoginAt;

  @ManyToMany(fetch = FetchType.EAGER)
  @JoinTable(
      name = "user_roles",
      joinColumns = @JoinColumn(name = "user_id"),
      inverseJoinColumns = @JoinColumn(name = "role_id"))
  private Set<Role> roles = new HashSet<>();

  protected User() {}

  public User(String email, String passwordHash) {
    this.email = email;
    this.passwordHash = passwordHash;
  }

  public UUID getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public void changePasswordHash(String hash) {
    this.passwordHash = hash;
  }

  public boolean hasPassword() {
    return passwordHash != null;
  }

  public String getGoogleSubject() {
    return googleSubject;
  }

  public void linkGoogle(String subject) {
    this.googleSubject = subject;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public boolean isEmailVerified() {
    return emailVerified;
  }

  public void setEmailVerified(boolean emailVerified) {
    this.emailVerified = emailVerified;
  }

  public Instant getLastLoginAt() {
    return lastLoginAt;
  }

  public void recordLogin(Instant at) {
    this.lastLoginAt = at;
  }

  public Set<Role> getRoles() {
    return roles;
  }

  public void addRole(Role role) {
    roles.add(role);
  }

  public Set<String> roleNames() {
    return roles.stream().map(Role::getName).collect(Collectors.toUnmodifiableSet());
  }

  public boolean hasRole(String name) {
    return roles.stream().anyMatch(r -> r.getName().equals(name));
  }
}

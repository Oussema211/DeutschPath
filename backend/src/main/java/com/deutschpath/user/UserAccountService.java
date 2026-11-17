package com.deutschpath.user;

import com.deutschpath.common.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public API of the user module for account creation and lookup. */
@Service
public class UserAccountService {
  private final UserRepository users;
  private final RoleRepository roles;
  private final StudentProfileRepository profiles;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

  public UserAccountService(
      UserRepository users,
      RoleRepository roles,
      StudentProfileRepository profiles,
      PasswordEncoder passwordEncoder,
      Clock clock) {
    this.users = users;
    this.roles = roles;
    this.profiles = profiles;
    this.passwordEncoder = passwordEncoder;
    this.clock = clock;
  }

  /** Snapshot of an account, safe to pass between modules (no password hash). */
  public record Account(
      UUID id, String email, String displayName, Set<String> roles, boolean enabled, boolean onboardingCompleted) {}

  @Transactional
  public Account registerStudent(String email, String rawPassword, String displayName) {
    return create(email, rawPassword, displayName, Set.of(Role.STUDENT));
  }

  @Transactional
  public Account create(String email, String rawPassword, String displayName, Set<String> roleNames) {
    String normalized = normalizeEmail(email);
    if (users.existsByEmailIgnoreCase(normalized)) {
      throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists.");
    }
    User user = new User(normalized, passwordEncoder.encode(rawPassword));
    for (String name : roleNames) {
      user.addRole(
          roles.findByName(name).orElseThrow(() -> new IllegalStateException("Missing role " + name)));
    }
    users.save(user);
    StudentProfile profile = profiles.save(new StudentProfile(user.getId(), displayName.trim()));
    return toAccount(user, profile);
  }

  /** Returns the account only when the password matches and the account is enabled. */
  @Transactional
  public Optional<Account> authenticate(String email, String rawPassword) {
    Optional<User> found = users.findByEmailIgnoreCase(normalizeEmail(email));
    if (found.isEmpty()) {
      // Same BCrypt cost for unknown emails, so response time does not reveal which emails exist.
      passwordEncoder.matches(rawPassword, dummyHash());
      return Optional.empty();
    }
    User user = found.get();
    if (!passwordEncoder.matches(rawPassword, user.getPasswordHash()) || !user.isEnabled()) {
      return Optional.empty();
    }
    user.recordLogin(Instant.now(clock));
    return Optional.of(toAccount(user, profiles.findById(user.getId()).orElse(null)));
  }

  @Transactional(readOnly = true)
  public Optional<Account> findActive(UUID userId) {
    return users
        .findById(userId)
        .filter(User::isEnabled)
        .map(u -> toAccount(u, profiles.findById(u.getId()).orElse(null)));
  }

  @Transactional(readOnly = true)
  public boolean exists(String email) {
    return users.existsByEmailIgnoreCase(normalizeEmail(email));
  }

  private volatile String dummyHash;

  /** Real BCrypt hash of a random value (same cost as user hashes); never matches. */
  private String dummyHash() {
    if (dummyHash == null) dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    return dummyHash;
  }

  public record StudentRow(UUID id, String email, String displayName, java.time.Instant createdAt, Instant lastLoginAt, boolean enabled) {}

  public record StudentPage(java.util.List<StudentRow> items, long total, int page, int size) {}

  /** Staff only (enforced by the admin controller). */
  @Transactional(readOnly = true)
  public StudentPage searchStudents(String query, int page, int size) {
    String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
    var result = users.searchStudents(q, org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 100)));
    var rows = result.getContent().stream()
        .map(u -> new StudentRow(u.getId(), u.getEmail(),
            profiles.findById(u.getId()).map(StudentProfile::getDisplayName).orElse(u.getEmail()),
            u.getCreatedAt(), u.getLastLoginAt(), u.isEnabled()))
        .toList();
    return new StudentPage(rows, result.getTotalElements(), result.getNumber(), result.getSize());
  }

  @Transactional(readOnly = true)
  public Optional<Account> findStudent(UUID userId) {
    return users.findById(userId).filter(u -> u.hasRole(Role.STUDENT))
        .map(u -> toAccount(u, profiles.findById(u.getId()).orElse(null)));
  }

  static String normalizeEmail(String email) {
    return email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
  }

  private Account toAccount(User u, StudentProfile p) {
    return new Account(
        u.getId(),
        u.getEmail(),
        p != null ? p.getDisplayName() : u.getEmail(),
        u.roleNames(),
        u.isEnabled(),
        p != null && p.isOnboardingCompleted());
  }
}

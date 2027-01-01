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
      UUID id,
      String email,
      String displayName,
      Set<String> roles,
      boolean enabled,
      boolean onboardingCompleted,
      boolean emailVerified,
      boolean hasPassword,
      boolean googleLinked,
      String uiLocale) {}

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
    StudentProfile created = new StudentProfile(user.getId(), displayName.trim());
    // The language the visitor was using when signing up (X-DP-Lang) becomes their account language.
    created.setUiLocale(com.deutschpath.common.i18n.ContentLang.current());
    StudentProfile profile = profiles.save(created);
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
    if (!user.hasPassword()) {
      // Google-only account: same cost as a real check, never matches.
      passwordEncoder.matches(rawPassword, dummyHash());
      return Optional.empty();
    }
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

  @Transactional
  public Account markEmailVerified(UUID userId) {
    User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    user.setEmailVerified(true);
    users.save(user);
    return toAccount(user, profiles.findById(user.getId()).orElse(null));
  }

  @Transactional(readOnly = true)
  public Optional<Account> findByEmail(String email) {
    return users.findByEmailIgnoreCase(normalizeEmail(email))
        .map(u -> toAccount(u, profiles.findById(u.getId()).orElse(null)));
  }

  /** Interface language of the student ("fr", "en", "ar"); used for emails. */
  @Transactional(readOnly = true)
  public String uiLocale(UUID userId) {
    return profiles.findById(userId).map(StudentProfile::getUiLocale).orElse("fr");
  }

  @Transactional(readOnly = true)
  public boolean hasPassword(UUID userId) {
    return users.findById(userId).map(User::hasPassword).orElse(false);
  }

  /** Outcome of a Google sign-in: the account, and whether an unverified local password was dropped. */
  public record GoogleLogin(Account account, boolean created, boolean revokedUnverifiedPassword) {}

  /**
   * Resolves a verified Google identity to an account:
   *
   * <ol>
   *   <li>already linked (by Google subject) → that account;
   *   <li>an account with the same email → link it. If that email was never verified, someone
   *       else may have registered it with their own password ("pre-hijacking"), so the password
   *       is removed and the caller revokes existing sessions;
   *   <li>otherwise a new student account without a password, email verified.
   * </ol>
   */
  @Transactional
  public GoogleLogin signInWithGoogle(String subject, String email, String displayName) {
    Optional<User> linked = users.findByGoogleSubject(subject);
    if (linked.isPresent()) {
      User u = linked.get();
      if (!u.isEnabled()) throw ApiException.forbidden("ACCOUNT_DISABLED", "This account is disabled.");
      u.recordLogin(Instant.now(clock));
      return new GoogleLogin(toAccount(u, profiles.findById(u.getId()).orElse(null)), false, false);
    }
    String normalized = normalizeEmail(email);
    Optional<User> byEmail = users.findByEmailIgnoreCase(normalized);
    if (byEmail.isPresent()) {
      User u = byEmail.get();
      if (!u.isEnabled()) throw ApiException.forbidden("ACCOUNT_DISABLED", "This account is disabled.");
      boolean dropPassword = !u.isEmailVerified() && u.hasPassword();
      if (dropPassword) u.changePasswordHash(null);
      u.linkGoogle(subject);
      u.setEmailVerified(true);
      u.recordLogin(Instant.now(clock));
      return new GoogleLogin(toAccount(u, profiles.findById(u.getId()).orElse(null)), false, dropPassword);
    }
    User user = new User(normalized, null);
    user.addRole(roles.findByName(Role.STUDENT).orElseThrow(() -> new IllegalStateException("Missing role STUDENT")));
    user.linkGoogle(subject);
    user.setEmailVerified(true);
    user.recordLogin(Instant.now(clock));
    users.save(user);
    String name = displayName == null || displayName.isBlank() ? normalized.substring(0, normalized.indexOf('@')) : displayName.trim();
    if (name.length() > 80) name = name.substring(0, 80);
    StudentProfile created = new StudentProfile(user.getId(), name);
    created.setUiLocale(com.deutschpath.common.i18n.ContentLang.current());
    StudentProfile profile = profiles.save(created);
    return new GoogleLogin(toAccount(user, profile), true, false);
  }

  /** Sets a new password (reset flow or change). Also confirms the email for the reset flow. */
  @Transactional
  public Account setPassword(UUID userId, String rawPassword, boolean markEmailVerified) {
    User user = users.findById(userId).filter(User::isEnabled).orElseThrow(() -> ApiException.notFound("User"));
    user.changePasswordHash(passwordEncoder.encode(rawPassword));
    if (markEmailVerified) user.setEmailVerified(true);
    return toAccount(user, profiles.findById(user.getId()).orElse(null));
  }

  /**
   * Changes the password of a signed-in user. The current password is required when one exists
   * (Google-only accounts set their first password without it).
   */
  @Transactional
  public Account changePassword(UUID userId, String currentPassword, String newPassword) {
    User user = users.findById(userId).filter(User::isEnabled).orElseThrow(() -> ApiException.notFound("User"));
    if (user.hasPassword()
        && (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash()))) {
      throw ApiException.badRequest("WRONG_PASSWORD", "The current password is incorrect.");
    }
    user.changePasswordHash(passwordEncoder.encode(newPassword));
    return toAccount(user, profiles.findById(user.getId()).orElse(null));
  }

  /**
   * Deletes a student with everything linked to them (foreign keys cascade). Staff accounts are
   * refused: removing the last admin would lock the school out.
   */
  @Transactional
  public void deleteStudent(UUID userId, String password, String email) {
    User user = users.findById(userId).filter(User::isEnabled).orElseThrow(() -> ApiException.notFound("User"));
    if (user.hasRole(Role.ADMIN) || user.hasRole(Role.TEACHER)) {
      throw ApiException.forbidden("STAFF_ACCOUNT", "Staff accounts cannot be deleted here.");
    }
    if (user.hasPassword()) {
      if (password == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
        throw ApiException.badRequest("WRONG_PASSWORD", "The current password is incorrect.");
      }
    } else if (!user.getEmail().equals(normalizeEmail(email))) {
      throw ApiException.badRequest("WRONG_EMAIL", "Type the email address of this account.");
    }
    users.delete(user);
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
        p != null && p.isOnboardingCompleted(),
        u.isEmailVerified(),
        u.hasPassword(),
        u.getGoogleSubject() != null,
        p != null ? p.getUiLocale() : "fr");
  }
}

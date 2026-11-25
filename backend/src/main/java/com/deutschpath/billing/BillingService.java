package com.deutschpath.billing;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.common.mail.Mailer;
import com.deutschpath.notification.NotificationService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Free trial + manual monthly payments (Flouci / D17 transfer, screenshot, staff approval).
 *
 * <p>Access rule: staff always; students while the trial runs or until {@code paid_until}. Without
 * access a student keeps their account, progress and word revision, but lessons, exams and AI
 * features answer 402 SUBSCRIPTION_REQUIRED.
 */
@Service
public class BillingService {
  private static final Logger log = LoggerFactory.getLogger(BillingService.class);
  public static final int MAX_PROOF_BYTES = 5 * 1024 * 1024;

  private final JdbcTemplate jdbc;
  private final BillingProperties props;
  private final NotificationService notifications;
  private final Mailer mailer;
  private final Clock clock;

  public BillingService(
      JdbcTemplate jdbc, BillingProperties props, NotificationService notifications, Mailer mailer, Clock clock) {
    this.jdbc = jdbc;
    this.props = props;
    this.notifications = notifications;
    this.mailer = mailer;
    this.clock = clock;
  }

  // ------------------------------------------------------------------ views -------------

  public enum State { TRIAL, ACTIVE, EXPIRED, STAFF }

  public record PaymentMethod(String code, String account, String holder) {}

  public record PaymentView(
      UUID id, String method, int amountMillimes, int months, String reference, String status,
      String adminNote, Instant createdAt, Instant reviewedAt) {}

  public record Status(
      State state,
      boolean hasAccess,
      Instant trialEndsAt,
      Instant paidUntil,
      Instant accessUntil,
      long daysLeft,
      int priceMillimes,
      List<PaymentMethod> methods,
      PaymentView pending) {}

  public record AdminRequest(
      UUID id, UUID userId, String email, String displayName, String method, int amountMillimes,
      int months, String reference, String status, String adminNote, Instant createdAt,
      Instant reviewedAt, Instant trialEndsAt, Instant paidUntil) {}

  public record Proof(byte[] data, String mime) {}

  // ------------------------------------------------------------------ access ------------

  public boolean hasAccess(UUID userId) {
    return status(userId).hasAccess();
  }

  /** Throws 402 SUBSCRIPTION_REQUIRED when the trial is over and no payment covers today. */
  public void requireAccess(UUID userId) {
    if (!hasAccess(userId)) {
      throw new ApiException(
          HttpStatus.PAYMENT_REQUIRED,
          "SUBSCRIPTION_REQUIRED",
          "Your free trial has ended. Renew your subscription to continue.");
    }
  }

  @Transactional(readOnly = true)
  public Status status(UUID userId) {
    Instant now = Instant.now(clock);
    boolean staff = isStaff(userId);
    Row row = row(userId);
    Instant accessUntil = later(row.trialEndsAt(), row.paidUntil());
    boolean paidActive = row.paidUntil() != null && row.paidUntil().isAfter(now);
    boolean trialActive = row.trialEndsAt().isAfter(now);
    State state = staff ? State.STAFF : paidActive ? State.ACTIVE : trialActive ? State.TRIAL : State.EXPIRED;
    long daysLeft = accessUntil.isAfter(now) ? (long) Math.ceil(ChronoUnit.HOURS.between(now, accessUntil) / 24.0) : 0;
    return new Status(
        state, staff || paidActive || trialActive, row.trialEndsAt(), row.paidUntil(), accessUntil, daysLeft,
        props.priceMillimes(), methods(), pending(userId).orElse(null));
  }

  private List<PaymentMethod> methods() {
    List<PaymentMethod> m = new java.util.ArrayList<>();
    if (props.flouciEnabled()) m.add(new PaymentMethod("FLOUCI", props.flouciAccount(), props.flouciHolder()));
    if (props.d17Enabled()) m.add(new PaymentMethod("D17", props.d17Account(), props.d17Holder()));
    return m;
  }

  // ------------------------------------------------------------------ student -----------

  @Transactional
  public PaymentView submit(UUID userId, String method, int months, String reference, byte[] proof) {
    if (!("FLOUCI".equals(method) && props.flouciEnabled()) && !("D17".equals(method) && props.d17Enabled())) {
      throw ApiException.badRequest("UNKNOWN_METHOD", "This payment method is not available.");
    }
    if (months < 1 || months > 12) throw ApiException.badRequest("INVALID_MONTHS", "Choose between 1 and 12 months.");
    String mime = imageMime(proof);
    if (mime == null) throw ApiException.badRequest("INVALID_PROOF", "Upload a JPG, PNG or WebP screenshot.");
    String ref = reference == null || reference.isBlank() ? null : reference.strip();
    if (ref != null && ref.length() > 80) ref = ref.substring(0, 80);
    ensureRow(userId);
    UUID id = UUID.randomUUID();
    try {
      jdbc.update(
          """
          insert into payment_requests (id, user_id, method, amount_millimes, months, reference, proof, proof_mime)
          values (?, ?, ?, ?, ?, ?, ?, ?)
          """,
          id, userId, method, props.priceMillimes() * months, months, ref, proof, mime);
    } catch (DuplicateKeyException e) {
      throw ApiException.conflict("PAYMENT_PENDING", "A payment is already waiting for review.");
    }
    notifyStaff(userId, method, months);
    return pending(userId).orElseThrow();
  }

  @Transactional(readOnly = true)
  public List<PaymentView> history(UUID userId) {
    return jdbc.query(
        """
        select id, method, amount_millimes, months, reference, status, admin_note, created_at, reviewed_at
        from payment_requests where user_id = ? order by created_at desc limit 24
        """,
        (rs, i) -> paymentView(rs), userId);
  }

  private Optional<PaymentView> pending(UUID userId) {
    return jdbc.query(
            """
            select id, method, amount_millimes, months, reference, status, admin_note, created_at, reviewed_at
            from payment_requests where user_id = ? and status = 'PENDING'
            """,
            (rs, i) -> paymentView(rs), userId)
        .stream()
        .findFirst();
  }

  // ------------------------------------------------------------------ staff -------------

  @Transactional(readOnly = true)
  public List<AdminRequest> requests(String status) {
    String s = status == null || status.isBlank() ? "PENDING" : status;
    return jdbc.query(
        """
        select r.id, r.user_id, u.email, p.display_name, r.method, r.amount_millimes, r.months, r.reference,
               r.status, r.admin_note, r.created_at, r.reviewed_at, s.trial_ends_at, s.paid_until
        from payment_requests r
        join users u on u.id = r.user_id
        left join student_profiles p on p.user_id = r.user_id
        left join subscriptions s on s.user_id = r.user_id
        where (? = 'ALL' or r.status = ?)
        order by r.created_at desc
        limit 200
        """,
        (rs, i) -> new AdminRequest(
            rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("email"),
            rs.getString("display_name"), rs.getString("method"), rs.getInt("amount_millimes"), rs.getInt("months"),
            rs.getString("reference"), rs.getString("status"), rs.getString("admin_note"),
            instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("reviewed_at")),
            instant(rs.getTimestamp("trial_ends_at")), instant(rs.getTimestamp("paid_until"))),
        s, s);
  }

  @Transactional(readOnly = true)
  public Proof proof(UUID requestId) {
    return jdbc.query(
            "select proof, proof_mime from payment_requests where id = ?",
            (rs, i) -> new Proof(rs.getBytes("proof"), rs.getString("proof_mime")), requestId)
        .stream()
        .findFirst()
        .orElseThrow(() -> ApiException.notFound("Payment"));
  }

  /** Approves a pending payment: access is extended from max(now, current paid_until). */
  @Transactional
  public AdminRequest approve(UUID requestId, UUID staffId, Integer monthsOverride, String note) {
    PendingRow r = pendingRow(requestId);
    int months = monthsOverride != null ? monthsOverride : r.months();
    if (months < 1 || months > 12) throw ApiException.badRequest("INVALID_MONTHS", "Choose between 1 and 12 months.");
    Instant newUntil = extend(r.userId(), months);
    jdbc.update(
        "update payment_requests set status = 'APPROVED', months = ?, admin_note = ?, reviewed_by = ?, reviewed_at = ? where id = ?",
        months, trim(note), staffId, Timestamp.from(Instant.now(clock)), requestId);
    String date = newUntil.atZone(ZoneOffset.UTC).toLocalDate().toString();
    String[] t = switch (localeOf(r.userId())) {
      case "en" -> new String[] {"Subscription activated", "Thank you! Your access is active until " + date + "."};
      case "ar" -> new String[] {"الاشتراك تفعّل", "يعطيك الصحة! النفاذ متاعك فعّال حتى " + date + "."};
      default -> new String[] {"Abonnement activé", "Merci ! Ton accès est actif jusqu'au " + date + "."};
    };
    notifications.create(r.userId(), "PAYMENT_APPROVED", t[0], t[1], "/app/subscription");
    return requests("ALL").stream().filter(x -> x.id().equals(requestId)).findFirst().orElseThrow();
  }

  @Transactional
  public AdminRequest reject(UUID requestId, UUID staffId, String note) {
    PendingRow r = pendingRow(requestId);
    if (note == null || note.isBlank()) {
      throw ApiException.badRequest("NOTE_REQUIRED", "Tell the student why the payment was rejected.");
    }
    jdbc.update(
        "update payment_requests set status = 'REJECTED', admin_note = ?, reviewed_by = ?, reviewed_at = ? where id = ?",
        trim(note), staffId, Timestamp.from(Instant.now(clock)), requestId);
    String title = switch (localeOf(r.userId())) {
      case "en" -> "Payment not validated";
      case "ar" -> "الخلاص ما تقبلش";
      default -> "Paiement non validé";
    };
    notifications.create(r.userId(), "PAYMENT_REJECTED", title, trim(note), "/app/subscription");
    return requests("ALL").stream().filter(x -> x.id().equals(requestId)).findFirst().orElseThrow();
  }

  /** Staff gift / correction: adds days of access without a payment. */
  @Transactional
  public Status grantDays(UUID userId, int days) {
    if (days < 1 || days > 366) throw ApiException.badRequest("INVALID_DAYS", "Choose between 1 and 366 days.");
    Row row = ensureRow(userId);
    Instant base = later(Instant.now(clock), row.paidUntil());
    jdbc.update("update subscriptions set paid_until = ?, updated_at = now() where user_id = ?",
        Timestamp.from(base.plus(days, ChronoUnit.DAYS)), userId);
    return status(userId);
  }

  // ------------------------------------------------------------------ internals ---------

  private record Row(Instant trialEndsAt, Instant paidUntil) {}

  private record PendingRow(UUID userId, int months) {}

  /**
   * Read-only view of the subscription. Without a row yet, the trial is counted from account
   * creation (no write: this runs inside read-only request transactions).
   */
  private Row row(UUID userId) {
    return jdbc.query(
            """
            select coalesce(s.trial_ends_at, u.created_at + make_interval(days => ?)) as trial_ends_at, s.paid_until
            from users u left join subscriptions s on s.user_id = u.id
            where u.id = ?
            """,
            (rs, i) -> new Row(instant(rs.getTimestamp("trial_ends_at")), instant(rs.getTimestamp("paid_until"))),
            props.trialDays(), userId)
        .stream()
        .findFirst()
        .orElseThrow(() -> ApiException.notFound("User"));
  }

  /** Creates the subscription row (write paths only). */
  private Row ensureRow(UUID userId) {
    jdbc.update(
        """
        insert into subscriptions (user_id, trial_ends_at)
        select id, created_at + make_interval(days => ?) from users where id = ?
        on conflict (user_id) do nothing
        """,
        props.trialDays(), userId);
    return row(userId);
  }

  private PendingRow pendingRow(UUID requestId) {
    return jdbc.query(
            "select user_id, months, status from payment_requests where id = ? for update",
            (rs, i) -> {
              if (!"PENDING".equals(rs.getString("status"))) {
                throw ApiException.conflict("ALREADY_REVIEWED", "This payment was already reviewed.");
              }
              return new PendingRow(rs.getObject("user_id", UUID.class), rs.getInt("months"));
            },
            requestId)
        .stream()
        .findFirst()
        .orElseThrow(() -> ApiException.notFound("Payment"));
  }

  private Instant extend(UUID userId, int months) {
    Row row = ensureRow(userId);
    // A student paying during the trial keeps the remaining trial days.
    Instant base = later(later(Instant.now(clock), row.paidUntil()), row.trialEndsAt());
    Instant until = base.atZone(ZoneOffset.UTC).plusMonths(months).toInstant();
    jdbc.update("update subscriptions set paid_until = ?, updated_at = now() where user_id = ?", Timestamp.from(until), userId);
    return until;
  }

  private String localeOf(UUID userId) {
    return jdbc.query("select ui_locale from student_profiles where user_id = ?", (rs, i) -> rs.getString(1), userId)
        .stream().findFirst().orElse("fr");
  }

  private boolean isStaff(UUID userId) {
    Integer n = jdbc.queryForObject(
        """
        select count(*) from user_roles ur join roles r on r.id = ur.role_id
        where ur.user_id = ? and r.name in ('ADMIN', 'TEACHER')
        """,
        Integer.class, userId);
    return n != null && n > 0;
  }

  private void notifyStaff(UUID studentId, String method, int months) {
    String who = jdbc.query(
            "select coalesce(p.display_name, u.email) from users u left join student_profiles p on p.user_id = u.id where u.id = ?",
            (rs, i) -> rs.getString(1), studentId)
        .stream().findFirst().orElse("Un élève");
    List<Object[]> admins = jdbc.query(
        """
        select u.id, u.email from users u join user_roles ur on ur.user_id = u.id join roles r on r.id = ur.role_id
        where r.name = 'ADMIN' and u.enabled
        """,
        (rs, i) -> new Object[] {rs.getObject(1, UUID.class), rs.getString(2)});
    String body = who + " a envoyé une preuve de paiement " + method + " (" + months + " mois).";
    for (Object[] a : admins) {
      notifications.create((UUID) a[0], "PAYMENT_PENDING", "Nouveau paiement à vérifier", body, "/admin/payments");
      mailer.send(new Mailer.OutgoingEmail((String) a[1], "DeutschPath · paiement à vérifier", body
          + "\n\nOuvre l'espace enseignant → Paiements pour vérifier la capture.", null));
    }
    log.info("Payment proof submitted ({} , {} month(s)); {} admin(s) notified", method, months, admins.size());
  }

  /** JPEG / PNG / WebP by magic bytes (the declared Content-Type is not trusted). */
  static String imageMime(byte[] d) {
    if (d == null || d.length < 12 || d.length > MAX_PROOF_BYTES) return null;
    if ((d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
    if ((d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
    if (d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
      return "image/webp";
    }
    return null;
  }

  private static PaymentView paymentView(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new PaymentView(
        rs.getObject("id", UUID.class), rs.getString("method"), rs.getInt("amount_millimes"), rs.getInt("months"),
        rs.getString("reference"), rs.getString("status"), rs.getString("admin_note"),
        instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("reviewed_at")));
  }

  private static Instant later(Instant a, Instant b) {
    if (a == null) return b;
    if (b == null) return a;
    return a.isAfter(b) ? a : b;
  }

  private static Instant instant(Timestamp t) {
    return t == null ? null : t.toInstant();
  }

  private static String trim(String s) {
    if (s == null || s.isBlank()) return null;
    String t = s.strip();
    return t.length() > 500 ? t.substring(0, 500) : t;
  }
}

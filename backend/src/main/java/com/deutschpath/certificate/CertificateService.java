package com.deutschpath.certificate;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.notification.NotificationService;
import com.deutschpath.progress.ProgressEvents;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DeutschPath level certificates, issued automatically when a student passes a level exam
 * (a lesson of kind EXAM). Each certificate has a short public code so an employer or school can
 * check it at /verify/CODE. These are school completion certificates, not official exam results.
 */
@Service
public class CertificateService {
  private static final Logger log = LoggerFactory.getLogger(CertificateService.class);
  /** Unambiguous characters (no 0/O, 1/I/L). */
  private static final char[] ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();
  private static final SecureRandom RANDOM = new SecureRandom();

  private final JdbcTemplate jdbc;
  private final CurriculumQueryService curriculum;
  private final NotificationService notifications;

  public CertificateService(JdbcTemplate jdbc, CurriculumQueryService curriculum, NotificationService notifications) {
    this.jdbc = jdbc;
    this.curriculum = curriculum;
    this.notifications = notifications;
  }

  public record CertificateView(
      UUID id, String cefr, String holderName, int scorePercent, String code, Instant issuedAt,
      String courseTitle) {}

  /** Public verification result: only what the certificate itself shows. */
  public record Verification(boolean valid, String cefr, String holderName, int scorePercent, Instant issuedAt) {}

  @EventListener
  @Transactional
  public void onAssessment(ProgressEvents.AssessmentSubmitted e) {
    if (!e.passed()) return;
    CourseStructure course = curriculum.courseOfLesson(e.lessonId());
    LessonNode lesson = course.lesson(e.lessonId());
    if (lesson == null || !lesson.exam()) return;
    String cefr = lesson.module().level().cefr();
    String name = jdbc.query("select display_name from student_profiles where user_id = ?",
            (rs, i) -> rs.getString(1), e.userId())
        .stream().findFirst().orElse("");
    int inserted = jdbc.update(
        """
        insert into certificates (user_id, course_id, cefr_code, exam_lesson_id, holder_name, score_percent, code)
        values (?, ?, ?, ?, ?, ?, ?)
        on conflict (user_id, course_id, cefr_code) do nothing
        """,
        e.userId(), course.id(), cefr, e.lessonId(), name, e.scorePercent(), newCode());
    if (inserted == 1) {
      String locale = jdbc.query("select ui_locale from student_profiles where user_id = ?",
              (rs, i) -> rs.getString(1), e.userId())
          .stream().findFirst().orElse("fr");
      String[] t = switch (locale) {
        case "en" -> new String[] {"Certificate " + cefr + " earned!", "Congratulations, you passed the " + cefr + " exam."};
        case "ar" -> new String[] {"شهادة " + cefr + " عندك!", "مبروك، نجحت في امتحان " + cefr + "."};
        default -> new String[] {"Certificat " + cefr + " obtenu !", "Bravo, tu as réussi l'examen " + cefr + "."};
      };
      notifications.create(e.userId(), "CERTIFICATE", t[0], t[1], "/app/certificates");
      log.info("Certificate {} issued", cefr);
    }
  }

  @Transactional(readOnly = true)
  public List<CertificateView> mine(UUID userId) {
    return jdbc.query(
        """
        select c.id, c.cefr_code, c.holder_name, c.score_percent, c.code, c.issued_at, co.title
        from certificates c join courses co on co.id = c.course_id
        where c.user_id = ? order by c.issued_at
        """,
        (rs, i) -> new CertificateView(
            rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getString(5),
            rs.getTimestamp(6).toInstant(), rs.getString(7)),
        userId);
  }

  @Transactional(readOnly = true)
  public Verification verify(String code) {
    String c = code == null ? "" : code.strip().toUpperCase(java.util.Locale.ROOT);
    if (!c.matches("[2-9A-Z]{10}")) return new Verification(false, null, null, 0, null);
    return jdbc.query(
            "select cefr_code, holder_name, score_percent, issued_at from certificates where code = ?",
            (rs, i) -> new Verification(true, rs.getString(1), rs.getString(2), rs.getInt(3),
                rs.getTimestamp(4).toInstant()),
            c)
        .stream()
        .findFirst()
        .orElse(new Verification(false, null, null, 0, null));
  }

  @Transactional(readOnly = true)
  public CertificateView one(UUID userId, UUID id) {
    return mine(userId).stream().filter(x -> x.id().equals(id)).findFirst()
        .orElseThrow(() -> ApiException.notFound("Certificate"));
  }

  static String newCode() {
    char[] c = new char[10];
    for (int i = 0; i < c.length; i++) c[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
    return new String(c);
  }

  @SuppressWarnings("unused")
  private static Timestamp ts(Instant i) {
    return Timestamp.from(i);
  }
}

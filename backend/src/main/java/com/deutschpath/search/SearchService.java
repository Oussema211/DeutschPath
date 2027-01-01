package com.deutschpath.search;

import com.deutschpath.billing.BillingService;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumSpi.LessonStateProvider;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LessonState;
import com.deutschpath.curriculum.CurriculumViews.StudentCourseView;
import com.deutschpath.user.ProfileService;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quick search over the student's own course: lesson titles (in the current content language) and
 * course vocabulary in German, French, Arabic and English. Accents and umlauts are optional
 * ("grosse" finds "Größe").
 */
@Service
@Transactional(readOnly = true)
public class SearchService {
  static final int MAX_LESSONS = 8;
  static final int MAX_WORDS = 8;

  /** SQL twin of {@link #fold}: the two character lists map one to one, the rest is deleted. */
  private static final String FOLD_FROM =
      "äöüéèêëàâîïôûùç\u0623\u0625\u0622\u0624\u0626\u064B\u064C\u064D\u064E\u064F\u0650\u0651\u0652";
  private static final String FOLD_TO = "aoueeeeaaiiouuc\u0627\u0627\u0627\u0648\u064A";

  private final JdbcTemplate jdbc;
  private final ProfileService profiles;
  private final CurriculumQueryService curriculum;
  private final LessonStateProvider states;
  private final BillingService billing;

  SearchService(
      JdbcTemplate jdbc,
      ProfileService profiles,
      CurriculumQueryService curriculum,
      LessonStateProvider states,
      BillingService billing) {
    this.jdbc = jdbc;
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.states = states;
    this.billing = billing;
  }

  public record LessonHit(UUID id, String title, String moduleTitle, String cefr, int estimatedMinutes, LessonState state) {}

  /** {@code lessonId} is the lesson that teaches the word. */
  public record WordHit(
      UUID id, String german, String article, String translationFr, String translationAr, String translationEn,
      String cefr, UUID lessonId, boolean lessonLocked) {}

  public record Results(List<LessonHit> lessons, List<WordHit> words) {}

  public Results search(UUID userId, String query) {
    String q = fold(query);
    if (q.length() < 2) return new Results(List.of(), List.of());
    Optional<CourseStructure> found = curriculum.courseIfPublished(profiles.get(userId).currentCourseId());
    if (found.isEmpty()) return new Results(List.of(), List.of());
    CourseStructure course = found.get();
    StudentCourseView view = states.viewFor(userId, course);
    List<LessonHit> lessons = course.lessons().stream()
        .filter(l -> fold(l.title()).contains(q) || fold(l.summary()).contains(q) || fold(l.module().title()).contains(q))
        // Title matches first; the stable sort keeps curriculum order inside each group.
        .sorted(java.util.Comparator.comparing(l -> !fold(l.title()).contains(q)))
        .limit(MAX_LESSONS)
        .map(l -> new LessonHit(l.id(), l.title(), l.module().title(), l.module().level().cefr(),
            l.estimatedMinutes(), view.stateOf(l.id())))
        .toList();
    // Word translations are paid content, like the games' word pool.
    return new Results(lessons, billing.hasAccess(userId) ? words(course, view, q) : List.of());
  }

  private List<WordHit> words(CourseStructure course, StudentCourseView view, String q) {
    UUID[] lessonIds = course.lessons().stream().map(LessonNode::id).toArray(UUID[]::new);
    return jdbc.query(
        """
        with folded as (
          select v.*,
                 replace(translate(lower(v.german), ?, ?), 'ß', 'ss') as de,
                 translate(lower(concat_ws(chr(10), v.translation_fr, v.translation_ar, v.translation_en)), ?, ?) as tr
          from vocabulary_items v
          where v.lesson_id = any(?)
        )
        select id, german, article, translation_fr, translation_ar, translation_en, cefr_level, lesson_id
        from folded
        where strpos(de, ?) > 0 or strpos(tr, ?) > 0
        order by (de = ?) desc, (strpos(de, ?) = 1) desc, (strpos(de, ?) > 0) desc, length(german), german
        limit ?
        """,
        (rs, i) -> {
          UUID lessonId = rs.getObject("lesson_id", UUID.class);
          return new WordHit(
              rs.getObject("id", UUID.class), rs.getString("german"), rs.getString("article"),
              rs.getString("translation_fr"), rs.getString("translation_ar"), rs.getString("translation_en"),
              rs.getString("cefr_level"), lessonId, view.stateOf(lessonId) == LessonState.LOCKED);
        },
        FOLD_FROM, FOLD_TO, FOLD_FROM, FOLD_TO, lessonIds, q, q, q, q, q, MAX_WORDS);
  }

  static String fold(String s) {
    if (s == null) return "";
    return Normalizer.normalize(s.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .replace("ß", "ss");
  }
}

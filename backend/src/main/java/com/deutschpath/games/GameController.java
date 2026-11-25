package com.deutschpath.games;

import com.deutschpath.ai.StudentLevels;
import com.deutschpath.billing.BillingService;
import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Word games (articles, memory, dictation, quiz, scrambled letters). They are played in the
 * browser; the server only hands out a word pool: the student's own words first (from completed
 * lessons), topped up with published words at or below their level. No AI, no cost per game.
 */
@RestController
@Validated
@RequestMapping("/api/games")
@Tag(name = "Games")
class GameController {
  static final int MAX = 80;

  private final JdbcTemplate jdbc;
  private final CurrentUser currentUser;
  private final StudentLevels levels;
  private final BillingService billing;

  GameController(JdbcTemplate jdbc, CurrentUser currentUser, StudentLevels levels, BillingService billing) {
    this.jdbc = jdbc;
    this.currentUser = currentUser;
    this.levels = levels;
    this.billing = billing;
  }

  record GameWord(
      UUID id,
      String german,
      String article,
      String plural,
      String partOfSpeech,
      String translationFr,
      String translationAr,
      String translationEn,
      String exampleDe,
      String cefrLevel,
      boolean mine) {}

  /** {@code kind=nouns} returns only words with an article (for the der/die/das game). */
  @GetMapping("/words")
  @Operation(summary = "A shuffled word pool for the games: my words first, then words up to my level")
  @Transactional(readOnly = true)
  List<GameWord> words(
      @RequestParam(defaultValue = "all") String kind, @RequestParam(defaultValue = "40") int limit) {
    UUID me = currentUser.id();
    billing.requireAccess(me);
    String cefr = levels.learner(me).cefr();
    int upTo = StudentLevels.CEFR.indexOf(cefr);
    // Very first words (A0 only) are few: always allow one level above so games stay varied.
    List<String> allowed = StudentLevels.CEFR.subList(0, Math.min(StudentLevels.CEFR.size(), Math.max(upTo, 1) + 1));
    boolean nouns = "nouns".equals(kind);
    return jdbc.query(
        """
        with mine as (select item_id from vocabulary_reviews where user_id = ?)
        select v.id, v.german, v.article, v.plural, v.part_of_speech, v.translation_fr, v.translation_ar,
               v.translation_en, v.example_de, v.cefr_level, (m.item_id is not null) as mine
        from vocabulary_items v
        join lessons l on l.id = v.lesson_id and l.status = 'PUBLISHED'
        left join mine m on m.item_id = v.id
        where (m.item_id is not null or v.cefr_level = any(?))
          and (not ? or v.article in ('der', 'die', 'das'))
          and length(v.german) <= 40
        order by (m.item_id is not null) desc, random()
        limit ?
        """,
        (rs, i) -> new GameWord(
            rs.getObject("id", UUID.class),
            rs.getString("german"),
            rs.getString("article"),
            rs.getString("plural"),
            rs.getString("part_of_speech"),
            rs.getString("translation_fr"),
            rs.getString("translation_ar"),
            rs.getString("translation_en"),
            rs.getString("example_de"),
            rs.getString("cefr_level"),
            rs.getBoolean("mine")),
        me,
        allowed.toArray(String[]::new),
        nouns,
        Math.max(4, Math.min(limit, MAX)));
  }
}

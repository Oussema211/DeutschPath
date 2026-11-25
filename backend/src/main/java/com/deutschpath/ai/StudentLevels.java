package com.deutschpath.ai;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.progress.ProgressQueries;
import com.deutschpath.user.ProfileDtos.ProfileResponse;
import com.deutschpath.user.ProfileService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** What the AI features need to know about a student: level, explanation language, skill scores. */
@Component
public class StudentLevels {
  public static final List<String> CEFR = List.of("A0", "A1", "A2", "B1", "B2", "C1");

  private final ProfileService profiles;
  private final CurriculumQueryService curriculum;
  private final ProgressQueries progress;

  StudentLevels(ProfileService profiles, CurriculumQueryService curriculum, ProgressQueries progress) {
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.progress = progress;
  }

  public record Learner(String cefr, String uiLocale, String derjaScript) {}

  @Transactional(readOnly = true)
  public Learner learner(UUID userId) {
    ProfileResponse p = profiles.get(userId);
    String cefr =
        curriculum
            .courseIfPublished(p.currentCourseId())
            .flatMap(c -> c.levels().stream().filter(l -> l.id().equals(p.currentLevelId())).findFirst())
            .map(l -> l.cefr())
            .orElse("A0");
    return new Learner(CEFR.contains(cefr) ? cefr : "A0", p.uiLocale(), p.derjaScript());
  }

  /** The student's score (0..1) for a skill, or -1 with fewer than 5 attempts (not enough signal). */
  @Transactional(readOnly = true)
  public double skillScore(UUID userId, Skill skill) {
    return progress.skills(userId).stream()
        .filter(s -> s.skill() == skill && s.attempts() >= 5)
        .mapToDouble(s -> s.score() / 100.0)
        .findFirst()
        .orElse(-1);
  }

  /**
   * Language the AI explains in: an explicit choice (fr, en, ar, de) wins, else the app language.
   * Returned as an instruction fragment for prompts.
   */
  public static String explanationLanguage(String requested, Learner learner) {
    String code = requested != null && List.of("fr", "en", "ar", "de").contains(requested) ? requested : learner.uiLocale();
    return switch (code) {
      case "en" -> "English";
      case "de" -> "simple German adapted to the student's level";
      case "ar" ->
          "Tunisian Arabic (Derja), written in "
              + ("LATIN".equals(learner.derjaScript()) ? "Latin letters (Arabizi, with digits like 3, 7, 9)" : "Arabic script")
              + ", not Modern Standard Arabic";
      default -> "French";
    };
  }

  public static String languageCode(String requested, Learner learner) {
    return requested != null && List.of("fr", "en", "ar", "de").contains(requested) ? requested : learner.uiLocale();
  }
}

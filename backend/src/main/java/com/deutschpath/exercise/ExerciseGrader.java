package com.deutschpath.exercise;

import com.deutschpath.common.error.ApiException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Deterministic grading for every exercise type. No LLM is involved except SHORT_ANSWER, which is
 * delegated to {@link AnswerEvaluator} and otherwise left PENDING_REVIEW.
 */
@Component
class ExerciseGrader {
  private final ObjectMapper mapper;
  private final AnswerEvaluator evaluator;

  ExerciseGrader(ObjectMapper mapper, AnswerEvaluator evaluator) {
    this.mapper = mapper;
    this.evaluator = evaluator;
  }

  /** Accepted student answer shapes; only the field relevant to the exercise type is read. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Payload(List<UUID> optionIds, List<String> blanks, String text, List<UUID> order, List<Pair> pairs) {}

  record Pair(UUID left, UUID right) {}

  record Grade(AnswerResult result, double score, String correctAnswer, String feedback) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record BlankConfig(List<Blank> blanks, Boolean caseSensitive) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Blank(List<String> accepted) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record TextConfig(List<String> accepted, Boolean caseSensitive, String sampleAnswer, String rubric) {}

  Grade grade(Exercise ex, Map<String, Object> rawAnswer, String cefrLevel) {
    return grade(ex, rawAnswer, cefrLevel, null);
  }

  /** @param userId the student (enables AI evaluation within their quota); null = deterministic only */
  Grade grade(Exercise ex, Map<String, Object> rawAnswer, String cefrLevel, UUID userId) {
    Payload answer;
    try {
      answer = mapper.convertValue(rawAnswer, Payload.class);
    } catch (IllegalArgumentException e) {
      throw invalid("The answer has an unexpected format.");
    }
    return switch (ex.type) {
      case MULTIPLE_CHOICE, TRUE_FALSE -> gradeChoice(ex, answer);
      case FILL_BLANK -> gradeBlanks(ex, answer);
      case SENTENCE_ORDER -> gradeOrder(ex, answer);
      case MATCHING -> gradeMatching(ex, answer);
      case TRANSLATION -> gradeTranslation(ex, answer, cefrLevel, userId);
      case SHORT_ANSWER -> gradeShortAnswer(ex, answer, cefrLevel, userId);
    };
  }

  private Grade gradeChoice(Exercise ex, Payload a) {
    if (a.optionIds() == null || a.optionIds().isEmpty()) throw invalid("Choose an answer.");
    Set<UUID> valid = ex.options.stream().map(o -> o.id).collect(Collectors.toSet());
    if (!valid.containsAll(a.optionIds())) throw invalid("Unknown option.");
    Set<UUID> correct = ex.options.stream().filter(o -> o.correct).map(o -> o.id).collect(Collectors.toSet());
    boolean ok = new HashSet<>(a.optionIds()).equals(correct);
    String expected =
        ex.options.stream().filter(o -> o.correct).map(ExerciseOption::localizedLabel).collect(Collectors.joining(" / "));
    return new Grade(ok ? AnswerResult.CORRECT : AnswerResult.INCORRECT, ok ? 1 : 0, expected, null);
  }

  private Grade gradeBlanks(Exercise ex, Payload a) {
    BlankConfig cfg = mapper.convertValue(ex.config, BlankConfig.class);
    List<Blank> blanks = cfg.blanks() == null ? List.of() : cfg.blanks();
    if (a.blanks() == null || a.blanks().size() != blanks.size()) {
      throw invalid("Fill in every blank.");
    }
    boolean cs = Boolean.TRUE.equals(cfg.caseSensitive());
    int correct = 0;
    for (int i = 0; i < blanks.size(); i++) {
      String given = normalize(a.blanks().get(i), cs);
      if (blanks.get(i).accepted().stream().anyMatch(acc -> normalize(acc, cs).equals(given))) correct++;
    }
    double score = blanks.isEmpty() ? 0 : (double) correct / blanks.size();
    String expected =
        blanks.stream().map(b -> b.accepted().get(0)).collect(Collectors.joining(", "));
    return new Grade(resultFor(score), score, expected, null);
  }

  private Grade gradeOrder(Exercise ex, Payload a) {
    List<UUID> expectedIds =
        ex.options.stream().sorted(Comparator.comparing(o -> o.position)).map(o -> o.id).toList();
    if (a.order() == null
        || a.order().size() != expectedIds.size()
        || !new HashSet<>(a.order()).equals(new HashSet<>(expectedIds))) {
      throw invalid("Use every word exactly once.");
    }
    boolean ok = a.order().equals(expectedIds);
    String expected =
        ex.options.stream()
            .sorted(Comparator.comparing(o -> o.position))
            .map(ExerciseOption::localizedLabel)
            .collect(Collectors.joining(" "));
    return new Grade(ok ? AnswerResult.CORRECT : AnswerResult.INCORRECT, ok ? 1 : 0, expected, null);
  }

  private Grade gradeMatching(Exercise ex, Payload a) {
    Map<UUID, ExerciseOption> byId = new HashMap<>();
    ex.options.forEach(o -> byId.put(o.id, o));
    List<ExerciseOption> lefts =
        ex.options.stream().filter(o -> "LEFT".equals(o.side)).sorted(Comparator.comparing(o -> o.position)).toList();
    if (a.pairs() == null || a.pairs().size() != lefts.size()) throw invalid("Match every item.");
    Set<UUID> seenLeft = new HashSet<>();
    Set<UUID> seenRight = new HashSet<>();
    int correct = 0;
    for (Pair p : a.pairs()) {
      ExerciseOption l = byId.get(p.left());
      ExerciseOption r = byId.get(p.right());
      if (l == null || r == null || !"LEFT".equals(l.side) || !"RIGHT".equals(r.side)
          || !seenLeft.add(l.id) || !seenRight.add(r.id)) {
        throw invalid("Invalid pairs.");
      }
      if (Objects.equals(l.matchKey, r.matchKey)) correct++;
    }
    double score = lefts.isEmpty() ? 0 : (double) correct / lefts.size();
    List<String> pairs = new ArrayList<>();
    for (ExerciseOption l : lefts) {
      ex.options.stream()
          .filter(o -> "RIGHT".equals(o.side) && Objects.equals(o.matchKey, l.matchKey))
          .findFirst()
          .ifPresent(r -> pairs.add(l.localizedLabel() + " → " + r.localizedLabel()));
    }
    return new Grade(resultFor(score), score, String.join(" ; ", pairs), null);
  }

  private Grade gradeTranslation(Exercise ex, Payload a, String cefrLevel, UUID userId) {
    if (a.text() == null || a.text().isBlank()) throw invalid("Write your translation.");
    TextConfig cfg = mapper.convertValue(ex.config, TextConfig.class);
    List<String> accepted = cfg.accepted() == null ? List.of() : cfg.accepted();
    boolean cs = Boolean.TRUE.equals(cfg.caseSensitive());
    String given = normalize(a.text(), cs);
    boolean ok = accepted.stream().anyMatch(acc -> normalize(acc, cs).equals(given));
    String expected = accepted.isEmpty() ? null : accepted.get(0);
    if (!ok && !accepted.isEmpty() && userId != null && a.text().length() <= 1000 && evaluator.available()) {
      // Not an exact match: the AI may accept an equivalent translation, judged ONLY against the key.
      var verdict =
          evaluator.evaluate(
              new AnswerEvaluator.Request(userId, ex.id, AnswerEvaluator.Kind.TRANSLATION, ex.prompt, null, null,
                  accepted, a.text(), cefrLevel));
      if (verdict.isPresent()) return fromVerdict(verdict.get(), expected);
    }
    return new Grade(ok ? AnswerResult.CORRECT : AnswerResult.INCORRECT, ok ? 1 : 0, expected, null);
  }

  private static Grade fromVerdict(AnswerEvaluator.Verdict v, String expected) {
    double score = Math.max(0, Math.min(1, v.score()));
    AnswerResult result = v.correct() ? AnswerResult.CORRECT : score > 0 ? AnswerResult.PARTIAL : AnswerResult.INCORRECT;
    return new Grade(result, v.correct() ? 1.0 : score, expected, v.feedback());
  }

  private Grade gradeShortAnswer(Exercise ex, Payload a, String cefrLevel, UUID userId) {
    if (a.text() == null || a.text().isBlank()) throw invalid("Write your answer.");
    if (a.text().length() > 1000) throw invalid("Your answer is too long (1000 characters max).");
    TextConfig cfg = mapper.convertValue(ex.config, TextConfig.class);
    String sample = cfg.sampleAnswer();
    List<String> accepted = cfg.accepted() == null ? List.of() : cfg.accepted();
    boolean hasKey = (cfg.rubric() != null && !cfg.rubric().isBlank()) || (sample != null && !sample.isBlank()) || !accepted.isEmpty();
    // Without a teacher-provided rubric, sample or accepted answers there is nothing to grade
    // against: the answer waits for a teacher instead of letting the AI invent criteria.
    if (hasKey && userId != null && evaluator.available()) {
      var verdict =
          evaluator.evaluate(
              new AnswerEvaluator.Request(userId, ex.id, AnswerEvaluator.Kind.SHORT_ANSWER, ex.prompt, cfg.rubric(),
                  sample, accepted, a.text(), cefrLevel));
      if (verdict.isPresent()) return fromVerdict(verdict.get(), sample);
    }
    return new Grade(AnswerResult.PENDING_REVIEW, 0, sample, null);
  }

  private static AnswerResult resultFor(double score) {
    if (score >= 0.999) return AnswerResult.CORRECT;
    return score > 0 ? AnswerResult.PARTIAL : AnswerResult.INCORRECT;
  }

  /**
   * NFC, unify apostrophes/quotes, collapse whitespace, drop surrounding quotes and final
   * punctuation; lowercase unless case-sensitive.
   */
  static String normalize(String s, boolean caseSensitive) {
    if (s == null) return "";
    String n = Normalizer.normalize(s, Normalizer.Form.NFC)
        .replace('’', '\'')
        .replace('‘', '\'')
        .replaceAll("[“”„«»\"]", "")
        .replaceAll("\\s+", " ")
        .trim()
        .replaceAll("\\s*[.!?]+$", "")
        .trim();
    return caseSensitive ? n : n.toLowerCase(Locale.GERMAN);
  }

  private static ApiException invalid(String message) {
    return ApiException.badRequest("INVALID_ANSWER", message);
  }
}

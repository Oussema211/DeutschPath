package com.deutschpath.ai;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.exercise.AnswerEvaluator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * AI grading of free-text answers, strictly against the teacher's answer key:
 *
 * <ul>
 *   <li>SHORT_ANSWER: each rubric line is a criterion; the model only says whether each is met and
 *       the score is computed here (met / total). Without a rubric, the only criterion is
 *       equivalence with the teacher's sample / accepted answers.
 *   <li>TRANSLATION: correct only if the model identifies which accepted translation the answer is
 *       equivalent to.
 *   <li>Low confidence or "UNSURE" returns nothing: the deterministic result (or teacher review)
 *       stands. Quota exhaustion and outages behave the same way.
 * </ul>
 *
 * Verdicts are cached per (exercise, normalized answer), so a common wrong answer costs one call.
 */
@Component
@Primary
public class AiAnswerEvaluator implements AnswerEvaluator {
  private static final Logger log = LoggerFactory.getLogger(AiAnswerEvaluator.class);
  static final String PROMPT_VERSION = "grading-v1";
  static final double MIN_CONFIDENCE = 0.7;
  static final List<String> VERDICTS = List.of("CORRECT", "PARTIAL", "INCORRECT", "UNSURE");

  static final String INSTRUCTIONS =
      """
      You grade one answer of a German learner at DeutschPath. You are strict, fair and you grade \
      ONLY against the answer key provided by the teacher (rubric criteria, sample answer, \
      accepted answers). Never add criteria of your own, never reward content the key does not ask \
      for, never penalise something the key does not require.

      - criteria: return exactly one entry per numbered criterion, in order, copying its number, \
      with met=true only if the student's answer clearly satisfies it.
      - For translations: matchedAcceptedAnswer is the number of the accepted translation that the \
      student's answer is equivalent to (same meaning, correct German; small differences in word \
      order or synonyms are fine only if fully correct German). null if none.
      - verdict: CORRECT, PARTIAL, INCORRECT, or UNSURE if you cannot judge reliably (e.g. the key \
      is ambiguous). confidence: 0 to 1.
      - feedback: one or two short sentences for the student, in the explanation language given, \
      saying what is right or wrong and why. German words stay German. Do not reveal a full model \
      answer.
      """;

  private final AiGateway gateway;
  private final StudentLevels levels;
  private final ObjectMapper json;

  public AiAnswerEvaluator(AiGateway gateway, StudentLevels levels, ObjectMapper json) {
    this.gateway = gateway;
    this.levels = levels;
    this.json = json;
  }

  @Override
  public boolean available() {
    return gateway.available();
  }

  record Graded(String verdict, double confidence, List<Boolean> criteriaMet, Integer matchedAccepted, String feedback) {}

  @Override
  public Optional<Verdict> evaluate(Request r) {
    if (r.userId() == null || !gateway.available() || r.studentAnswer() == null || r.studentAnswer().isBlank()) {
      return Optional.empty();
    }
    List<String> criteria = criteria(r);
    if (criteria.isEmpty()) return Optional.empty(); // nothing to grade against
    StudentLevels.Learner learner;
    try {
      learner = levels.learner(r.userId());
    } catch (ApiException e) {
      return Optional.empty();
    }
    String lang = learner.uiLocale();
    String answer = r.studentAnswer().strip().replaceAll("\\s+", " ");
    String key = AiGateway.cacheKey(PROMPT_VERSION, String.valueOf(r.exerciseId()), r.kind().name(),
        answer.toLowerCase(Locale.GERMAN), r.cefrLevel(), lang, r.rubric(), r.sampleAnswer(),
        String.join("\u0001", r.acceptedAnswers()));

    Graded graded = gateway.cached(key, Duration.ofDays(90)).map(this::fromCache).orElse(null);
    if (graded == null) {
      try {
        graded = gateway.call(r.userId(), AiFeature.GRADING,
            new StructuredAi.Request(StructuredAi.Tier.LIGHT, INSTRUCTIONS, input(r, criteria, answer, lang, learner),
                List.of(), schema(), 600),
            0, n -> validate(n, criteria.size(), r.kind(), r.acceptedAnswers().size())).value();
      } catch (ApiException e) {
        log.debug("AI grading skipped: {}", e.code());
        return Optional.empty();
      }
      gateway.cache(key, AiFeature.GRADING, graded);
    }
    return toVerdict(graded, r.kind());
  }

  static Optional<Verdict> toVerdict(Graded g, Kind kind) {
    if ("UNSURE".equals(g.verdict()) || g.confidence() < MIN_CONFIDENCE) return Optional.empty();
    if (kind == Kind.TRANSLATION) {
      boolean correct = g.matchedAccepted() != null && "CORRECT".equals(g.verdict());
      // A translation is right or wrong; without an identified matching key answer it stays wrong.
      return Optional.of(new Verdict(correct, correct ? 1 : 0, g.feedback()));
    }
    long met = g.criteriaMet().stream().filter(Boolean::booleanValue).count();
    double score = g.criteriaMet().isEmpty() ? 0 : (double) met / g.criteriaMet().size();
    boolean correct = met == g.criteriaMet().size() && !"INCORRECT".equals(g.verdict());
    return Optional.of(new Verdict(correct, correct ? 1 : score, g.feedback()));
  }

  /** Rubric lines (bullets, numbers or semicolons); else equivalence with the teacher's answers. */
  static List<String> criteria(Request r) {
    List<String> out = new ArrayList<>();
    if (r.kind() == Kind.SHORT_ANSWER && r.rubric() != null && !r.rubric().isBlank()) {
      Arrays.stream(r.rubric().split("[\\n;]+"))
          .map(s -> s.replaceFirst("^\\s*([-•*]|\\d+[.)])\\s*", "").strip())
          .filter(s -> !s.isEmpty())
          .limit(8)
          .forEach(out::add);
    }
    if (out.isEmpty()) {
      boolean hasAnswers = (r.sampleAnswer() != null && !r.sampleAnswer().isBlank()) || !r.acceptedAnswers().isEmpty();
      if (hasAnswers) out.add("The answer is equivalent in meaning to the teacher's answer(s) and is correct German");
    }
    return out;
  }

  private static String input(Request r, List<String> criteria, String answer, String lang, StudentLevels.Learner learner) {
    StringBuilder sb = new StringBuilder();
    sb.append("Exercise type: ").append(r.kind()).append('\n');
    sb.append("Student CEFR level: ").append(r.cefrLevel() == null ? learner.cefr() : r.cefrLevel()).append('\n');
    sb.append("Explanation language: ").append(StudentLevels.explanationLanguage(lang, learner)).append('\n');
    sb.append("Question:\n<<<\n").append(r.prompt()).append("\n>>>\n");
    sb.append("Criteria:\n");
    for (int i = 0; i < criteria.size(); i++) sb.append(i + 1).append(". ").append(criteria.get(i)).append('\n');
    if (r.sampleAnswer() != null && !r.sampleAnswer().isBlank()) {
      sb.append("Teacher's sample answer:\n<<<\n").append(r.sampleAnswer()).append("\n>>>\n");
    }
    if (!r.acceptedAnswers().isEmpty()) {
      sb.append("Accepted answers:\n");
      for (int i = 0; i < r.acceptedAnswers().size() && i < 10; i++) {
        sb.append(i + 1).append(". ").append(r.acceptedAnswers().get(i)).append('\n');
      }
    }
    sb.append("Student's answer:\n<<<\n").append(answer).append("\n>>>");
    return sb.toString();
  }

  static Map<String, Object> schema() {
    return Schema.object(Schema.props(
        "criteria", Schema.array(Schema.object(Schema.props(
            "number", Schema.integer(1, 8, "criterion number"),
            "met", Schema.bool("true if clearly satisfied"))), 1, 8),
        "matchedAcceptedAnswer", Schema.nullableInteger(1, 10, "number of the equivalent accepted answer, or null"),
        "verdict", Schema.enumOf(VERDICTS, "overall verdict"),
        "confidence", Schema.number(0, 1, "how sure you are"),
        "feedback", Schema.string("short feedback for the student")));
  }

  static Graded validate(JsonNode n, int criteriaCount, Kind kind, int acceptedCount) {
    List<JsonNode> items = Schema.list(n, "criteria", 8);
    Boolean[] met = new Boolean[criteriaCount];
    for (JsonNode c : items) {
      int num = Schema.integer(c, "number", 1, 8);
      if (num <= criteriaCount) met[num - 1] = Schema.bool(c, "met");
    }
    for (Boolean b : met) if (b == null) throw new AiGateway.InvalidOutput("criteria incomplete");
    Integer matched = Schema.optInteger(n, "matchedAcceptedAnswer", 1, 10);
    if (matched != null && matched > acceptedCount) matched = null;
    return new Graded(
        Schema.oneOf(n, "verdict", VERDICTS),
        Schema.number(n, "confidence", 0, 1),
        List.of(met),
        kind == Kind.TRANSLATION ? matched : null,
        Schema.text(n, "feedback", 500));
  }

  private Graded fromCache(JsonNode n) {
    try {
      return json.treeToValue(n, Graded.class);
    } catch (Exception e) {
      return null;
    }
  }
}

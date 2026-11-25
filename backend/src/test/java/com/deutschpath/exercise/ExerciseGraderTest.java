package com.deutschpath.exercise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.error.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExerciseGraderTest {
  final ObjectMapper mapper = new ObjectMapper();

  final AnswerEvaluator none = new AnswerEvaluator() {
    public Optional<Verdict> evaluate(Request r) { return Optional.empty(); }
    public boolean available() { return false; }
  };

  final ExerciseGrader grader = new ExerciseGrader(mapper, none);

  /** Records what the grader asks the AI and answers with a fixed verdict. */
  static final class FakeEvaluator implements AnswerEvaluator {
    final java.util.List<Request> seen = new java.util.ArrayList<>();
    java.util.Optional<Verdict> verdict = java.util.Optional.empty();

    public java.util.Optional<Verdict> evaluate(Request r) {
      seen.add(r);
      return verdict;
    }

    public boolean available() {
      return true;
    }
  }

  Exercise textExercise(ExerciseType type, Map<String, Object> config) {
    Exercise e = new Exercise(type, "Traduis : Je viens de Tunisie.", com.deutschpath.common.domain.Skill.WRITING, (short) 1);
    e.id = UUID.randomUUID();
    e.config = new java.util.HashMap<>(config);
    return e;
  }

  @org.junit.jupiter.api.Test
  void translationFallsBackToAiOnlyOnMismatchAndOnlyAgainstTheKey() {
    FakeEvaluator ai = new FakeEvaluator();
    ExerciseGrader g = new ExerciseGrader(mapper, ai);
    Exercise e = textExercise(ExerciseType.TRANSLATION, Map.of("accepted", List.of("Ich komme aus Tunesien.")));
    UUID user = UUID.randomUUID();

    assertThat(g.grade(e, Map.of("text", "ich komme aus tunesien"), "A1", user).result()).isEqualTo(AnswerResult.CORRECT);
    assertThat(ai.seen).isEmpty(); // exact match: no AI call

    ai.verdict = java.util.Optional.of(new AnswerEvaluator.Verdict(true, 1, "Équivalent."));
    var graded = g.grade(e, Map.of("text", "Aus Tunesien komme ich."), "A1", user);
    assertThat(graded.result()).isEqualTo(AnswerResult.CORRECT);
    assertThat(graded.feedback()).isEqualTo("Équivalent.");
    assertThat(ai.seen.get(0).acceptedAnswers()).containsExactly("Ich komme aus Tunesien.");
    assertThat(ai.seen.get(0).kind()).isEqualTo(AnswerEvaluator.Kind.TRANSLATION);

    // No student id (e.g. legacy callers) → deterministic only.
    assertThat(g.grade(e, Map.of("text", "Aus Tunesien komme ich."), "A1").result()).isEqualTo(AnswerResult.INCORRECT);
  }

  @org.junit.jupiter.api.Test
  void shortAnswerWithoutAnyKeyWaitsForATeacher() {
    FakeEvaluator ai = new FakeEvaluator();
    ai.verdict = java.util.Optional.of(new AnswerEvaluator.Verdict(true, 1, "x"));
    ExerciseGrader g = new ExerciseGrader(mapper, ai);
    Exercise noKey = textExercise(ExerciseType.SHORT_ANSWER, Map.of());
    assertThat(g.grade(noKey, Map.of("text", "Ich wohne in Tunis."), "A1", UUID.randomUUID()).result())
        .isEqualTo(AnswerResult.PENDING_REVIEW);
    assertThat(ai.seen).isEmpty();

    Exercise withRubric = textExercise(ExerciseType.SHORT_ANSWER, Map.of("rubric", "Phrase complète", "sampleAnswer", "Ich wohne in Tunis."));
    ai.verdict = java.util.Optional.of(new AnswerEvaluator.Verdict(false, 0.5, "Il manque la préposition."));
    var graded = g.grade(withRubric, Map.of("text", "Ich wohne Tunis."), "A1", UUID.randomUUID());
    assertThat(graded.result()).isEqualTo(AnswerResult.PARTIAL);
    assertThat(graded.score()).isEqualTo(0.5);
  }

  static Exercise exercise(ExerciseType type) {
    Exercise e = new Exercise(type, "prompt", Skill.GRAMMAR, (short) 1);
    e.id = UUID.randomUUID();
    return e;
  }

  static ExerciseOption option(Exercise e, String label, boolean correct, int pos, String side, String key) {
    ExerciseOption o = new ExerciseOption(e, label, correct, (short) pos, side, key);
    o.id = UUID.randomUUID();
    e.options.add(o);
    return o;
  }

  @Test
  void multipleChoiceIsCorrectOnlyForTheExactCorrectSet() {
    Exercise e = exercise(ExerciseType.MULTIPLE_CHOICE);
    ExerciseOption ok = option(e, "Guten Morgen", true, 1, null, null);
    ExerciseOption ko = option(e, "Gute Nacht", false, 2, null, null);

    assertThat(grader.grade(e, Map.of("optionIds", List.of(ok.id.toString())), "A0").result()).isEqualTo(AnswerResult.CORRECT);
    var wrong = grader.grade(e, Map.of("optionIds", List.of(ko.id.toString())), "A0");
    assertThat(wrong.result()).isEqualTo(AnswerResult.INCORRECT);
    assertThat(wrong.correctAnswer()).isEqualTo("Guten Morgen");
    assertThat(grader.grade(e, Map.of("optionIds", List.of(ok.id.toString(), ko.id.toString())), "A0").result())
        .isEqualTo(AnswerResult.INCORRECT);
  }

  @Test
  void unknownOptionIsRejectedNotGraded() {
    Exercise e = exercise(ExerciseType.TRUE_FALSE);
    option(e, "Vrai", true, 1, null, null);
    assertThatThrownBy(() -> grader.grade(e, Map.of("optionIds", List.of(UUID.randomUUID().toString())), "A0"))
        .isInstanceOf(ApiException.class).extracting("code").isEqualTo("INVALID_ANSWER");
  }

  @Test
  void fillBlankNormalizesCaseWhitespaceAndPunctuationAndGivesPartialCredit() {
    Exercise e = exercise(ExerciseType.FILL_BLANK);
    e.config = Map.of("blanks", List.of(Map.of("accepted", List.of("Tag")), Map.of("accepted", List.of("heiße", "heisse"))),
        "caseSensitive", false);
    assertThat(grader.grade(e, Map.of("blanks", List.of("  tag. ", "HEISSE")), "A0").result()).isEqualTo(AnswerResult.CORRECT);
    var partial = grader.grade(e, Map.of("blanks", List.of("Tag", "bin")), "A0");
    assertThat(partial.result()).isEqualTo(AnswerResult.PARTIAL);
    assertThat(partial.score()).isEqualTo(0.5);
    assertThatThrownBy(() -> grader.grade(e, Map.of("blanks", List.of("Tag")), "A0")).isInstanceOf(ApiException.class);
  }

  @Test
  void caseSensitiveBlankRequiresCapitalizedNoun() {
    Exercise e = exercise(ExerciseType.FILL_BLANK);
    e.config = Map.of("blanks", List.of(Map.of("accepted", List.of("Tisch"))), "caseSensitive", true);
    assertThat(grader.grade(e, Map.of("blanks", List.of("tisch")), "A1").result()).isEqualTo(AnswerResult.INCORRECT);
  }

  @Test
  void sentenceOrderMustMatchExactlyAndUseEveryWord() {
    Exercise e = exercise(ExerciseType.SENTENCE_ORDER);
    var w1 = option(e, "Heute", false, 1, null, null);
    var w2 = option(e, "lerne", false, 2, null, null);
    var w3 = option(e, "ich", false, 3, null, null);
    assertThat(grader.grade(e, Map.of("order", List.of(w1.id.toString(), w2.id.toString(), w3.id.toString())), "A1").result())
        .isEqualTo(AnswerResult.CORRECT);
    var wrong = grader.grade(e, Map.of("order", List.of(w1.id.toString(), w3.id.toString(), w2.id.toString())), "A1");
    assertThat(wrong.result()).isEqualTo(AnswerResult.INCORRECT);
    assertThat(wrong.correctAnswer()).isEqualTo("Heute lerne ich");
    assertThatThrownBy(() -> grader.grade(e, Map.of("order", List.of(w1.id.toString(), w1.id.toString(), w2.id.toString())), "A1"))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void matchingScoresEachPairAndRejectsReusedItems() {
    Exercise e = exercise(ExerciseType.MATCHING);
    var l1 = option(e, "Tisch", false, 1, "LEFT", "a");
    var l2 = option(e, "Buch", false, 2, "LEFT", "b");
    var r1 = option(e, "der", false, 1, "RIGHT", "a");
    var r2 = option(e, "das", false, 2, "RIGHT", "b");
    var all = grader.grade(e, Map.of("pairs", List.of(
        Map.of("left", l1.id.toString(), "right", r1.id.toString()),
        Map.of("left", l2.id.toString(), "right", r2.id.toString()))), "A1");
    assertThat(all.result()).isEqualTo(AnswerResult.CORRECT);
    var none = grader.grade(e, Map.of("pairs", List.of(
        Map.of("left", l1.id.toString(), "right", r2.id.toString()),
        Map.of("left", l2.id.toString(), "right", r1.id.toString()))), "A1");
    assertThat(none.result()).isEqualTo(AnswerResult.INCORRECT);
    assertThatThrownBy(() -> grader.grade(e, Map.of("pairs", List.of(
        Map.of("left", l1.id.toString(), "right", r1.id.toString()),
        Map.of("left", l2.id.toString(), "right", r1.id.toString()))), "A1")).isInstanceOf(ApiException.class);
  }

  @Test
  void translationAcceptsListedVariantsOnly() {
    Exercise e = exercise(ExerciseType.TRANSLATION);
    e.config = Map.of("accepted", List.of("Ich komme aus Tunesien."));
    assertThat(grader.grade(e, Map.of("text", "ich komme aus tunesien"), "A0").result()).isEqualTo(AnswerResult.CORRECT);
    assertThat(grader.grade(e, Map.of("text", "Ich bin aus Tunesien"), "A0").result()).isEqualTo(AnswerResult.INCORRECT);
  }

  @Test
  void shortAnswerStaysPendingWithoutEvaluatorAndIsNeverCountedCorrect() {
    Exercise e = exercise(ExerciseType.SHORT_ANSWER);
    e.config = Map.of("sampleAnswer", "Ich wohne in Tunis.");
    var g = grader.grade(e, Map.of("text", "Ich wohne in Sfax."), "A1");
    assertThat(g.result()).isEqualTo(AnswerResult.PENDING_REVIEW);
    assertThat(g.score()).isZero();
  }

  @Test
  void malformedPayloadIsRejected() {
    Exercise e = exercise(ExerciseType.MULTIPLE_CHOICE);
    assertThatThrownBy(() -> grader.grade(e, Map.of("optionIds", "not-a-list"), "A0")).isInstanceOf(ApiException.class);
  }

  @Test
  void normalizeHandlesTypographicQuotesAndApostrophes() {
    assertThat(ExerciseGrader.normalize("«  Wie   heißt du ? »", false)).isEqualTo("wie heißt du");
    assertThat(ExerciseGrader.normalize("It’s", false)).isEqualTo("it's");
  }
}

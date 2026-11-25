package com.deutschpath.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.exercise.AnswerEvaluator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Validation and scoring rules applied to model output (pure functions, no provider). */
class AiValidationTest {
  static final ObjectMapper JSON = new ObjectMapper();

  static JsonNode j(String s) {
    try {
      return JSON.readTree(s.replace('\'', '"'));
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
  }

  @Nested
  class Writing {
    static final String TEXT = "Ich habe gestern in Kino gegangen. Es war schön.";

    String feedback(String errors, String scores) {
      return """
          {'isGerman':true,'overallComment':'Gut!','correctedText':'Ich bin gestern ins Kino gegangen. Es war schön.',
           'improvedVersion':'Gestern bin ich ins Kino gegangen.','scores':%s,'errors':%s,
           'suggestions':['Perfekt mit sein wiederholen'],'estimatedLevel':'A2'}""".formatted(scores, errors);
    }

    @Test
    void hallucinatedCorrectionsAreDroppedAndUnknownTagsCleared() {
      var f = WritingCoach.validate(j(feedback(
          "[{'original':'habe','correction':'bin','category':'GRAMMAR','errorTag':'tense_perfekt','explanation':'gehen → sein'},"
              + "{'original':'in Kino','correction':'ins Kino','category':'GRAMMAR','errorTag':'invented_tag','explanation':'in + das'},"
              + "{'original':'Wir fahren','correction':'Wir fuhren','category':'GRAMMAR','errorTag':'none','explanation':'not in text'}]",
          "{'grammar':3,'vocabulary':4,'spelling':5,'structure':4,'taskCompletion':null}")), TEXT, false);
      assertThat(f.errors()).extracting(WritingCoach.Correction::original).containsExactly("habe", "in Kino");
      assertThat(f.errors().get(0).errorTag()).isEqualTo("tense_perfekt");
      assertThat(f.errors().get(1).errorTag()).isNull();
      assertThat(WritingCoach.overallScore(f)).isEqualTo(80); // 16 / 20
    }

    @Test
    void taskCompletionCountsOnlyWhenATaskWasGiven() {
      String scores = "{'grammar':5,'vocabulary':5,'spelling':5,'structure':5,'taskCompletion':0}";
      assertThat(WritingCoach.overallScore(WritingCoach.validate(j(feedback("[]", scores)), TEXT, true))).isEqualTo(80);
      assertThat(WritingCoach.overallScore(WritingCoach.validate(j(feedback("[]", scores)), TEXT, false))).isEqualTo(100);
    }

    @Test
    void outOfRangeScoresAreRejected() {
      assertThatThrownBy(() -> WritingCoach.validate(j(feedback("[]",
          "{'grammar':9,'vocabulary':4,'spelling':5,'structure':4,'taskCompletion':null}")), TEXT, false))
          .isInstanceOf(AiGateway.InvalidOutput.class);
    }

    @Test
    void notGermanScoresZero() {
      var f = WritingCoach.validate(j("""
          {'isGerman':false,'overallComment':'Écris en allemand.','correctedText':'','improvedVersion':'',
           'scores':{'grammar':0,'vocabulary':0,'spelling':0,'structure':0,'taskCompletion':null},
           'errors':[],'suggestions':[],'estimatedLevel':'A0'}"""), "bonjour tout le monde", false);
      assertThat(WritingCoach.overallScore(f)).isZero();
    }
  }

  @Nested
  class Grading {
    AnswerEvaluator.Request shortAnswer(String rubric, String sample) {
      return new AnswerEvaluator.Request(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(),
          AnswerEvaluator.Kind.SHORT_ANSWER, "q", rubric, sample, List.of(), "Ich wohne in Tunis.", "A1");
    }

    @Test
    void rubricLinesBecomeCriteria() {
      assertThat(AiAnswerEvaluator.criteria(shortAnswer("- Phrase complète\n- verbe conjugué; préposition in", null)))
          .containsExactly("Phrase complète", "verbe conjugué", "préposition in");
    }

    @Test
    void withoutAnyKeyThereIsNothingToGradeAgainst() {
      assertThat(AiAnswerEvaluator.criteria(shortAnswer(null, null))).isEmpty();
      assertThat(AiAnswerEvaluator.criteria(shortAnswer(" ", "Ich wohne in Tunis."))).hasSize(1);
    }

    @Test
    void scoreIsComputedFromCriteriaNotFromTheModel() {
      var g = new AiAnswerEvaluator.Graded("PARTIAL", 0.9, List.of(true, false, true, true), null, "fb");
      var v = AiAnswerEvaluator.toVerdict(g, AnswerEvaluator.Kind.SHORT_ANSWER).orElseThrow();
      assertThat(v.correct()).isFalse();
      assertThat(v.score()).isEqualTo(0.75);
      var all = new AiAnswerEvaluator.Graded("CORRECT", 0.9, List.of(true, true), null, "fb");
      assertThat(AiAnswerEvaluator.toVerdict(all, AnswerEvaluator.Kind.SHORT_ANSWER).orElseThrow().correct()).isTrue();
    }

    @Test
    void unsureOrLowConfidenceGivesNoVerdict() {
      assertThat(AiAnswerEvaluator.toVerdict(new AiAnswerEvaluator.Graded("UNSURE", 0.95, List.of(true), null, ""),
          AnswerEvaluator.Kind.SHORT_ANSWER)).isEmpty();
      assertThat(AiAnswerEvaluator.toVerdict(new AiAnswerEvaluator.Graded("CORRECT", 0.5, List.of(true), null, ""),
          AnswerEvaluator.Kind.SHORT_ANSWER)).isEmpty();
    }

    @Test
    void translationNeedsAnIdentifiedAcceptedAnswer() {
      assertThat(AiAnswerEvaluator.toVerdict(new AiAnswerEvaluator.Graded("CORRECT", 0.9, List.of(true), null, ""),
          AnswerEvaluator.Kind.TRANSLATION).orElseThrow().correct()).isFalse();
      assertThat(AiAnswerEvaluator.toVerdict(new AiAnswerEvaluator.Graded("CORRECT", 0.9, List.of(true), 1, ""),
          AnswerEvaluator.Kind.TRANSLATION).orElseThrow().correct()).isTrue();
    }

    @Test
    void incompleteCriteriaAreInvalid() {
      assertThatThrownBy(() -> AiAnswerEvaluator.validate(j(
          "{'criteria':[{'number':1,'met':true}],'matchedAcceptedAnswer':null,'verdict':'CORRECT','confidence':0.9,'feedback':'x'}"),
          2, AnswerEvaluator.Kind.SHORT_ANSWER, 0)).isInstanceOf(AiGateway.InvalidOutput.class);
      var g = AiAnswerEvaluator.validate(j(
          "{'criteria':[{'number':1,'met':true}],'matchedAcceptedAnswer':7,'verdict':'CORRECT','confidence':0.9,'feedback':'x'}"),
          1, AnswerEvaluator.Kind.TRANSLATION, 1);
      assertThat(g.matchedAccepted()).isNull(); // out of range of the key → ignored
    }
  }

  @Nested
  class Practice {
    @Test
    void malformedItemsAreDroppedAndTooFewIsInvalid() {
      String good = "{'type':'MULTIPLE_CHOICE','question':'Ich ___ Lehrer.','options':['bin','bist','ist','sind'],'answerIndex':0,"
          + "'accepted':[],'answer':null,'explanation':'ich → bin','errorTag':'verb_conjugation','guidance':null,'minWords':null,'maxWords':null}";
      String gap = "{'type':'FILL_BLANK','question':'Wir ____ Deutsch.','options':[],'answerIndex':null,'accepted':['lernen'],"
          + "'answer':null,'explanation':'wir → -en','errorTag':'verb_conjugation','guidance':null,'minWords':null,'maxWords':null}";
      String noGap = gap.replace("Wir ____ Deutsch.", "Wir lernen Deutsch.");
      String dupOptions = good.replace("'bin','bist','ist','sind'", "'bin','bin','ist'");
      String badIndex = good.replace("'answerIndex':0", "'answerIndex':3").replace(",'sind'", "");
      String wrongType = "{'type':'TRUE_FALSE','question':'x','options':[],'answerIndex':null,'accepted':[],'answer':true,"
          + "'explanation':'y','errorTag':'none','guidance':null,'minWords':null,'maxWords':null}";
      String set = "{'title':'Präsens','passage':null,'items':[%s,%s,%s,%s,%s,%s,%s,%s]}"
          .formatted(good, gap, noGap, dupOptions, badIndex, wrongType, good, gap);
      var c = PracticeGenerator.validate(j(set), Skill.GRAMMAR);
      assertThat(c.items()).hasSize(4);
      assertThat(c.items().get(1).question()).isEqualTo("Wir ___ Deutsch.");
      assertThat(c.passage()).isNull();

      assertThatThrownBy(() -> PracticeGenerator.validate(j("{'title':'x','passage':null,'items':[%s]}".formatted(good)), Skill.GRAMMAR))
          .isInstanceOf(AiGateway.InvalidOutput.class);
    }

    @Test
    void readingRequiresAPassage() {
      assertThatThrownBy(() -> PracticeGenerator.validate(j("{'title':'x','passage':'kurz','items':[]}"), Skill.READING))
          .isInstanceOf(AiGateway.InvalidOutput.class);
    }

    @Test
    void difficultyFollowsTheSkillScore() {
      assertThat(PracticeGenerator.difficulty(-1, "A1")).isEqualTo(2);
      assertThat(PracticeGenerator.difficulty(0.3, "A2")).isEqualTo(1);
      assertThat(PracticeGenerator.difficulty(0.7, "A2")).isEqualTo(2);
      assertThat(PracticeGenerator.difficulty(0.9, "B1")).isEqualTo(3);
      assertThat(PracticeGenerator.difficulty(0.9, "A0")).isEqualTo(1);
      assertThat(PracticeGenerator.contentLevel("A0")).isEqualTo("A1");
      assertThat(PracticeGenerator.contentLevel("C1")).isEqualTo("B2");
    }
  }

  @Nested
  class Speaking {
    String feedback(String quality) {
      return """
          {'audioQuality':'%s','transcript':'Ich heise Sami','pronunciation':{'score':3,'issues':[
             {'word':'heiße','problem':'ß als z','tip':'scharfes s','errorTag':'pronunciation_consonants'}]},
           'fluency':{'score':4,'comment':'flüssig'},'grammar':{'score':null,'errors':[]},
           'taskCompletion':5,'overallComment':'Gut','nextStep':'Üben'}""".formatted(quality);
    }

    @Test
    void readTasksIgnoreTaskCompletionAndScoreFromAvailableParts() {
      var f = SpeakingCoach.validate(j(feedback("GOOD")), true, 4.2);
      assertThat(f.taskCompletion()).isNull();
      assertThat(f.score()).isEqualTo(70); // (3 + 4) / 10
      assertThat(f.pronunciationIssues()).hasSize(1);
      assertThat(f.aiEstimate()).isTrue();
    }

    @Test
    void unusableAudioGetsNoScores() {
      var f = SpeakingCoach.validate(j(feedback("NOISY")), false, 3);
      assertThat(f.score()).isNull();
      assertThat(f.pronunciationScore()).isNull();
      assertThat(f.pronunciationIssues()).isEmpty();
    }
  }

  @Nested
  class Placement {
    PlacementService.State run(boolean... answers) {
      PlacementService.State st = new PlacementService.State();
      for (boolean a : answers) {
        st.answers.add(new PlacementService.Answered("x", PlacementService.LEVELS.get(st.levelIdx), "GRAMMAR", a, false));
        PlacementService.advance(st, a);
        if (!"QUESTIONS".equals(st.stage)) break;
      }
      return st;
    }

    @Test
    void failingTheFirstBlockIsA0() {
      var st = run(false, true, false, false);
      assertThat(st.stage).isEqualTo("WRITING");
      assertThat(PlacementService.overall(st)).isEqualTo("A0");
    }

    @Test
    void borderlineBlocksAskTwoMore() {
      var st = run(true, true, false, false);
      assertThat(st.stage).isEqualTo("QUESTIONS");
      run(true, true, false, false, true, true); // 4/6 → pass A1
      var passed = run(true, true, false, false, true, true, false, false, false, false);
      assertThat(PlacementService.overall(passed)).isEqualTo("A1");
    }

    @Test
    void allCorrectReachesB2InSixteenQuestions() {
      boolean[] all = new boolean[24];
      java.util.Arrays.fill(all, true);
      var st = run(all);
      assertThat(PlacementService.overall(st)).isEqualTo("B2");
      assertThat(st.answers).hasSize(16);
    }

    @Test
    void skillLevelsClimbWhileHalfIsRight() {
      var levels = PlacementService.skillLevels(List.of(
          new PlacementService.Answered("1", "A1", "READING", true, false),
          new PlacementService.Answered("2", "A2", "READING", false, false),
          new PlacementService.Answered("3", "A2", "READING", true, false),
          new PlacementService.Answered("4", "B1", "READING", false, false),
          new PlacementService.Answered("5", "A1", "LISTENING", false, true)));
      assertThat(levels).containsEntry("READING", "A2").containsEntry("LISTENING", "A0").doesNotContainKey("GRAMMAR");
    }
  }

  @Nested
  class Wav {
    static byte[] wav(int rate, int channels, int bits, int format, int seconds) {
      int data = rate * channels * (bits / 8) * seconds;
      ByteBuffer b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
      b.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes());
      b.put("fmt ".getBytes()).putInt(16).putShort((short) format).putShort((short) channels).putInt(rate)
          .putInt(rate * channels * bits / 8).putShort((short) (channels * bits / 8)).putShort((short) bits);
      b.put("data".getBytes()).putInt(data);
      return b.array();
    }

    @Test
    void durationComesFromTheHeader() {
      WavAudio w = WavAudio.parse(wav(16000, 1, 16, 1, 3));
      assertThat(w.seconds()).isEqualTo(3.0);
      assertThat(w.sampleRate()).isEqualTo(16000);
    }

    @Test
    void nonPcmOrGarbageIsRejected() {
      assertThatThrownBy(() -> WavAudio.parse(wav(16000, 1, 16, 3, 1))).isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> WavAudio.parse(wav(16000, 1, 8, 1, 1))).isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> WavAudio.parse("not audio at all, definitely not RIFF data....".getBytes()))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}

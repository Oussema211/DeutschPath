package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.dashboard.ErrorTagLabels;
import com.deutschpath.progress.LearningRecorder;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Speaking feedback from a real recording. The audio (16-bit PCM WAV) is sent inline to the
 * provider's audio understanding and is never stored; only the learning signal is kept.
 *
 * <p>Honesty rules: pronunciation is judged only from the audio. If the recording is unusable
 * (noise, silence, not German) no scores are given. The result is labelled as an AI estimate,
 * not a certified pronunciation test. "Read aloud" tasks give the model the target text, which
 * makes pronunciation feedback much more reliable than free speech.
 */
@Service
public class SpeakingCoach {
  static final List<String> QUALITY = List.of("GOOD", "NOISY", "TOO_QUIET", "NO_SPEECH", "NOT_GERMAN");
  static final List<String> PRONUNCIATION_TAGS =
      List.of("pronunciation_vowels", "pronunciation_consonants", "pronunciation_stress", "none");
  public static final int MAX_BYTES = 4 * 1024 * 1024;

  public record Task(String id, String level, String mode, String prompt, String targetText, Map<String, String> hint) {}

  /** Fixed task bank (no AI call needed to list tasks). READ = read aloud, ANSWER = free answer. */
  static final List<Task> TASKS = List.of(
      task("a1-read-intro", "A1", "READ", "Lies laut vor.", "Hallo, ich heiße Sami. Ich komme aus Tunesien und wohne in Sfax.",
          "Lis la phrase à voix haute.", "Read the sentence aloud.", "اقرا الجملة بصوت عالي."),
      task("a1-read-numbers", "A1", "READ", "Lies laut vor.", "Ich bin zweiundzwanzig Jahre alt. Meine Telefonnummer ist null, sieben, drei, fünf.",
          "Lis à voix haute : attention aux nombres.", "Read aloud: watch the numbers.", "اقرا بصوت عالي: ردّ بالك من الأرقام."),
      task("a1-answer-self", "A1", "ANSWER", "Stell dich vor: Name, Herkunft, Wohnort, Sprachen.", null,
          "Présente-toi en 3 ou 4 phrases.", "Introduce yourself in 3–4 sentences.", "عرّف بروحك في 3 ولا 4 جمل."),
      task("a1-answer-family", "A1", "ANSWER", "Erzähl von deiner Familie.", null,
          "Parle de ta famille (frères, sœurs, parents).", "Talk about your family.", "احكي على عايلتك."),
      task("a2-read-weekend", "A2", "READ", "Lies laut vor.", "Am Wochenende bin ich mit meinen Freunden ans Meer gefahren. Das Wetter war wunderschön.",
          "Lis à voix haute : ü, ö et le « ch ».", "Read aloud: ü, ö and “ch”.", "اقرا بصوت عالي: ü و ö و ch."),
      task("a2-answer-weekend", "A2", "ANSWER", "Was hast du letztes Wochenende gemacht?", null,
          "Raconte ton week-end au passé (Perfekt).", "Tell about your weekend in the past (Perfekt).", "احكي على الويكاند متاعك بالماضي (Perfekt)."),
      task("a2-answer-doctor", "A2", "ANSWER", "Du rufst beim Arzt an. Beschreib dein Problem und frag nach einem Termin.", null,
          "Appelle le médecin et demande un rendez-vous.", "Call the doctor and ask for an appointment.", "كلّم الطبيب واطلب موعد."),
      task("b1-read-work", "B1", "READ", "Lies laut vor.", "Obwohl die Arbeit in der Pflege anstrengend ist, gefällt sie mir, weil ich Menschen helfen kann.",
          "Lis à voix haute : intonation de la phrase complexe.", "Read aloud: intonation of a complex sentence.", "اقرا بصوت عالي: ردّ بالك من النغمة."),
      task("b1-answer-germany", "B1", "ANSWER", "Warum möchtest du in Deutschland leben oder arbeiten? Nenne Vor- und Nachteile.", null,
          "Donne tes raisons, avec avantages et inconvénients.", "Give your reasons, with pros and cons.", "قول علاش، بالإيجابيات والسلبيات."),
      task("b1-answer-opinion", "B1", "ANSWER", "Sollte man in der Schule mehr Fremdsprachen lernen? Begründe deine Meinung.", null,
          "Donne ton avis et justifie-le.", "Give and justify your opinion.", "قول رايك وبرّرو."),
      task("b2-read-news", "B2", "READ", "Lies laut vor.", "Die Digitalisierung verändert nicht nur die Arbeitswelt, sondern auch die Art und Weise, wie wir miteinander kommunizieren.",
          "Lis à voix haute, de façon fluide.", "Read aloud fluently.", "اقرا بصوت عالي وبطلاقة."),
      task("b2-answer-debate", "B2", "ANSWER", "Homeoffice: Chance oder Risiko? Argumentiere ausführlich.", null,
          "Argumente en détail (pour / contre).", "Argue in detail (for / against).", "ناقش بالتفصيل (مع / ضد)."));

  private static Task task(String id, String level, String mode, String prompt, String target, String fr, String en, String ar) {
    return new Task(id, level, mode, prompt, target, Map.of("fr", fr, "en", en, "ar", ar));
  }

  static final String INSTRUCTIONS =
      """
      You are an expert teacher of German pronunciation and speaking at DeutschPath, a school for \
      Tunisian learners. You receive a recording of the student and a task.

      Strict honesty rules
      - Judge pronunciation ONLY from what you actually hear in the audio. Never guess.
      - First set audioQuality: GOOD, NOISY, TOO_QUIET, NO_SPEECH (silence or no words) or \
      NOT_GERMAN. If it is not GOOD, set every score to null, keep lists empty and explain in \
      overallComment what to do (e.g. record closer to the microphone).
      - transcript: exactly what the student said (German as spoken, including mistakes).
      - pronunciation: score 0-5 and up to 6 concrete issues: the word, what was wrong (e.g. \
      "ü pronounced like i", "final -er", "ch in ich"), a practical tip and a tag. Typical \
      difficulties for Arabic and French speakers: ü/ö, long vs short vowels, ch (ich/ach), \
      final -e and -er, z, w/v, r, word stress. Only report what you heard.
      - fluency: score 0-5 (pace, pauses, hesitations, self-corrections) with a short comment.
      - grammar: score 0-5 and up to 8 errors from the transcript (original, correction, why, tag). \
      For a read-aloud task, grammar is about reading errors only: set grammar.score null if the \
      student read the text as given.
      - taskCompletion: only for ANSWER tasks (0-5: did they answer what was asked, enough content \
      for their level?), null for READ tasks.
      - Scores are against the expectations of the student's CEFR level: 5 = like a very good \
      learner at that level, 0 = not assessable.
      - overallComment (2-3 sentences, encouraging) and nextStep (one concrete exercise) in the \
      explanation language given. German words stay German.
      """;

  private final AiGateway gateway;
  private final StudentLevels levels;
  private final LearningRecorder recorder;
  private final AiProperties props;

  public SpeakingCoach(AiGateway gateway, StudentLevels levels, LearningRecorder recorder, AiProperties props) {
    this.gateway = gateway;
    this.levels = levels;
    this.recorder = recorder;
    this.props = props;
  }

  public record Issue(String word, String problem, String tip, String errorTag) {}

  public record GrammarError(String original, String correction, String explanation, String errorTag) {}

  public record Feedback(
      String audioQuality,
      String transcript,
      Integer pronunciationScore,
      List<Issue> pronunciationIssues,
      Integer fluencyScore,
      String fluencyComment,
      Integer grammarScore,
      List<GrammarError> grammarErrors,
      Integer taskCompletion,
      String overallComment,
      String nextStep,
      /* 0-100 computed by the server from the available scores; null when not assessable. */
      Integer score,
      double seconds,
      /* Always shown with the result. */
      boolean aiEstimate) {}

  public List<Task> tasks() {
    return TASKS;
  }

  public Feedback evaluate(UUID userId, String taskId, byte[] audio, String explainIn) {
    Task task = TASKS.stream().filter(t -> t.id().equals(taskId)).findFirst()
        .orElseThrow(() -> ApiException.badRequest("UNKNOWN_TASK", "Choose a speaking task."));
    return evaluate(userId, task, audio, explainIn, null, props.limits().maxRecordingSeconds());
  }

  /** A mock exam answer: judged against the level of the exam; each task has its own time. */
  public Feedback evaluateExam(
      UUID userId, String task, String examCefr, int maxSeconds, byte[] audio, String explainIn) {
    return evaluate(userId, new Task("exam", examCefr, "ANSWER",
        task + "\n(Mock exam. The student speaks alone; an exam partner is only imagined.)", null, Map.of()),
        audio, explainIn, examCefr, maxSeconds);
  }

  private Feedback evaluate(
      UUID userId, Task task, byte[] audio, String explainIn, String examCefr, int maxSeconds) {
    if (audio == null || audio.length == 0) throw ApiException.badRequest("EMPTY_AUDIO", "Record your answer first.");
    if (audio.length > MAX_BYTES) throw ApiException.badRequest("AUDIO_TOO_LARGE", "The recording is too large.");
    WavAudio wav;
    try {
      wav = WavAudio.parse(audio);
    } catch (IllegalArgumentException e) {
      throw ApiException.badRequest("INVALID_AUDIO", "The recording format is not supported.");
    }
    if (wav.seconds() < 1.0) throw ApiException.badRequest("AUDIO_TOO_SHORT", "The recording is too short.");
    if (wav.seconds() > maxSeconds + 0.5) {
      throw ApiException.badRequest("AUDIO_TOO_LONG", "The recording is too long.");
    }
    int seconds = (int) Math.ceil(wav.seconds());
    if (gateway.available() && gateway.speakingSecondsLeft(userId) < seconds) {
      throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_AUDIO_QUOTA_EXCEEDED", "Daily speaking time used up. Come back tomorrow.");
    }

    StudentLevels.Learner learner = levels.learner(userId);
    String lang = StudentLevels.languageCode(explainIn, learner);
    String input =
        (examCefr != null
                ? "Expected CEFR level (judge against it): " + examCefr + "\n"
                : "Student CEFR level: " + learner.cefr() + "\n")
            + "Explanation language: " + StudentLevels.explanationLanguage(lang, learner) + "\n"
            + "Task type: " + task.mode() + " (task level " + task.level() + ")\n"
            + "Task: " + task.prompt() + "\n"
            + (task.targetText() != null ? "Text the student must read aloud:\n<<<\n" + task.targetText() + "\n>>>\n" : "")
            + "The recording follows.";
    Feedback raw = gateway.call(userId, AiFeature.SPEAKING,
        new StructuredAi.Request(StructuredAi.Tier.STANDARD, INSTRUCTIONS, input,
            List.of(new StructuredAi.Media("audio/wav", audio)), schema(), examCefr != null ? 2800 : 1500),
        seconds, n -> validate(n, "READ".equals(task.mode()), wav.seconds())).value();

    if (raw.score() != null) {
      List<String> tags = new ArrayList<>();
      raw.pronunciationIssues().forEach(i -> tags.add(i.errorTag()));
      raw.grammarErrors().forEach(g -> tags.add(g.errorTag()));
      recorder.recordFreePractice(userId, Skill.SPEAKING, raw.score() / 100.0,
          tags.stream().filter(ErrorTagLabels::isKnown).toList());
    }
    return raw;
  }

  static Map<String, Object> schema() {
    var tags = new ArrayList<>(ErrorTagLabels.known());
    tags.add("none");
    return Schema.object(Schema.props(
        "audioQuality", Schema.enumOf(QUALITY, "usability of the recording"),
        "transcript", Schema.string("what the student actually said"),
        "pronunciation", Schema.object(Schema.props(
            "score", Schema.nullableInteger(0, 5, "null if not assessable"),
            "issues", Schema.array(Schema.object(Schema.props(
                "word", Schema.string("word as heard"),
                "problem", Schema.string("what was wrong"),
                "tip", Schema.string("how to fix it"),
                "errorTag", Schema.enumOf(PRONUNCIATION_TAGS, "tag"))), 0, 6))),
        "fluency", Schema.object(Schema.props(
            "score", Schema.nullableInteger(0, 5, "null if not assessable"),
            "comment", Schema.string("short comment"))),
        "grammar", Schema.object(Schema.props(
            "score", Schema.nullableInteger(0, 5, "null if not assessable or read correctly"),
            "errors", Schema.array(Schema.object(Schema.props(
                "original", Schema.string("as said"),
                "correction", Schema.string("corrected"),
                "explanation", Schema.string("why"),
                "errorTag", Schema.enumOf(tags, "tag or none"))), 0, 8))),
        "taskCompletion", Schema.nullableInteger(0, 5, "ANSWER tasks only, else null"),
        "overallComment", Schema.string("2-3 encouraging sentences"),
        "nextStep", Schema.string("one concrete exercise")));
  }

  static Feedback validate(JsonNode n, boolean readTask, double seconds) {
    String quality = Schema.oneOf(n, "audioQuality", QUALITY);
    boolean usable = "GOOD".equals(quality);
    JsonNode p = obj(n, "pronunciation");
    JsonNode f = obj(n, "fluency");
    JsonNode g = obj(n, "grammar");
    List<Issue> issues = new ArrayList<>();
    for (JsonNode i : Schema.list(p, "issues", 6)) {
      String tag = Schema.text(i, "errorTag", 40);
      issues.add(new Issue(Schema.text(i, "word", 80), Schema.text(i, "problem", 300), Schema.text(i, "tip", 300),
          ErrorTagLabels.isKnown(tag) ? tag : null));
    }
    List<GrammarError> errors = new ArrayList<>();
    for (JsonNode e : Schema.list(g, "errors", 8)) {
      String tag = Schema.text(e, "errorTag", 60);
      errors.add(new GrammarError(Schema.text(e, "original", 300), Schema.text(e, "correction", 300),
          Schema.text(e, "explanation", 500), ErrorTagLabels.isKnown(tag) ? tag : null));
    }
    Integer pron = usable ? Schema.optInteger(p, "score", 0, 5) : null;
    Integer flu = usable ? Schema.optInteger(f, "score", 0, 5) : null;
    Integer gram = usable ? Schema.optInteger(g, "score", 0, 5) : null;
    Integer task = usable && !readTask ? Schema.optInteger(n, "taskCompletion", 0, 5) : null;
    return new Feedback(
        quality,
        Schema.text(n, "transcript", 4000),
        pron, usable ? issues : List.of(),
        flu, Schema.text(f, "comment", 600),
        gram, usable ? errors : List.of(),
        task,
        Schema.text(n, "overallComment", 1200),
        Schema.text(n, "nextStep", 600),
        usable ? score(pron, flu, gram, task) : null,
        Math.round(seconds * 10) / 10.0,
        true);
  }

  /** Average of the available 0-5 scores, as 0-100. Null when nothing was assessable. */
  static Integer score(Integer... parts) {
    int sum = 0;
    int n = 0;
    for (Integer p : parts) {
      if (p != null) {
        sum += p;
        n++;
      }
    }
    return n == 0 ? null : (int) Math.round(sum * 100.0 / (n * 5));
  }

  private static JsonNode obj(JsonNode n, String field) {
    JsonNode v = n.get(field);
    if (v == null || !v.isObject()) throw new AiGateway.InvalidOutput("missing " + field);
    return v;
  }
}

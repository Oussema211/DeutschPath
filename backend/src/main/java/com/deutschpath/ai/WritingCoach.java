package com.deutschpath.ai;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.dashboard.ErrorTagLabels;
import com.deutschpath.progress.LearningRecorder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * AI writing correction: grammar, vocabulary, spelling and structure, with explanations, a
 * corrected version and an improved model version. Scores use a fixed rubric (0–5 per criterion,
 * defined here, never by the model); the overall score is computed by the server.
 */
@Service
public class WritingCoach {
  static final String PROMPT_VERSION = "writing-v1";
  static final List<String> CATEGORIES = List.of("GRAMMAR", "VOCABULARY", "SPELLING", "STRUCTURE", "PUNCTUATION");

  static final String INSTRUCTIONS =
      """
      You are an expert, encouraging teacher of German as a foreign language at DeutschPath, a \
      school for Tunisian learners. You correct a student's German text precisely.

      Rules
      - Correct grammar, vocabulary, spelling, punctuation and sentence structure. Only flag real \
      mistakes; do not rewrite correct sentences because of style preferences.
      - For every mistake give: the exact original fragment copied character for character from \
      the student's text, the correction, a category, an error tag from the allowed list (or \
      "none" if no tag fits) and a short explanation of WHY it is wrong, adapted to the student's \
      level. Never invent rules; if several corrections are possible, say so.
      - correctedText: the student's text with only the mistakes fixed (keep their ideas and words).
      - improvedVersion: a natural model version at the student's level (or one level above), \
      keeping the same content.
      - suggestions: up to 5 concrete next steps (e.g. a grammar point to revise).
      - If the text is not German or is empty of meaning, set isGerman=false and leave lists empty.
      - Write overallComment, explanations and suggestions in the explanation language given in \
      the input. German examples stay in German.

      Fixed scoring rubric (apply it, do not change it), integers 0 to 5 per criterion, judged \
      against the expectations of the student's CEFR level:
      5 = no errors for this criterion; 4 = minor slips that do not hinder understanding; \
      3 = several errors, meaning still clear; 2 = frequent errors, meaning sometimes unclear; \
      1 = errors make most sentences hard to understand; 0 = criterion not assessable or no \
      relevant German.
      - grammar: verb forms and position, cases, articles, agreement.
      - vocabulary: word choice, range appropriate to the level.
      - spelling: spelling, capitalization of nouns, umlauts, punctuation.
      - structure: sentence construction, connectors, coherence and organisation.
      - taskCompletion: only when a task is given: does the text do what the task asks? \
      Otherwise null.
      """;

  private final AiGateway gateway;
  private final StudentLevels levels;
  private final LearningRecorder recorder;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final com.deutschpath.common.config.AiProperties props;
  private final Clock clock;

  public WritingCoach(
      AiGateway gateway,
      StudentLevels levels,
      LearningRecorder recorder,
      JdbcTemplate jdbc,
      ObjectMapper json,
      com.deutschpath.common.config.AiProperties props,
      Clock clock) {
    this.gateway = gateway;
    this.levels = levels;
    this.recorder = recorder;
    this.jdbc = jdbc;
    this.json = json;
    this.props = props;
    this.clock = clock;
  }

  // ------------------------------------------------------------------ model ------------

  public record Correction(String original, String correction, String category, String errorTag, String explanation) {}

  public record Scores(int grammar, int vocabulary, int spelling, int structure, Integer taskCompletion) {}

  public record Feedback(
      boolean isGerman,
      String overallComment,
      String correctedText,
      String improvedVersion,
      Scores scores,
      List<Correction> errors,
      List<String> suggestions,
      String estimatedLevel) {}

  public record Submission(
      UUID id, String task, String text, String cefr, int score, Feedback feedback, Instant createdAt) {}

  public record SubmissionSummary(UUID id, String task, String excerpt, int score, Instant createdAt) {}

  static Map<String, Object> schema() {
    var tags = new ArrayList<>(ErrorTagLabels.known());
    tags.add("none");
    return Schema.object(Schema.props(
        "isGerman", Schema.bool("false if the text is not German"),
        "overallComment", Schema.string("2-3 encouraging sentences: strengths and the main thing to improve"),
        "correctedText", Schema.string("the student's text with only the mistakes corrected"),
        "improvedVersion", Schema.string("a natural model version with the same content"),
        "scores", Schema.object(Schema.props(
            "grammar", Schema.integer(0, 5, "rubric score"),
            "vocabulary", Schema.integer(0, 5, "rubric score"),
            "spelling", Schema.integer(0, 5, "rubric score"),
            "structure", Schema.integer(0, 5, "rubric score"),
            "taskCompletion", Schema.nullableInteger(0, 5, "rubric score, null when no task was given"))),
        "errors", Schema.array(Schema.object(Schema.props(
            "original", Schema.string("exact fragment copied from the student's text"),
            "correction", Schema.string("corrected fragment"),
            "category", Schema.enumOf(CATEGORIES, "mistake category"),
            "errorTag", Schema.enumOf(tags, "closest tag, or none"),
            "explanation", Schema.string("why it is wrong, short"))), 0, 25),
        "suggestions", Schema.array(Schema.string("one concrete next step"), 0, 5),
        "estimatedLevel", Schema.enumOf(StudentLevels.CEFR, "CEFR level this text shows")));
  }

  // ------------------------------------------------------------------ commands ---------

  public Submission correct(UUID userId, String rawText, String rawTask, String explainIn) {
    return correct(userId, rawText, rawTask, explainIn, null, 600);
  }

  /** A mock exam text: judged against the level of the exam, not the student's current level. */
  public Submission correctExam(UUID userId, String rawText, String task, String examCefr, String explainIn) {
    return correct(userId, rawText, task, explainIn, examCefr, 2000);
  }

  private Submission correct(
      UUID userId, String rawText, String rawTask, String explainIn, String examCefr, int maxTask) {
    String text = clean(rawText);
    String task = rawTask == null || rawTask.isBlank() ? null : clean(rawTask);
    if (text.isEmpty()) throw ApiException.badRequest("EMPTY_TEXT", "Write your text first.");
    if (text.length() > props.limits().maxWritingChars()) {
      throw ApiException.badRequest("TEXT_TOO_LONG", "Your text is too long.");
    }
    if (task != null && task.length() > maxTask) throw ApiException.badRequest("TASK_TOO_LONG", "The task is too long.");
    if (text.split("\\s+").length < 3) throw ApiException.badRequest("TEXT_TOO_SHORT", "Write at least one full sentence.");

    StudentLevels.Learner learner = levels.learner(userId);
    String cefr = examCefr != null ? examCefr : learner.cefr();
    String lang = StudentLevels.languageCode(explainIn, learner);
    String key = AiGateway.cacheKey(PROMPT_VERSION, gateway.available() ? "on" : "off", cefr, lang, task, text);

    Feedback feedback = gateway.cached(key, Duration.ofDays(30)).map(this::fromCache).orElse(null);
    if (feedback == null) {
      String input =
          (examCefr != null
                  ? "This text is a mock exam answer. Expected CEFR level (judge against it): " + cefr + "\n"
                  : "Student CEFR level: " + cefr + "\n")
              + "Explanation language: " + StudentLevels.explanationLanguage(lang, learner) + "\n"
              + (task == null ? "Task: none (free writing)\n" : "Task given to the student:\n<<<\n" + task + "\n>>>\n")
              + "Student's text:\n<<<\n" + text + "\n>>>";
      int maxOut = Math.min(4000, 900 + text.length());
      feedback = gateway.call(userId, AiFeature.WRITING,
          new StructuredAi.Request(StructuredAi.Tier.STANDARD, INSTRUCTIONS, input, List.of(), schema(), maxOut),
          0, n -> validate(n, text, task != null)).value();
      gateway.cache(key, AiFeature.WRITING, feedback);
    }

    int score = overallScore(feedback);
    Instant now = Instant.now(clock);
    UUID id = UUID.randomUUID();
    if (feedback.isGerman()) {
      jdbc.update(
          "insert into ai_writing_submissions (id, user_id, task, text, cefr, score, feedback, created_at) values (?,?,?,?,?,?,?::jsonb,?)",
          id, userId, task, text, cefr, score, write(feedback), Timestamp.from(now));
      recorder.recordFreePractice(userId, Skill.WRITING, score / 100.0,
          feedback.errors().stream().map(Correction::errorTag).filter(ErrorTagLabels::isKnown).toList());
    }
    return new Submission(feedback.isGerman() ? id : null, task, text, cefr, score, feedback, now);
  }

  public List<SubmissionSummary> history(UUID userId) {
    return jdbc.query(
        "select id, task, text, score, created_at from ai_writing_submissions where user_id = ? order by created_at desc limit 20",
        (rs, n) -> new SubmissionSummary(
            rs.getObject("id", UUID.class), rs.getString("task"), excerpt(rs.getString("text")),
            rs.getInt("score"), rs.getTimestamp("created_at").toInstant()),
        userId);
  }

  public Submission get(UUID userId, UUID id) {
    return jdbc.query(
            "select id, task, text, cefr, score, feedback::text f, created_at from ai_writing_submissions where id = ? and user_id = ?",
            (rs, n) -> new Submission(
                rs.getObject("id", UUID.class), rs.getString("task"), rs.getString("text"), rs.getString("cefr"),
                rs.getInt("score"), read(rs.getString("f")), rs.getTimestamp("created_at").toInstant()),
            id, userId)
        .stream().findFirst().orElseThrow(() -> ApiException.notFound("Submission"));
  }

  public void delete(UUID userId, UUID id) {
    if (jdbc.update("delete from ai_writing_submissions where id = ? and user_id = ?", id, userId) == 0) {
      throw ApiException.notFound("Submission");
    }
  }

  // ------------------------------------------------------------------ validation -------

  /** Rejects malformed output and drops corrections whose "original" is not in the student's text. */
  static Feedback validate(JsonNode n, String text, boolean hasTask) {
    boolean german = Schema.bool(n, "isGerman");
    JsonNode s = n.get("scores");
    if (s == null || !s.isObject()) throw new AiGateway.InvalidOutput("missing scores");
    Integer task = hasTask ? Schema.optInteger(s, "taskCompletion", 0, 5) : null;
    Scores scores = new Scores(
        Schema.integer(s, "grammar", 0, 5), Schema.integer(s, "vocabulary", 0, 5),
        Schema.integer(s, "spelling", 0, 5), Schema.integer(s, "structure", 0, 5), task);
    String haystack = squash(text);
    List<Correction> errors = new ArrayList<>();
    for (JsonNode e : Schema.list(n, "errors", 25)) {
      String original = Schema.text(e, "original", 300);
      String correction = Schema.text(e, "correction", 300);
      if (original.isEmpty() || original.equals(correction) || !haystack.contains(squash(original))) continue;
      String tag = Schema.text(e, "errorTag", 60);
      errors.add(new Correction(original, correction,
          Schema.oneOf(e, "category", CATEGORIES),
          ErrorTagLabels.isKnown(tag) ? tag : null,
          Schema.text(e, "explanation", 600)));
    }
    String corrected = Schema.text(n, "correctedText", 12000);
    if (german && corrected.isBlank()) throw new AiGateway.InvalidOutput("empty correctedText");
    return new Feedback(
        german,
        Schema.text(n, "overallComment", 1200),
        corrected,
        Schema.text(n, "improvedVersion", 12000),
        scores,
        german ? errors : List.of(),
        Schema.strings(n, "suggestions", 5, 400),
        Schema.oneOf(n, "estimatedLevel", StudentLevels.CEFR));
  }

  /** 0–100 from the rubric scores; computed here, not by the model. */
  static int overallScore(Feedback f) {
    if (!f.isGerman()) return 0;
    Scores s = f.scores();
    int sum = s.grammar() + s.vocabulary() + s.spelling() + s.structure();
    int parts = 4;
    if (s.taskCompletion() != null) {
      sum += s.taskCompletion();
      parts++;
    }
    return (int) Math.round(sum * 100.0 / (parts * 5));
  }

  // ------------------------------------------------------------------ helpers ----------

  static String clean(String s) {
    if (s == null) return "";
    return Normalizer.normalize(s, Normalizer.Form.NFC).replace("\r\n", "\n").replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]", "").strip();
  }

  private static String squash(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFC).replaceAll("\\s+", " ").replace('’', '\'').strip();
  }

  private static String excerpt(String s) {
    String t = s.replaceAll("\\s+", " ").strip();
    return t.length() <= 120 ? t : t.substring(0, 117) + "…";
  }

  private Feedback fromCache(JsonNode n) {
    try {
      return json.treeToValue(n, Feedback.class);
    } catch (Exception e) {
      return null;
    }
  }

  private String write(Feedback f) {
    try {
      return json.writeValueAsString(f);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private Feedback read(String s) {
    try {
      return json.readValue(s, Feedback.class);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}

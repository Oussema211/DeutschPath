package com.deutschpath.mockexam;

import com.deutschpath.ai.SpeakingCoach;
import com.deutschpath.ai.WritingCoach;
import com.deutschpath.billing.BillingService;
import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.mockexam.MockExams.Block;
import com.deutschpath.mockexam.MockExams.Exam;
import com.deutschpath.mockexam.MockExams.ExamModule;
import com.deutschpath.mockexam.MockExams.Module;
import com.deutschpath.mockexam.MockExams.Part;
import com.deutschpath.mockexam.MockExams.Question;
import com.deutschpath.progress.LearningRecorder;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sittings of mock exam modules. The clock runs on the server: answers are saved while the student
 * works, and a sitting whose time is over is closed with what was saved. Reading and listening are
 * graded at once; writing and speaking by the AI coaches or, when the AI is unavailable, by the
 * student against the model answer (then the result is marked as self-assessed).
 */
@Service
public class MockExamService {
  static final int PASS_PERCENT = 60;
  /** For the last automatic submission to arrive. */
  static final Duration GRACE = Duration.ofSeconds(45);
  static final int MIN_WORDS = 5;
  private static final int MAX_TEXT = 2500;
  /** "1-4" an answer (part-question), "play-1-0" times played (part-clip), "text-0" a written part. */
  private static final Pattern KEY = Pattern.compile("(play-)?\\d{1,2}-\\d{1,2}|text-\\d");
  private static final TypeReference<TreeMap<String, String>> ANSWERS = new TypeReference<>() {};
  private static final TypeReference<TreeMap<String, Evaluation>> EVALUATIONS = new TypeReference<>() {};

  private final MockExams exams;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final Clock clock;
  private final TransactionTemplate tx;
  private final BillingService billing;
  private final WritingCoach writing;
  private final SpeakingCoach speaking;
  private final LearningRecorder recorder;

  public MockExamService(
      MockExams exams, JdbcTemplate jdbc, ObjectMapper json, Clock clock, TransactionTemplate tx,
      BillingService billing, WritingCoach writing, SpeakingCoach speaking, LearningRecorder recorder) {
    this.exams = exams;
    this.jdbc = jdbc;
    this.json = json;
    this.clock = clock;
    this.tx = tx;
    this.billing = billing;
    this.writing = writing;
    this.speaking = speaking;
    this.recorder = recorder;
  }

  // ------------------------------------------------------------------ views -------------

  public enum State { RUNNING, GRADING, DONE }

  /** {@code by}: AI, SELF, or NONE for a part without an answer (0 points). */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Evaluation(
      String by, int percent, List<Integer> scores, WritingCoach.Feedback writing, SpeakingCoach.Feedback speaking) {}

  public record ModuleSummary(
      Module skill, int minutes, int parts, int sittings, Integer best, boolean bestSelfAssessed,
      /* A sitting to continue or to finish grading, else the last result. */
      UUID sittingId, State state) {}

  /** {@code passed}: every module has a result of at least 60 %, as the exam requires. */
  public record Summary(String slug, String cefr, Map<String, String> title, List<ModuleSummary> modules, boolean passed) {}

  public record Sitting(
      UUID id, String exam, String cefr, Map<String, String> title, Module skill, State state,
      int minutes, Long secondsLeft, Integer score, boolean passed, int passPercent, boolean selfAssessed,
      Integer correct, Integer questions,
      List<Part> parts, Map<String, String> answers, Map<String, Evaluation> evaluations) {}

  private record Row(
      UUID id, UUID userId, String exam, Module skill, Instant deadline, Instant submittedAt,
      Map<String, String> answers, Map<String, Evaluation> evaluations, Integer score, boolean selfAssessed) {
    State state() {
      return submittedAt == null ? State.RUNNING : score == null ? State.GRADING : State.DONE;
    }
  }

  public List<Summary> list(UUID userId) {
    List<Row> rows = jdbc.query(
        "select * from mock_exam_sittings where user_id = ? order by started_at desc", this::row, userId).stream()
        .map(this::settle).toList();
    List<Summary> out = new ArrayList<>();
    for (Exam e : exams.all()) {
      List<ModuleSummary> modules = new ArrayList<>();
      for (ExamModule m : e.modules()) {
        List<Row> mine = rows.stream().filter(r -> r.exam().equals(e.slug()) && r.skill() == m.skill()).toList();
        Row best = mine.stream().filter(r -> r.score() != null)
            .max(java.util.Comparator.comparingInt(Row::score)).orElse(null);
        Row current = mine.stream().filter(r -> r.state() != State.DONE).findFirst()
            .orElse(mine.isEmpty() ? null : mine.get(0));
        modules.add(new ModuleSummary(m.skill(), m.minutes(), m.parts().size(), mine.size(),
            best == null ? null : best.score(), best != null && best.selfAssessed(),
            current == null ? null : current.id(), current == null ? null : current.state()));
      }
      out.add(new Summary(e.slug(), e.cefr(), e.title(), modules,
          modules.stream().allMatch(m -> m.best() != null && m.best() >= PASS_PERCENT)));
    }
    return out;
  }

  public Sitting get(UUID userId, UUID id) {
    return view(settle(load(userId, id)));
  }

  private Sitting view(Row r) {
    Exam e = exam(r.exam());
    ExamModule m = e.module(r.skill());
    boolean over = r.submittedAt() != null;
    List<Part> parts = new ArrayList<>();
    for (int p = 0; p < m.parts().size(); p++) {
      // Speaking shows a model answer as soon as its part is graded.
      parts.add(over || r.evaluations().containsKey(String.valueOf(p)) ? m.parts().get(p) : hide(m.parts().get(p)));
    }
    Long left = over || r.deadline() == null ? null
        : Math.max(0, Duration.between(Instant.now(clock), r.deadline()).toSeconds());
    Integer correct = over && r.skill().objective() ? correct(m, r.answers()) : null;
    return new Sitting(r.id(), e.slug(), e.cefr(), e.title(), r.skill(), r.state(), m.minutes(), left, r.score(),
        r.score() != null && r.score() >= PASS_PERCENT, PASS_PERCENT, r.selfAssessed(),
        correct, correct == null ? null : questions(m), parts, r.answers(), r.evaluations());
  }

  /** No answers, transcripts or model texts while the student is working. */
  private static Part hide(Part p) {
    boolean listening = p.plays() != null;
    return new Part(p.title(), p.instructions(), p.options(),
        p.blocks() == null ? null : p.blocks().stream()
            .map(b -> new Block(b.title(), listening ? null : b.text(), b.audio(), null)).toList(),
        p.questions() == null ? null : p.questions().stream()
            .map(q -> new Question(q.question(), q.block(), q.options(), null, null)).toList(),
        p.plays(), p.points(), p.words(), p.seconds(), null);
  }

  // ------------------------------------------------------------------ sitting -----------

  /** Starts a module, or continues the sitting that is still open. */
  public Sitting start(UUID userId, String slug, Module skill) {
    Exam e = exam(slug);
    billing.requireAccess(userId);
    Row open = open(userId, slug, skill);
    if (open != null) {
      open = settle(open);
      if (open.submittedAt() == null) return view(open);
    }
    Instant now = Instant.now(clock);
    Timestamp deadline = skill == Module.SPRECHEN ? null
        : Timestamp.from(now.plus(Duration.ofMinutes(e.module(skill).minutes())));
    // A double click starts one sitting only.
    jdbc.update(
        """
        insert into mock_exam_sittings (id, user_id, exam, skill, started_at, deadline) values (?, ?, ?, ?, ?, ?)
        on conflict (user_id, exam, skill) where submitted_at is null do nothing
        """,
        UUID.randomUUID(), userId, slug, skill.name(), Timestamp.from(now), deadline);
    return view(open(userId, slug, skill));
  }

  private Row open(UUID userId, String slug, Module skill) {
    return jdbc.query(
        "select * from mock_exam_sittings where user_id = ? and exam = ? and skill = ? and submitted_at is null",
        this::row, userId, slug, skill.name()).stream().findFirst().orElse(null);
  }

  /** Saves the work in progress. Ignored when the time is over (the sitting is then closed). */
  public void save(UUID userId, UUID id, Map<String, String> answers) {
    Row r = settle(load(userId, id));
    if (r.submittedAt() != null) throw over();
    store(r, answers);
  }

  public Sitting submit(UUID userId, UUID id, Map<String, String> answers) {
    Row r = settle(load(userId, id));
    if (r.submittedAt() != null) return view(r); // the time ran out, or a second click
    if (r.skill() == Module.SPRECHEN) {
      throw ApiException.badRequest("GRADE_PARTS", "Speaking is graded part by part.");
    }
    store(r, answers);
    return view(close(load(userId, id)));
  }

  private void store(Row r, Map<String, String> answers) {
    Map<String, String> clean = new TreeMap<>();
    answers.forEach((k, v) -> {
      if (!KEY.matcher(k).matches()) throw ApiException.badRequest("INVALID_ANSWER", "Unknown answer field.");
      if (v == null) return;
      if (v.length() > (k.startsWith("text-") ? MAX_TEXT : 40)) throw ApiException.badRequest("TEXT_TOO_LONG", "Your text is too long.");
      clean.put(k, v);
    });
    jdbc.update("update mock_exam_sittings set answers = ?::jsonb where id = ? and submitted_at is null", write(clean), r.id());
  }

  /** Closes a sitting whose time is over, with the answers saved so far. */
  private Row settle(Row r) {
    boolean late = r.submittedAt() == null && r.deadline() != null
        && Instant.now(clock).isAfter(r.deadline().plus(GRACE));
    return late ? close(r) : r;
  }

  private Row close(Row r) {
    ExamModule m = exam(r.exam()).module(r.skill());
    Integer score = null;
    Map<String, Evaluation> evaluations = new TreeMap<>(r.evaluations());
    if (r.skill().objective()) {
      score = (int) Math.round(correct(m, r.answers()) * 100.0 / questions(m));
    } else {
      for (int p = 0; p < m.parts().size(); p++) {
        if (words(r.answers().get("text-" + p)) < MIN_WORDS) {
          evaluations.put(String.valueOf(p), new Evaluation("NONE", 0, null, null, null));
        }
      }
      score = total(m, evaluations);
    }
    int changed = jdbc.update(
        "update mock_exam_sittings set submitted_at = ?, score = ?, evaluations = ?::jsonb where id = ? and submitted_at is null",
        Timestamp.from(Instant.now(clock)), score, write(evaluations), r.id());
    if (changed == 1 && r.skill().objective()) {
      recorder.recordFreePractice(r.userId(), r.skill() == Module.LESEN ? Skill.READING : Skill.LISTENING,
          score / 100.0, List.of());
    }
    return load(r.userId(), r.id());
  }

  // ------------------------------------------------------------------ grading -----------

  public Sitting gradeWriting(UUID userId, UUID id, int part, String explainIn) {
    Row r = gradable(userId, id, Module.SCHREIBEN, part, "AI");
    Exam e = exam(r.exam());
    Part p = e.module(r.skill()).parts().get(part);
    WritingCoach.Submission s = writing.correctExam(userId, r.answers().get("text-" + part),
        p.title() + "\n" + p.instructions(), e.cefr(), explainIn);
    return evaluated(r, part, new Evaluation("AI", s.score(), null, s.feedback(), null));
  }

  /** An unusable recording (noise, silence) is reported without being graded, so it can be repeated. */
  public SpeakingResult gradeSpeaking(UUID userId, UUID id, int part, byte[] wav, String explainIn) {
    Row r = gradable(userId, id, Module.SPRECHEN, part, "AI");
    Exam e = exam(r.exam());
    Part p = e.module(r.skill()).parts().get(part);
    SpeakingCoach.Feedback f =
        speaking.evaluateExam(userId, p.title() + "\n" + p.instructions(), e.cefr(), p.seconds(), wav, explainIn);
    if (f.score() == null) return new SpeakingResult(f.audioQuality(), f.overallComment(), view(r));
    return new SpeakingResult(f.audioQuality(), null, evaluated(r, part, new Evaluation("AI", f.score(), null, null, f)));
  }

  public record SpeakingResult(String audioQuality, String comment, Sitting sitting) {}

  /** Without the AI: the student compares with the model answer and gives 0 to 5 for four criteria. */
  public Sitting gradeMyself(UUID userId, UUID id, int part, List<Integer> scores) {
    Row r = gradable(userId, id, null, part, "SELF");
    if (scores.size() != 4 || scores.stream().anyMatch(s -> s == null || s < 0 || s > 5)) {
      throw ApiException.badRequest("INVALID_SCORES", "Give 0 to 5 for each criterion.");
    }
    int percent = scores.stream().mapToInt(Integer::intValue).sum() * 5;
    return evaluated(r, part, new Evaluation("SELF", percent, scores, null, null));
  }

  /** The model answer of a speaking part, for the self-assessment. */
  public List<String> model(UUID userId, UUID id, int part) {
    Row r = gradable(userId, id, null, part, "SELF");
    return exam(r.exam()).module(r.skill()).parts().get(part).model();
  }

  private Row gradable(UUID userId, UUID id, Module expected, int part, String by) {
    Row r = settle(load(userId, id));
    if (r.skill().objective() || (expected != null && r.skill() != expected)
        || part < 0 || part >= exam(r.exam()).module(r.skill()).parts().size()) {
      throw ApiException.notFound("Part");
    }
    if (r.skill() == Module.SCHREIBEN && r.submittedAt() == null) {
      throw ApiException.conflict("NOT_SUBMITTED", "Hand in your texts first.");
    }
    Evaluation done = r.evaluations().get(String.valueOf(part));
    // The AI may replace a self-assessment, never the other way round.
    if (done != null && !(done.by().equals("SELF") && by.equals("AI"))) {
      throw ApiException.conflict("ALREADY_GRADED", "This part is already graded.");
    }
    return r;
  }

  private Sitting evaluated(Row r, int part, Evaluation e) {
    return tx.execute(status -> {
      // Two parts may be graded at the same time: lock, then merge.
      Row now = jdbc.query("select * from mock_exam_sittings where id = ? for update", this::row, r.id()).get(0);
      Map<String, Evaluation> all = new TreeMap<>(now.evaluations());
      all.put(String.valueOf(part), e);
      Integer score = total(exam(r.exam()).module(r.skill()), all);
      Timestamp submitted = now.submittedAt() != null ? Timestamp.from(now.submittedAt())
          : score != null ? Timestamp.from(Instant.now(clock)) : null;
      jdbc.update(
          "update mock_exam_sittings set evaluations = ?::jsonb, score = ?, self_assessed = ?, submitted_at = ? where id = ?",
          write(all), score, all.values().stream().anyMatch(x -> x.by().equals("SELF")), submitted, r.id());
      return view(load(r.userId(), r.id()));
    });
  }

  /** Points of all parts, or null while one is not graded. */
  private static Integer total(ExamModule m, Map<String, Evaluation> evaluations) {
    double sum = 0;
    for (int p = 0; p < m.parts().size(); p++) {
      Evaluation e = evaluations.get(String.valueOf(p));
      if (e == null) return null;
      sum += m.parts().get(p).points() * e.percent() / 100.0;
    }
    return (int) Math.round(sum);
  }

  private static int correct(ExamModule m, Map<String, String> answers) {
    int n = 0;
    for (int p = 0; p < m.parts().size(); p++) {
      List<Question> questions = m.parts().get(p).questions();
      for (int q = 0; q < questions.size(); q++) {
        if (questions.get(q).answer().equals(answers.get(p + "-" + q))) n++;
      }
    }
    return n;
  }

  private static int questions(ExamModule m) {
    return m.parts().stream().mapToInt(p -> p.questions().size()).sum();
  }

  // ------------------------------------------------------------------ helpers -----------

  private static int words(String s) {
    return s == null || s.isBlank() ? 0 : s.strip().split("\\s+").length;
  }

  private Exam exam(String slug) {
    return exams.find(slug).orElseThrow(() -> ApiException.notFound("Mock exam"));
  }

  private static ApiException over() {
    return ApiException.conflict("TIME_OVER", "The time is over. Your saved answers were handed in.");
  }

  private Row load(UUID userId, UUID id) {
    return jdbc.query("select * from mock_exam_sittings where id = ? and user_id = ?", this::row, id, userId)
        .stream().findFirst().orElseThrow(() -> ApiException.notFound("Sitting"));
  }

  private Row row(ResultSet rs, int n) throws SQLException {
    Timestamp deadline = rs.getTimestamp("deadline");
    Timestamp submitted = rs.getTimestamp("submitted_at");
    int score = rs.getInt("score");
    boolean noScore = rs.wasNull();
    try {
      return new Row(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("exam"),
          Module.valueOf(rs.getString("skill")),
          deadline == null ? null : deadline.toInstant(), submitted == null ? null : submitted.toInstant(),
          json.readValue(rs.getString("answers"), ANSWERS), json.readValue(rs.getString("evaluations"), EVALUATIONS),
          noScore ? null : score, rs.getBoolean("self_assessed"));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  private String write(Object o) {
    try {
      return json.writeValueAsString(o);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }
}

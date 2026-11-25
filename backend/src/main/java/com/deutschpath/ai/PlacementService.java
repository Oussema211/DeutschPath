package com.deutschpath.ai;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.user.ProfileService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Adaptive placement test.
 *
 * <p>Objective part (no AI, no cost): fixed item bank A1–B2 mixing grammar, vocabulary, reading
 * and listening. Each level is a block of 4 questions: 3+ correct passes, 0–1 fails, 2 asks two
 * more (then 4 of 6 passes). The test climbs until a level is failed or B2 is passed, so it takes
 * 4–24 questions. "I don't know" counts as wrong (no guessing pressure).
 *
 * <p>Optional writing sample (one AI call): the AI estimates a writing level that is reported as a
 * separate skill; it never raises the overall level, which is the objective result.
 *
 * <p>Answer keys stay on the server; the state lives in placement_attempts.
 */
@Service
public class PlacementService {
  static final List<String> LEVELS = List.of("A1", "A2", "B1", "B2");
  static final List<String> SKILL_ORDER = List.of("GRAMMAR", "VOCABULARY", "READING", "LISTENING");
  static final int MAX_QUESTIONS = 24;

  static final String WRITING_INSTRUCTIONS =
      """
      You are a certified examiner of German as a foreign language. Estimate the CEFR level that a \
      short placement writing sample demonstrates, using the official CEFR descriptors for written \
      production (range, accuracy, coherence). Be conservative: when between two levels, choose \
      the lower one. If the text is not German, isGerman=false. comment, strengths and weaknesses \
      are short, in the explanation language given; German examples stay German.
      """;

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Item(String id, String level, String skill, String passage, String audioText, String question, List<String> options, int answer) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Bank(int version, Map<String, String> writingPrompts, List<Item> items) {}

  /** Persisted per attempt. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  static final class State {
    public int levelIdx;
    public int blockAsked;
    public int blockCorrect;
    public int passedIdx = -1;
    public String served;
    public String stage = "QUESTIONS"; // QUESTIONS → WRITING → DONE
    public List<Answered> answers = new ArrayList<>();
    public WritingEstimate writing;
  }

  public record Answered(String id, String level, String skill, boolean correct, boolean dontKnow) {}

  public record WritingEstimate(String estimatedLevel, double confidence, String comment, List<String> strengths, List<String> weaknesses) {}

  public record Question(
      UUID attemptId, String itemId, int number, int maxQuestions, String skill, String passage, String audioText,
      String question, List<String> options) {}

  public record Progress(UUID attemptId, String stage, Question question, String writingPrompt, boolean aiAvailable) {}

  public record ModuleRef(UUID id, String title, String cefr) {}

  public record Result(
      UUID attemptId,
      String overall,
      int correct,
      int answered,
      Map<String, String> skills,
      WritingEstimate writing,
      boolean applied,
      String placedCefr,
      String placedLevelTitle,
      List<ModuleRef> recommendedModules,
      Instant completedAt) {}

  public record Overview(Progress current, Result latest) {}

  private final Bank bank;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final AiGateway gateway;
  private final StudentLevels levels;
  private final ProfileService profiles;
  private final CurriculumQueryService curriculum;
  private final Clock clock;

  public PlacementService(
      JdbcTemplate jdbc,
      ObjectMapper json,
      AiGateway gateway,
      StudentLevels levels,
      ProfileService profiles,
      CurriculumQueryService curriculum,
      Clock clock) {
    this.jdbc = jdbc;
    this.json = json;
    this.gateway = gateway;
    this.levels = levels;
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.clock = clock;
    this.bank = loadBank(json);
  }

  static Bank loadBank(ObjectMapper json) {
    try (InputStream in = PlacementService.class.getResourceAsStream("/placement/items.json")) {
      Bank b = json.readValue(in, Bank.class);
      for (Item i : b.items()) {
        if (!LEVELS.contains(i.level()) || !SKILL_ORDER.contains(i.skill()) || i.answer() < 0 || i.answer() >= i.options().size()) {
          throw new IllegalStateException("Invalid placement item " + i.id());
        }
      }
      return b;
    } catch (IOException e) {
      throw new IllegalStateException("Placement item bank missing", e);
    }
  }

  // ------------------------------------------------------------------ queries ----------

  public Overview overview(UUID userId) {
    Progress current = open(userId).map(a -> progress(a.id(), a.state())).orElse(null);
    return new Overview(current, latestResult(userId).orElse(null));
  }

  public Optional<Result> latestResult(UUID userId) {
    return jdbc.query(
            "select result::text from placement_attempts where user_id = ? and status = 'COMPLETED' order by completed_at desc limit 1",
            (rs, n) -> rs.getString(1), userId)
        .stream().findFirst().map(s -> read(s, Result.class));
  }

  // ------------------------------------------------------------------ commands ---------

  /** Starts a new attempt (an unfinished one is abandoned). */
  public Progress start(UUID userId) {
    jdbc.update("update placement_attempts set status = 'ABANDONED' where user_id = ? and status = 'IN_PROGRESS'", userId);
    State st = new State();
    st.served = pick(st);
    UUID id = UUID.randomUUID();
    try {
      jdbc.update("insert into placement_attempts (id, user_id, status, state, started_at) values (?,?,'IN_PROGRESS',?::jsonb,?)",
          id, userId, write(st), Timestamp.from(Instant.now(clock)));
    } catch (DuplicateKeyException e) {
      throw ApiException.conflict("PLACEMENT_IN_PROGRESS", "A placement test is already running.");
    }
    return progress(id, st);
  }

  /** @param choice option index, or null for "I don't know" */
  public Progress answer(UUID userId, String itemId, Integer choice) {
    Attempt a = open(userId).orElseThrow(() -> ApiException.notFound("Placement test"));
    State st = a.state();
    if (!"QUESTIONS".equals(st.stage)) throw ApiException.conflict("PLACEMENT_STAGE", "The questions are finished.");
    if (st.served == null || !st.served.equals(itemId)) throw ApiException.conflict("STALE_QUESTION", "Answer the current question.");
    Item item = item(itemId);
    if (choice != null && (choice < 0 || choice >= item.options().size())) throw ApiException.badRequest("INVALID_ANSWER", "Unknown option.");
    boolean correct = choice != null && choice == item.answer();
    st.answers.add(new Answered(item.id(), item.level(), item.skill(), correct, choice == null));
    advance(st, correct);
    st.served = "QUESTIONS".equals(st.stage) ? pick(st) : null;
    if (st.served == null && "QUESTIONS".equals(st.stage)) st.stage = "WRITING"; // bank exhausted
    save(a.id(), st);
    return progress(a.id(), st);
  }

  /** Optional writing sample, evaluated by AI, then finishes the test. */
  public Result submitWriting(UUID userId, String rawText, String explainIn) {
    Attempt a = open(userId).orElseThrow(() -> ApiException.notFound("Placement test"));
    State st = a.state();
    if (!"WRITING".equals(st.stage)) throw ApiException.conflict("PLACEMENT_STAGE", "Finish the questions first.");
    String text = WritingCoach.clean(rawText);
    if (text.split("\\s+").length < 10) throw ApiException.badRequest("TEXT_TOO_SHORT", "Write at least a few sentences.");
    if (text.length() > 2000) throw ApiException.badRequest("TEXT_TOO_LONG", "Your text is too long.");
    StudentLevels.Learner learner = levels.learner(userId);
    String lang = StudentLevels.languageCode(explainIn, learner);
    String input =
        "Explanation language: " + StudentLevels.explanationLanguage(lang, learner) + "\n"
            + "Task:\n<<<\n" + writingPrompt(st) + "\n>>>\nStudent's text:\n<<<\n" + text + "\n>>>";
    st.writing = gateway.call(userId, AiFeature.PLACEMENT,
        new StructuredAi.Request(StructuredAi.Tier.STANDARD, WRITING_INSTRUCTIONS, input, List.of(), writingSchema(), 800),
        0, PlacementService::validateWriting).value();
    return finish(userId, a.id(), st);
  }

  /** Finishes without (or after skipping) the writing sample. */
  public Result finish(UUID userId) {
    Attempt a = open(userId).orElseThrow(() -> ApiException.notFound("Placement test"));
    if (!"WRITING".equals(a.state().stage)) throw ApiException.conflict("PLACEMENT_STAGE", "Answer the questions first.");
    return finish(userId, a.id(), a.state());
  }

  // ------------------------------------------------------------------ algorithm --------

  /** Block rule per level; updates the stage when the objective part is over. */
  static void advance(State st, boolean correct) {
    st.blockAsked++;
    if (correct) st.blockCorrect++;
    Boolean passed = null;
    if (st.blockAsked == 4) {
      if (st.blockCorrect >= 3) passed = true;
      else if (st.blockCorrect <= 1) passed = false;
    } else if (st.blockAsked >= 6) {
      passed = st.blockCorrect >= 4;
    }
    if (passed == null) return;
    if (passed) {
      st.passedIdx = st.levelIdx;
      if (st.levelIdx == LEVELS.size() - 1) {
        st.stage = "WRITING";
      } else {
        st.levelIdx++;
        st.blockAsked = 0;
        st.blockCorrect = 0;
      }
    } else {
      st.stage = "WRITING";
    }
    if (st.answers.size() >= MAX_QUESTIONS) st.stage = "WRITING";
  }

  /** Next unused item at the current level, rotating skills so every skill is covered. */
  String pick(State st) {
    String level = LEVELS.get(st.levelIdx);
    List<String> used = st.answers.stream().map(Answered::id).toList();
    String wantSkill = SKILL_ORDER.get(st.blockAsked % SKILL_ORDER.size());
    return bank.items().stream()
        .filter(i -> i.level().equals(level) && !used.contains(i.id()) && i.skill().equals(wantSkill))
        .findFirst()
        .or(() -> bank.items().stream().filter(i -> i.level().equals(level) && !used.contains(i.id())).findFirst())
        .map(Item::id)
        .orElse(null);
  }

  static String overall(State st) {
    return st.passedIdx < 0 ? "A0" : LEVELS.get(st.passedIdx);
  }

  /** Per skill: climb levels while at least half of that skill's answers at the level are right. */
  static Map<String, String> skillLevels(List<Answered> answers) {
    Map<String, String> out = new LinkedHashMap<>();
    for (String skill : SKILL_ORDER) {
      if (answers.stream().noneMatch(a -> a.skill().equals(skill))) continue;
      String level = "A0";
      for (String l : LEVELS) {
        List<Answered> at = answers.stream().filter(a -> a.skill().equals(skill) && a.level().equals(l)).toList();
        if (at.isEmpty()) break;
        long ok = at.stream().filter(Answered::correct).count();
        if (ok * 2 >= at.size()) level = l;
        else break;
      }
      out.put(skill, level);
    }
    return out;
  }

  private Result finish(UUID userId, UUID attemptId, State st) {
    st.stage = "DONE";
    String overall = overall(st);
    Map<String, String> skills = skillLevels(st.answers);
    if (st.writing != null && st.writing.confidence() >= 0.6 && st.writing.estimatedLevel() != null) {
      skills.put("WRITING", st.writing.estimatedLevel());
    }
    // Apply only if it moves the student forward: a lower result never re-locks lessons.
    String current = levels.learner(userId).cefr();
    boolean forward = StudentLevels.CEFR.indexOf(overall) > StudentLevels.CEFR.indexOf(current);
    boolean applied = false;
    String placedCefr = current;
    String placedTitle = null;
    if (forward) {
      var placement = profiles.applyPlacement(userId, overall);
      if (placement.isPresent()) {
        applied = true;
        placedCefr = placement.get().cefr();
      }
    }
    List<ModuleRef> modules = new ArrayList<>();
    var p = profiles.placement(userId);
    if (p.courseId() != null) {
      var course = curriculum.courseIfPublished(p.courseId());
      if (course.isPresent()) {
        var lvl = course.get().levels().stream().filter(l -> l.id().equals(p.levelId())).findFirst();
        if (lvl.isPresent()) {
          placedTitle = lvl.get().title();
          placedCefr = lvl.get().cefr();
        }
        course.get().modules().stream()
            .filter(m -> lvl.isPresent() && m.level().id().equals(lvl.get().id()))
            .limit(4)
            .forEach(m -> modules.add(new ModuleRef(m.id(), m.title(), m.level().cefr())));
      }
    }
    int correct = (int) st.answers.stream().filter(Answered::correct).count();
    Instant now = Instant.now(clock);
    Result result = new Result(attemptId, overall, correct, st.answers.size(), skills, st.writing, applied,
        placedCefr, placedTitle, modules, now);
    jdbc.update(
        "update placement_attempts set status = 'COMPLETED', state = ?::jsonb, result = ?::jsonb, completed_at = ? where id = ?",
        write(st), write(result), Timestamp.from(now), attemptId);
    return result;
  }

  // ------------------------------------------------------------------ AI writing -------

  static Map<String, Object> writingSchema() {
    return Schema.object(Schema.props(
        "isGerman", Schema.bool("false if not German"),
        "estimatedLevel", Schema.enumOf(StudentLevels.CEFR, "CEFR level shown"),
        "confidence", Schema.number(0, 1, "how sure"),
        "comment", Schema.string("2 sentences"),
        "strengths", Schema.array(Schema.string("strength"), 0, 3),
        "weaknesses", Schema.array(Schema.string("weakness"), 0, 3)));
  }

  static WritingEstimate validateWriting(JsonNode n) {
    boolean german = Schema.bool(n, "isGerman");
    return new WritingEstimate(
        german ? Schema.oneOf(n, "estimatedLevel", StudentLevels.CEFR) : null,
        german ? Schema.number(n, "confidence", 0, 1) : 0,
        Schema.text(n, "comment", 800),
        Schema.strings(n, "strengths", 3, 300),
        Schema.strings(n, "weaknesses", 3, 300));
  }

  // ------------------------------------------------------------------ helpers ----------

  record Attempt(UUID id, State state) {}

  private Optional<Attempt> open(UUID userId) {
    return jdbc.query(
            "select id, state::text from placement_attempts where user_id = ? and status = 'IN_PROGRESS'",
            (rs, n) -> new Attempt(rs.getObject(1, UUID.class), read(rs.getString(2), State.class)), userId)
        .stream().findFirst();
  }

  private Progress progress(UUID attemptId, State st) {
    Question q = null;
    if ("QUESTIONS".equals(st.stage) && st.served != null) {
      Item i = item(st.served);
      q = new Question(attemptId, i.id(), st.answers.size() + 1, MAX_QUESTIONS, i.skill(), i.passage(), i.audioText(),
          i.question(), i.options());
    }
    return new Progress(attemptId, st.stage, q, "WRITING".equals(st.stage) ? writingPrompt(st) : null, gateway.available());
  }

  private String writingPrompt(State st) {
    String level = st.passedIdx < 0 ? "A1" : LEVELS.get(st.passedIdx);
    return bank.writingPrompts().getOrDefault(level, bank.writingPrompts().get("A1"));
  }

  private Item item(String id) {
    return bank.items().stream().filter(i -> i.id().equals(id)).findFirst()
        .orElseThrow(() -> ApiException.badRequest("UNKNOWN_ITEM", "Unknown question."));
  }

  private void save(UUID id, State st) {
    jdbc.update("update placement_attempts set state = ?::jsonb where id = ?", write(st), id);
  }

  private String write(Object o) {
    try {
      return json.writeValueAsString(o);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private <T> T read(String s, Class<T> type) {
    try {
      return json.readValue(s, type);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}

package com.deutschpath.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Loads the official DeutschPath curriculum from {@code classpath:content/*.json} at startup.
 *
 * <ul>
 *   <li>Every row gets a stable UUID derived from its path in the pack ({@code level/module/lesson/
 *       exercise}), so re-importing updates rows in place: student progress, answers and reviews
 *       stay attached.
 *   <li>A lesson is rewritten only when the SHA-256 of its JSON changed.
 *   <li>Localized text is written as {@code {"fr": "…", "en": "…", "ar": "…"}} (or a plain string
 *       when identical in all languages). French goes to the regular column, en/ar to
 *       {@code translations}.
 * </ul>
 *
 * The format is documented in {@code content/README.md}.
 */
@Component
public class ContentImporter {
  private static final Logger log = LoggerFactory.getLogger(ContentImporter.class);
  static final String SOURCE = "pack";
  private static final int MINUTES_PER_PASSAGE = 5;
  private static final List<String> TRANSLATED = List.of("en", "ar");

  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final TransactionTemplate tx;
  private final boolean enabled;

  public ContentImporter(
      JdbcTemplate jdbc,
      ObjectMapper json,
      TransactionTemplate tx,
      @Value("${app.content.import-enabled:true}") boolean enabled) {
    this.jdbc = jdbc;
    this.json = json;
    this.tx = tx;
    this.enabled = enabled;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void importOnStartup() {
    if (!enabled) {
      log.info("Content import disabled (app.content.import-enabled=false).");
      return;
    }
    try {
      Stats stats = importNow();
      if (stats != null) {
        log.info("Content pack imported: {} level(s), {} lesson(s) updated, {} unchanged.",
            stats.levels, stats.updated, stats.unchanged);
      }
    } catch (Exception e) {
      // A broken pack must never stop the API: log loudly, keep the previous content.
      log.error("Content pack import FAILED; previous content kept.", e);
    }
  }

  /**
   * Imports the pack in one transaction (joins the caller's transaction if there is one) and
   * throws on any problem. Returns null when no pack is present.
   */
  Stats importNow() throws IOException {
    Resource course = new PathMatchingResourcePatternResolver().getResource("classpath:content/course.json");
    if (!course.exists()) {
      log.info("No content pack found (classpath:content/course.json).");
      return null;
    }
    Resource[] levels = new PathMatchingResourcePatternResolver().getResources("classpath:content/level-*.json");
    Arrays.sort(levels, Comparator.comparing(r -> String.valueOf(r.getFilename())));
    JsonNode courseNode = read(course);
    List<JsonNode> levelNodes = mergeLevels(levels);
    Stats stats = tx.execute(s -> importPack(courseNode, levelNodes));
    if (stats != null) stats.levels = levelNodes.size();
    return stats;
  }

  /**
   * A level may be split across several files (level-a1-1.json, level-a1-2.json…): files are read
   * in name order and their modules appended to the level of the same "cefr"; level metadata
   * (title, description, position) comes from the first file that has it.
   */
  private List<JsonNode> mergeLevels(Resource[] files) throws IOException {
    Map<String, ObjectNode> byCefr = new LinkedHashMap<>();
    for (Resource r : files) {
      JsonNode n = read(r);
      String cefr = text(n, "cefr");
      ObjectNode level = byCefr.get(cefr);
      if (level == null) {
        level = json.createObjectNode();
        level.put("cefr", cefr);
        level.putArray("modules");
        byCefr.put(cefr, level);
      }
      for (String f : List.of("title", "description", "position")) {
        if (!level.has(f) && n.has(f)) level.set(f, n.get(f));
      }
      ((com.fasterxml.jackson.databind.node.ArrayNode) level.get("modules")).addAll(
          (com.fasterxml.jackson.databind.node.ArrayNode) n.path("modules"));
    }
    List<JsonNode> out = new ArrayList<>(byCefr.values());
    out.sort(Comparator.comparingInt(l -> l.path("position").asInt()));
    mergeExtras(byCefr);
    return out;
  }

  /**
   * extra-*.json adds passages (listening, reading) and words to lessons of the level files, by
   * "module-slug/lesson-slug". A key without a lesson is an error: its content would be lost.
   */
  private void mergeExtras(Map<String, ObjectNode> byCefr) throws IOException {
    Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:content/extra-*.json");
    Arrays.sort(files, Comparator.comparing(r -> String.valueOf(r.getFilename())));
    for (Resource r : files) {
      JsonNode extra = read(r);
      Map<String, ObjectNode> lessons = new HashMap<>();
      for (JsonNode m : byCefr.get(text(extra, "cefr")).path("modules")) {
        for (JsonNode l : m.path("lessons")) lessons.put(text(m, "slug") + "/" + text(l, "slug"), (ObjectNode) l);
      }
      for (var e : extra.path("lessons").properties()) {
        ObjectNode lesson = lessons.get(e.getKey());
        if (lesson == null) throw new IllegalArgumentException(r.getFilename() + ": no lesson " + e.getKey());
        for (String field : List.of("passages", "vocab")) {
          if (!e.getValue().has(field)) continue;
          ((com.fasterxml.jackson.databind.node.ArrayNode) lesson.withArray(field)).addAll(
              (com.fasterxml.jackson.databind.node.ArrayNode) e.getValue().get(field));
        }
      }
    }
  }

  private JsonNode read(Resource r) throws IOException {
    try (InputStream in = r.getInputStream()) {
      return json.readTree(in);
    }
  }

  static final class Stats {
    int levels;
    int updated;
    int unchanged;
  }

  // ------------------------------------------------------------------ import ----------

  Stats importPack(JsonNode course, List<JsonNode> levels) {
    Stats stats = new Stats();
    List<UUID> order = new ArrayList<>();
    String slug = text(course, "slug");
    UUID courseId = id("course", slug);
    Loc title = loc(course.get("title"));
    Loc desc = loc(course.get("description"));
    jdbc.update(
        """
        insert into courses (id, slug, title, description, status, is_sample, translations)
        values (?, ?, ?, ?, 'PUBLISHED', false, ?::jsonb)
        on conflict (id) do update set title = excluded.title, description = excluded.description,
          status = 'PUBLISHED', translations = excluded.translations, updated_at = now()
        """,
        courseId, slug, title.fr, desc.fr, tr(Map.of("title", title, "description", desc)));

    for (JsonNode level : levels) {
      String cefr = text(level, "cefr");
      UUID levelId = id("level", slug, cefr);
      Loc lt = loc(level.get("title"));
      Loc ld = loc(level.get("description"));
      jdbc.update(
          """
          insert into course_levels (id, course_id, cefr_code, title, description, position, status, translations)
          values (?, ?, ?, ?, ?, ?, 'PUBLISHED', ?::jsonb)
          on conflict (id) do update set title = excluded.title, description = excluded.description,
            position = excluded.position, status = 'PUBLISHED', translations = excluded.translations, updated_at = now()
          """,
          levelId, courseId, cefr, lt.fr, ld.fr, level.path("position").asInt(), tr(Map.of("title", lt, "description", ld)));

      int mPos = 0;
      for (JsonNode module : level.path("modules")) {
        mPos++;
        String mSlug = text(module, "slug");
        UUID moduleId = id("module", slug, cefr, mSlug);
        Loc mt = loc(module.get("title"));
        Loc md = loc(module.get("description"));
        jdbc.update(
            """
            insert into modules (id, level_id, slug, title, description, position, status, translations)
            values (?, ?, ?, ?, ?, ?, 'PUBLISHED', ?::jsonb)
            on conflict (id) do update set title = excluded.title, description = excluded.description,
              position = excluded.position, status = 'PUBLISHED', translations = excluded.translations, updated_at = now()
            """,
            moduleId, levelId, mSlug, mt.fr, md.fr, mPos, tr(Map.of("title", mt, "description", md)));

        int lPos = 0;
        for (JsonNode lesson : module.path("lessons")) {
          lPos++;
          String path = slug + "/" + cefr + "/" + mSlug + "/" + text(lesson, "slug");
          order.add(id("lesson", path));
          if (importLesson(path, moduleId, lPos, cefr, lesson)) stats.updated++;
          else stats.unchanged++;
        }
      }
    }
    // Strict order: each lesson requires the previous one (the level exam therefore requires the
    // whole level). Students placed at a higher level skip lower-level prerequisites automatically.
    for (int i = 0; i < order.size(); i++) {
      jdbc.update("delete from lesson_prerequisites where lesson_id = ?", order.get(i));
      if (i > 0) {
        jdbc.update("insert into lesson_prerequisites (lesson_id, prerequisite_id) values (?, ?)", order.get(i), order.get(i - 1));
      }
    }
    if (stats.updated > 0) addNewWordsToDecks();
    return stats;
  }

  /**
   * Words enter a deck when their lesson is completed, so words added to a lesson later would never
   * reach students who had already finished it. They get them too, 15 more per day, not all at once.
   */
  private void addNewWordsToDecks() {
    jdbc.update(
        """
        insert into vocabulary_reviews (user_id, item_id, due_at)
        select user_id, item_id, now() + ((n - 1) / 15) * interval '1 day'
        from (
          select p.user_id, v.id as item_id,
                 row_number() over (partition by p.user_id order by p.completed_at, v.position, v.id) as n
          from lesson_progress p
          join vocabulary_items v on v.lesson_id = p.lesson_id
          where p.status = 'COMPLETED'
            and not exists (select 1 from vocabulary_reviews r where r.user_id = p.user_id and r.item_id = v.id)
        ) missing
        on conflict (user_id, item_id) do nothing
        """);
  }

  /** @return true if the lesson was (re)written */
  private boolean importLesson(String path, UUID moduleId, int position, String cefr, JsonNode l) {
    UUID lessonId = id("lesson", path);
    String checksum = sha256(l.toString() + "|" + position);
    String current = jdbc.query("select content_checksum from lessons where id = ?", (rs, i) -> rs.getString(1), lessonId)
        .stream().findFirst().orElse(null);
    if (checksum.equals(current)) return false;

    Loc title = loc(l.get("title"));
    Loc summary = loc(l.get("summary"));
    Loc explain = loc(l.get("explain"));
    String kind = l.path("kind").asText("LESSON");
    jdbc.update(
        """
        insert into lessons (id, module_id, slug, title, summary, explanation, estimated_minutes, position, status,
                             completion_rule, is_sample, translations, kind, content_source, content_checksum)
        values (?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', 'ASSESSMENT_PASSED', false, ?::jsonb, ?, ?, ?)
        on conflict (id) do update set title = excluded.title, summary = excluded.summary,
          explanation = excluded.explanation, estimated_minutes = excluded.estimated_minutes,
          position = excluded.position, status = 'PUBLISHED', translations = excluded.translations,
          kind = excluded.kind, content_source = excluded.content_source,
          content_checksum = excluded.content_checksum, updated_at = now()
        """,
        lessonId, moduleId, text(l, "slug"), title.fr, summary.fr, explain.fr,
        l.path("min").asInt(15) + MINUTES_PER_PASSAGE * l.path("passages").size(), position,
        tr(Map.of("title", title, "summary", summary, "explanation", explain)), kind, SOURCE, checksum);

    // Objectives (referenced by exercises as "obj": 1-based index).
    List<UUID> objectiveIds = new ArrayList<>();
    Set<UUID> keepObjectives = new HashSet<>();
    int oPos = 0;
    for (JsonNode o : l.path("obj")) {
      oPos++;
      UUID oid = id("objective", path, String.valueOf(oPos));
      Loc d = loc(o.get("d"));
      String code = cefr + "-" + oid.toString().substring(0, 13).toUpperCase() + "-O" + oPos;
      jdbc.update(
          """
          insert into lesson_objectives (id, lesson_id, code, description, skill, position, translations)
          values (?, ?, ?, ?, ?, ?, ?::jsonb)
          on conflict (id) do update set description = excluded.description, skill = excluded.skill,
            position = excluded.position, translations = excluded.translations
          """,
          oid, lessonId, code, d.fr, o.path("skill").asText("GRAMMAR"),
          oPos, tr(Map.of("description", d)));
      objectiveIds.add(oid);
      keepObjectives.add(oid);
    }
    deleteMissing("lesson_objectives", "lesson_id", lessonId, keepObjectives);

    // Resources: videos (YouTube, privacy-enhanced embed) and other links.
    jdbc.update("delete from lesson_resources where lesson_id = ?", lessonId);
    int rPos = 0;
    for (JsonNode v : l.path("video")) {
      rPos++;
      Loc t = loc(v.get("title"));
      String url = v.has("yt") ? "https://www.youtube.com/watch?v=" + text(v, "yt") : text(v, "url");
      jdbc.update(
          """
          insert into lesson_resources (id, lesson_id, type, title, url, provider, position, translations)
          values (?, ?, 'VIDEO', ?, ?, ?, ?, ?::jsonb)
          """,
          id("resource", path, String.valueOf(rPos)), lessonId, t.fr, url, v.path("by").asText(null), rPos,
          tr(Map.of("title", t)));
    }
    for (JsonNode v : l.path("links")) {
      rPos++;
      Loc t = loc(v.get("title"));
      Loc url = loc(v.get("url"));
      jdbc.update(
          """
          insert into lesson_resources (id, lesson_id, type, title, url, provider, position, translations)
          values (?, ?, 'LINK', ?, ?, ?, ?, ?::jsonb)
          """,
          id("resource", path, String.valueOf(rPos)), lessonId, t.fr, url.fr, v.path("by").asText(null), rPos,
          tr(Map.of("title", t, "url", url)));
    }

    // Examples.
    jdbc.update("delete from lesson_examples where lesson_id = ?", lessonId);
    int ePos = 0;
    for (JsonNode e : l.path("ex")) {
      ePos++;
      Loc note = loc(e.get("note"));
      jdbc.update(
          """
          insert into lesson_examples (id, lesson_id, german, translation_fr, translation_ar, translation_en, note, position, translations)
          values (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
          """,
          id("example", path, String.valueOf(ePos)), lessonId, text(e, "de"), e.path("fr").asText(null),
          e.path("ar").asText(null), e.path("en").asText(null), note.fr, ePos, tr(Map.of("note", note)));
    }

    // Vocabulary (stable ids keep each student's spaced-repetition state).
    Set<UUID> keepVocab = new HashSet<>();
    int wPos = 0;
    for (JsonNode w : l.path("vocab")) {
      UUID vid = id("vocab", path, text(w, "de"));
      keepVocab.add(vid);
      Loc exTr = loc(w.get("exTr"));
      jdbc.update(
          """
          insert into vocabulary_items (id, lesson_id, german, article, plural, part_of_speech, translation_fr,
                                        translation_ar, translation_en, example_de, example_translation, cefr_level,
                                        position, is_sample, translations)
          values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, ?::jsonb)
          on conflict (id) do update set article = excluded.article, plural = excluded.plural,
            part_of_speech = excluded.part_of_speech, translation_fr = excluded.translation_fr,
            translation_ar = excluded.translation_ar, translation_en = excluded.translation_en,
            example_de = excluded.example_de, example_translation = excluded.example_translation,
            cefr_level = excluded.cefr_level, position = excluded.position, translations = excluded.translations
          """,
          vid, lessonId, text(w, "de"), w.path("art").asText(null), w.path("pl").asText(null),
          w.path("pos").asText("NOUN"), text(w, "fr"), w.path("ar").asText(null), w.path("en").asText(null),
          w.path("exDe").asText(null), exTr.fr, cefr, ++wPos, tr(Map.of("exampleTranslation", exTr)));
    }
    deleteMissing("vocabulary_items", "lesson_id", lessonId, keepVocab);

    // Passages: listening clips and reading texts. Their questions follow the lesson's own practice
    // exercises, or the exam's own questions.
    boolean exam = "EXAM".equals(kind);
    Set<UUID> keepPassages = new HashSet<>();
    int pPos = 0;
    for (JsonNode p : l.path("passages")) {
      pPos++;
      UUID pid = id("passage", path, String.valueOf(pPos));
      keepPassages.add(pid);
      Loc t = loc(p.get("title"));
      jdbc.update(
          """
          insert into lesson_passages (id, lesson_id, kind, title, german, audio_url, position, translations)
          values (?, ?, ?, ?, ?, ?, ?, ?::jsonb)
          on conflict (id) do update set kind = excluded.kind, title = excluded.title, german = excluded.german,
            audio_url = excluded.audio_url, position = excluded.position, translations = excluded.translations
          """,
          pid, lessonId, text(p, "kind"), t.fr, text(p, "text"), p.path("audio").asText(null), pPos,
          tr(Map.of("title", t)));
    }

    // Practice exercises.
    Set<UUID> keepExercises = new HashSet<>();
    int xPos = 0;
    for (JsonNode x : l.path("practice")) {
      xPos++;
      keepExercises.add(upsertExercise(id("exercise", path, "p" + xPos), lessonId, null, xPos, x, objectiveIds, null));
    }
    if (!exam) importPassageQuestions(path, l, lessonId, null, xPos, objectiveIds, keepExercises);

    // Lesson check (assessment).
    JsonNode check = l.get("check");
    UUID assessmentId = id("assessment", path);
    if (check != null) {
      Loc ct = loc(check.get("title"));
      if (ct.fr == null) ct = title.prefixed("Contrôle : ", "Check: ", "امتحان: ");
      jdbc.update(
          """
          insert into assessments (id, lesson_id, title, passing_score, translations)
          values (?, ?, ?, ?, ?::jsonb)
          on conflict (id) do update set title = excluded.title, passing_score = excluded.passing_score,
            translations = excluded.translations, updated_at = now()
          """,
          assessmentId, lessonId, ct.fr, check.path("pass").asInt("EXAM".equals(kind) ? 70 : 75), tr(Map.of("title", ct)));
      int qPos = 0;
      for (JsonNode x : check.path("q")) {
        qPos++;
        keepExercises.add(upsertExercise(id("exercise", path, "c" + qPos), null, assessmentId, qPos, x, objectiveIds, null));
      }
      if (exam) importPassageQuestions(path, l, null, assessmentId, qPos, objectiveIds, keepExercises);
    }
    List<UUID> existing = jdbc.query(
        "select id from exercises where lesson_id = ? or assessment_id = ?", (rs, i) -> rs.getObject(1, UUID.class),
        lessonId, assessmentId);
    for (UUID e : existing) if (!keepExercises.contains(e)) jdbc.update("delete from exercises where id = ?", e);
    deleteMissing("lesson_passages", "lesson_id", lessonId, keepPassages);
    return true;
  }

  /** Ids depend on the passage and question numbers only, so adding practice exercises never moves them. */
  private void importPassageQuestions(
      String path, JsonNode lesson, UUID lessonId, UUID assessmentId, int position, List<UUID> objectives, Set<UUID> keep) {
    int p = 0;
    for (JsonNode passage : lesson.path("passages")) {
      p++;
      UUID passageId = id("passage", path, String.valueOf(p));
      int q = 0;
      for (JsonNode x : passage.path("q")) {
        q++;
        keep.add(upsertExercise(
            id("exercise", path, "t" + p + "q" + q), lessonId, assessmentId, ++position, x, objectives, passageId));
      }
    }
  }

  // ------------------------------------------------------------------ exercises -------

  private UUID upsertExercise(UUID id, UUID lessonId, UUID assessmentId, int position, JsonNode x, List<UUID> objectives, UUID passageId) {
    String type = switch (x.path("t").asText()) {
      case "mc" -> "MULTIPLE_CHOICE";
      case "tf" -> "TRUE_FALSE";
      case "fill" -> "FILL_BLANK";
      case "order" -> "SENTENCE_ORDER";
      case "match" -> "MATCHING";
      case "tr" -> "TRANSLATION";
      case "short" -> "SHORT_ANSWER";
      default -> throw new IllegalArgumentException("Unknown exercise type '" + x.path("t").asText() + "' at " + id);
    };
    Loc q = loc(x.get("q"));
    Loc why = loc(x.get("why"));
    Loc hint = loc(x.get("hint"));
    // Comprehension questions have no objective: they must not count towards a grammar objective.
    int obj = x.path("obj").asInt(passageId == null ? 1 : 0);
    UUID objectiveId = obj >= 1 && obj <= objectives.size() ? objectives.get(obj - 1) : null;

    ObjectNode config = json.createObjectNode();
    switch (type) {
      case "FILL_BLANK" -> {
        var blanks = config.putArray("blanks");
        for (JsonNode accepted : x.path("ans")) {
          var arr = blanks.addObject().putArray("accepted");
          if (accepted.isArray()) accepted.forEach(a -> arr.add(a.asText()));
          else arr.add(accepted.asText());
        }
      }
      case "TRANSLATION" -> {
        var arr = config.putArray("accepted");
        x.path("ans").forEach(a -> arr.add(a.asText()));
      }
      case "SHORT_ANSWER" -> {
        if (x.has("sample")) config.put("sampleAnswer", x.get("sample").asText());
        if (x.has("rubric")) config.put("rubric", x.get("rubric").asText());
        if (x.has("ans")) {
          var arr = config.putArray("accepted");
          x.path("ans").forEach(a -> arr.add(a.asText()));
        }
      }
      default -> {}
    }
    jdbc.update(
        """
        insert into exercises (id, lesson_id, assessment_id, type, prompt, instructions, config, explanation,
                               objective_id, skill, error_tag, points, position, translations, passage_id)
        values (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
        on conflict (id) do update set type = excluded.type, prompt = excluded.prompt,
          instructions = excluded.instructions, config = excluded.config, explanation = excluded.explanation,
          objective_id = excluded.objective_id, skill = excluded.skill, error_tag = excluded.error_tag,
          points = excluded.points, position = excluded.position, translations = excluded.translations,
          passage_id = excluded.passage_id, updated_at = now()
        """,
        id, lessonId, assessmentId, type, q.fr, hint.fr, config.toString(), why.fr, objectiveId,
        x.path("skill").asText("GRAMMAR"), x.path("tag").asText(null), x.path("pts").asInt(1), position,
        tr(Map.of("prompt", q, "explanation", why, "instructions", hint)), passageId);

    // Options are rewritten with stable ids (answers reference the exercise, not the option).
    jdbc.update("delete from exercise_options where exercise_id = ?", id);
    int pos = 0;
    switch (type) {
      case "MULTIPLE_CHOICE" -> {
        int ok = x.path("ok").asInt(0);
        for (JsonNode o : x.path("opts")) {
          Loc label = loc(o);
          option(id, ++pos, label, pos - 1 == ok, null, null);
        }
      }
      case "TRUE_FALSE" -> {
        boolean ok = x.path("ok").asBoolean();
        option(id, ++pos, new Loc("Vrai", "True", "صحيح"), ok, null, null);
        option(id, ++pos, new Loc("Faux", "False", "غالط"), !ok, null, null);
      }
      case "SENTENCE_ORDER" -> {
        for (JsonNode w : x.path("words")) option(id, ++pos, new Loc(w.asText(), null, null), false, null, null);
      }
      case "MATCHING" -> {
        int k = 0;
        for (JsonNode pair : x.path("pairs")) {
          k++;
          option(id, ++pos, loc(pair.get(0)), false, "LEFT", "k" + k);
          option(id, ++pos, loc(pair.get(1)), false, "RIGHT", "k" + k);
        }
      }
      default -> {}
    }
    return id;
  }

  private void option(UUID exerciseId, int position, Loc label, boolean correct, String side, String key) {
    jdbc.update(
        """
        insert into exercise_options (id, exercise_id, label, is_correct, position, side, match_key, translations)
        values (?, ?, ?, ?, ?, ?, ?, ?::jsonb)
        """,
        id("option", exerciseId.toString(), String.valueOf(position)), exerciseId, label.fr, correct, position, side, key,
        tr(Map.of("label", label)));
  }

  // ------------------------------------------------------------------ helpers ---------

  /** Localized text: fr is the source; en/ar optional. */
  record Loc(String fr, String en, String ar) {
    Loc prefixed(String pFr, String pEn, String pAr) {
      return new Loc(fr == null ? null : pFr + fr, en == null ? null : pEn + en, ar == null ? null : pAr + ar);
    }
  }

  static Loc loc(JsonNode n) {
    if (n == null || n.isNull()) return new Loc(null, null, null);
    if (n.isTextual()) return new Loc(n.asText(), null, null);
    return new Loc(
        n.path("fr").asText(null), n.path("en").asText(null), n.path("ar").asText(null));
  }

  /** {"en": {field: …}, "ar": {…}} for the non-French languages present. */
  String tr(Map<String, Loc> fields) {
    Map<String, Map<String, String>> out = new LinkedHashMap<>();
    for (String lang : TRANSLATED) {
      Map<String, String> m = new LinkedHashMap<>();
      new java.util.TreeMap<>(fields).forEach((field, loc) -> {
        String v = "en".equals(lang) ? loc.en() : loc.ar();
        if (v != null && !v.isBlank()) m.put(field, v);
      });
      if (!m.isEmpty()) out.put(lang, m);
    }
    try {
      return json.writeValueAsString(out);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private void deleteMissing(String table, String fk, UUID owner, Set<UUID> keep) {
    List<UUID> ids = jdbc.query("select id from " + table + " where " + fk + " = ?", (rs, i) -> rs.getObject(1, UUID.class), owner);
    for (UUID id : ids) if (!keep.contains(id)) jdbc.update("delete from " + table + " where id = ?", id);
  }

  static UUID id(String... parts) {
    return UUID.nameUUIDFromBytes(("deutschpath:" + String.join("/", parts)).getBytes(StandardCharsets.UTF_8));
  }

  private static String text(JsonNode n, String field) {
    JsonNode v = n.get(field);
    if (v == null || v.isNull() || v.asText().isBlank()) {
      throw new IllegalArgumentException("Missing '" + field + "' in " + n.toString().substring(0, Math.min(120, n.toString().length())));
    }
    return v.asText();
  }

  private static String sha256(String s) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  @SuppressWarnings("unused")
  private static Map<String, Object> unused() {
    return new HashMap<>();
  }
}

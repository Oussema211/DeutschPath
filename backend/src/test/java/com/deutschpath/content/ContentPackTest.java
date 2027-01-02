package com.deutschpath.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Structural checks of the official content pack, so a broken lesson never reaches students:
 * every text has fr/en/ar, every exercise is answerable (fill-in blanks match their answers in
 * every language, choice indexes exist, matching pairs are complete), every lesson has a check,
 * every level ends with an exam, slugs are unique.
 */
class ContentPackTest {
  private static final List<String> LANGS = List.of("fr", "en", "ar");
  private static final Pattern BLANK = Pattern.compile("_{2,}");
  /** Allowed by vocabulary_items_pos_ck. */
  private static final Set<String> POS =
      Set.of("NOUN", "VERB", "ADJECTIVE", "ADVERB", "PHRASE", "PRONOUN", "PREPOSITION", "NUMBER", "OTHER");
  /** Present in the repository, absent when only the backend folder is built (Docker). */
  private static final java.nio.file.Path WEB = java.nio.file.Path.of("..", "frontend", "public");
  private final ObjectMapper json = new ObjectMapper();
  private final List<String> errors = new ArrayList<>();

  @Test
  void contentPackIsComplete() throws Exception {
    PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    assertThat(resolver.getResource("classpath:content/course.json").exists()).isTrue();
    Resource[] files = resolver.getResources("classpath:content/level-*.json");
    assertThat(files).isNotEmpty();

    Set<String> slugs = new HashSet<>();
    Set<String> levelsWithExam = new HashSet<>();
    Set<String> levels = new HashSet<>();
    int lessons = 0;
    for (Resource f : files) {
      JsonNode level = json.readTree(f.getInputStream());
      String cefr = level.path("cefr").asText();
      levels.add(cefr);
      for (JsonNode module : level.path("modules")) {
        localized(module.get("title"), f.getFilename() + "/" + module.path("slug").asText() + ".title");
        for (JsonNode lesson : module.path("lessons")) {
          lessons++;
          String where = f.getFilename() + "/" + module.path("slug").asText() + "/" + lesson.path("slug").asText();
          if (!slugs.add(cefr + "/" + module.path("slug").asText() + "/" + lesson.path("slug").asText())) {
            errors.add(where + ": duplicate slug");
          }
          if ("EXAM".equals(lesson.path("kind").asText())) levelsWithExam.add(cefr);
          for (String field : List.of("title", "summary", "explain")) localized(lesson.get(field), where + "." + field);
          int objectives = lesson.path("obj").size();
          int i = 0;
          for (JsonNode x : lesson.path("practice")) exercise(x, where + ".p" + (++i), objectives);
          JsonNode check = lesson.get("check");
          if (check == null || check.path("q").isEmpty()) errors.add(where + ": no lesson check");
          else {
            i = 0;
            for (JsonNode x : check.path("q")) exercise(x, where + ".c" + (++i), objectives);
          }
          for (JsonNode w : lesson.path("vocab")) {
            String art = w.path("art").asText(null);
            if (art != null && !Set.of("der", "die", "das").contains(art)) errors.add(where + ": vocab article '" + art + "'");
            if (!POS.contains(w.path("pos").asText())) errors.add(where + ": vocab part of speech '" + w.path("pos").asText() + "'");
            if (w.path("de").asText("").length() > 160) errors.add(where + ": vocab word too long");
          }
          for (JsonNode v : lesson.path("video")) {
            if (!v.path("yt").asText("").matches("[A-Za-z0-9_-]{11}")) errors.add(where + ": invalid YouTube id");
            resource(v, where + ".video");
          }
          // Theme lessons teach with their own listening and reading instead of a video.
          boolean ownPassages = !lesson.path("passages").isEmpty();
          if (ownPassages) passages(lesson, where, WEB);
          if (!"EXAM".equals(lesson.path("kind").asText()) && lesson.path("video").isEmpty() && !ownPassages) {
            errors.add(where + ": no video and no passages");
          }
          if (lesson.path("links").isEmpty()) errors.add(where + ": no links to go further");
          for (JsonNode v : lesson.path("links")) {
            resource(v, where + ".links");
            JsonNode url = v.path("url");
            for (JsonNode u : url.isObject() ? url : List.of(url)) {
              if (!u.asText("").matches("https://[!-~]+")) errors.add(where + ": invalid link " + u);
            }
            if (url.isObject() && !url.hasNonNull("fr")) errors.add(where + ": localized link without fr");
          }
        }
      }
    }
    for (String cefr : levels) if (!levelsWithExam.contains(cefr)) errors.add(cefr + ": level has no EXAM lesson");
    assertThat(lessons).isGreaterThan(0);
    assertThat(errors).as("content pack problems").isEmpty();
  }

  /** extra-*.json: passages and words added to existing lessons. */
  @Test
  void extrasAreCompleteAndTheirAudioExists() throws Exception {
    PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    Set<String> lessons = new HashSet<>();
    Set<String> words = new HashSet<>();
    for (Resource f : resolver.getResources("classpath:content/level-*.json")) {
      JsonNode level = json.readTree(f.getInputStream());
      for (JsonNode m : level.path("modules")) {
        for (JsonNode l : m.path("lessons")) {
          String key = level.path("cefr").asText() + "/" + m.path("slug").asText() + "/" + l.path("slug").asText();
          lessons.add(key);
          l.path("vocab").forEach(w -> words.add(key + w.path("de").asText()));
        }
      }
    }
    java.nio.file.Path web = WEB;
    Resource[] files = resolver.getResources("classpath:content/extra-*.json");
    assertThat(files).isNotEmpty();
    for (Resource f : files) {
      JsonNode extra = json.readTree(f.getInputStream());
      for (var e : extra.path("lessons").properties()) {
        String where = extra.path("cefr").asText() + "/" + e.getKey();
        if (!lessons.contains(where)) errors.add(where + ": no such lesson");
        passages(e.getValue(), where, web);
        for (JsonNode w : e.getValue().path("vocab")) {
          String de = w.path("de").asText();
          if (!words.add(where + de)) errors.add(where + ": word twice: " + de);
          if (!POS.contains(w.path("pos").asText())) errors.add(where + ": part of speech of " + de);
          for (String lang : LANGS) if (w.path(lang).asText("").isBlank()) errors.add(where + ": " + de + " without " + lang);
        }
      }
    }
    assertThat(errors).as("extra content problems").isEmpty();
  }

  /** Listening and reading of a lesson: text, questions of the right skill, an existing audio file. */
  private void passages(JsonNode lesson, String where, java.nio.file.Path web) {
    Set<String> kinds = new HashSet<>();
    int p = 0;
    for (JsonNode passage : lesson.path("passages")) {
      String at = where + ".t" + (++p);
      String kind = passage.path("kind").asText();
      kinds.add(kind);
      localized(passage.get("title"), at + ".title");
      if (passage.path("text").asText("").isBlank()) errors.add(at + ": no text");
      if (passage.path("q").size() < 2) errors.add(at + ": fewer than 2 questions");
      int q = 0;
      for (JsonNode x : passage.path("q")) {
        exercise(x, at + "q" + (++q), 0);
        if (!kind.equals(x.path("skill").asText())) errors.add(at + "q" + q + ": skill is not " + kind);
      }
      if ("LISTENING".equals(kind)) audio(passage, at, web);
    }
    if (!kinds.containsAll(Set.of("LISTENING", "READING"))) errors.add(where + ": needs listening and reading");
  }

  private void audio(JsonNode n, String at, java.nio.file.Path web) {
    String audio = n.path("audio").asText("");
    if (!audio.matches("/audio/[a-z0-9]+/[a-z0-9-]+\\.mp3")) errors.add(at + ": invalid audio '" + audio + "'");
    else if (java.nio.file.Files.isDirectory(web) && !java.nio.file.Files.isRegularFile(web.resolve(audio.substring(1)))) {
      errors.add(at + ": missing file " + audio + " (run tools/audio/make_audio.py)");
    }
  }

  /** mock-*.json: number of questions per part, answer keys, audio, 100 points for writing and speaking. */
  @Test
  void mockExamsAreComplete() throws Exception {
    java.util.Map<String, List<Integer>> counts = java.util.Map.of(
        "B1/LESEN", List.of(6, 6, 7, 7, 4), "B1/HOEREN", List.of(10, 5, 7, 8),
        "B2/LESEN", List.of(9, 6, 6, 6, 3), "B2/HOEREN", List.of(10, 6, 6, 8));
    Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:content/mock-*.json");
    assertThat(files).hasSizeGreaterThanOrEqualTo(4);
    for (Resource f : files) {
      JsonNode exam = json.readTree(f.getInputStream());
      String slug = exam.path("slug").asText();
      localized(exam.get("title"), slug + ".title");
      assertThat(exam.path("modules").findValuesAsText("skill")).containsExactly("LESEN", "HOEREN", "SCHREIBEN", "SPRECHEN");
      for (JsonNode m : exam.path("modules")) {
        String where = slug + "/" + m.path("skill").asText();
        List<Integer> expected = counts.get(exam.path("cefr").asText() + "/" + m.path("skill").asText());
        List<Integer> found = new ArrayList<>();
        int points = 0;
        for (JsonNode p : m.path("parts")) {
          found.add(p.path("questions").size());
          points += p.path("points").asInt();
          if (p.path("instructions").asText().isBlank()) errors.add(where + ": no instructions");
          if (expected == null && p.path("model").isEmpty()) errors.add(where + ": no model answer");
          for (JsonNode b : p.path("blocks")) if (p.has("plays")) audio(b, where, WEB);
          for (JsonNode q : p.path("questions")) {
            JsonNode options = q.has("options") ? q.get("options") : p.path("options");
            if (!options.findValuesAsText("key").contains(q.path("answer").asText())) {
              errors.add(where + ": no such answer for " + q.path("question").asText());
            }
            if (q.path("block").asInt(-1) >= p.path("blocks").size()) errors.add(where + ": no such block");
          }
        }
        if (expected != null && !expected.equals(found)) errors.add(where + ": questions per part " + found);
        if (expected == null && points != 100) errors.add(where + ": " + points + " points");
      }
    }
    assertThat(errors).as("mock exam problems").isEmpty();
  }

  /** Column limits of lesson_resources. */
  private void resource(JsonNode v, String where) {
    localized(v.get("title"), where + ".title");
    for (JsonNode t : v.path("title")) if (t.asText().length() > 160) errors.add(where + ": title too long");
    String by = v.path("by").asText("");
    if (by.isBlank() || by.length() > 40) errors.add(where + ": missing or too long source name");
  }

  private void exercise(JsonNode x, String where, int objectives) {
    String t = x.path("t").asText();
    if (x.hasNonNull("tag") && !com.deutschpath.dashboard.ErrorTagLabels.hasLabel(x.get("tag").asText())) {
      errors.add(where + ": error tag '" + x.get("tag").asText() + "' has no label in ErrorTagLabels");
    }
    localized(x.get("q"), where + ".q");
    localized(x.get("why"), where + ".why");
    if (x.has("obj") && (x.get("obj").asInt() < 1 || x.get("obj").asInt() > Math.max(objectives, 1))) {
      errors.add(where + ": objective out of range");
    }
    switch (t) {
      case "mc" -> {
        int n = x.path("opts").size();
        if (n < 2) errors.add(where + ": fewer than 2 options");
        int ok = x.path("ok").asInt(-1);
        if (ok < 0 || ok >= n) errors.add(where + ": correct option index out of range");
        x.path("opts").forEach(o -> localized(o, where + ".opt"));
      }
      case "tf" -> {
        if (!x.path("ok").isBoolean()) errors.add(where + ": true/false answer must be a boolean");
      }
      case "fill" -> {
        int answers = x.path("ans").size();
        if (answers == 0) errors.add(where + ": no answers");
        for (String lang : LANGS) {
          int blanks = count(text(x.get("q"), lang));
          if (blanks != answers) errors.add(where + ": " + blanks + " blanks in " + lang + " but " + answers + " answers");
        }
      }
      case "order" -> {
        if (x.path("words").size() < 2) errors.add(where + ": fewer than 2 words");
      }
      case "match" -> {
        if (x.path("pairs").size() < 2) errors.add(where + ": fewer than 2 pairs");
        x.path("pairs").forEach(p -> {
          if (p.size() != 2) errors.add(where + ": pair without 2 sides");
          p.forEach(side -> localized(side, where + ".pair"));
        });
      }
      case "tr" -> {
        if (x.path("ans").isEmpty()) errors.add(where + ": no accepted translation");
      }
      case "short" -> {
        if (!x.has("rubric") && !x.has("sample")) errors.add(where + ": free answer without rubric or sample");
      }
      default -> errors.add(where + ": unknown exercise type '" + t + "'");
    }
  }

  /** Plain strings are the same in every language (German, numbers); objects need fr, en, ar. */
  private void localized(JsonNode n, String where) {
    if (n == null || n.isNull()) {
      errors.add(where + ": missing");
      return;
    }
    if (n.isTextual()) return;
    for (String lang : LANGS) {
      if (n.path(lang).asText("").isBlank()) errors.add(where + ": missing " + lang);
    }
  }

  private static String text(JsonNode n, String lang) {
    if (n == null) return "";
    return n.isTextual() ? n.asText() : n.path(lang).asText("");
  }

  private static int count(String s) {
    Matcher m = BLANK.matcher(s);
    int c = 0;
    while (m.find()) c++;
    return c;
  }
}

package com.deutschpath.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Builds correct or wrong answers for seeded exercises by reading the answer key from the DB. */
public final class Answers {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public Answers(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  public Map<String, Object> build(UUID exerciseId, boolean correct) throws Exception {
    Map<String, Object> ex = jdbc.queryForMap("select type, config::text as config from exercises where id = ?", exerciseId);
    String type = (String) ex.get("type");
    JsonNode config = json.readTree((String) ex.get("config"));
    List<Map<String, Object>> opts = jdbc.queryForList(
        "select id, is_correct, position, side, match_key from exercise_options where exercise_id = ? order by position, side", exerciseId);
    return switch (type) {
      case "MULTIPLE_CHOICE", "TRUE_FALSE" -> Map.of("optionIds", List.of(opts.stream()
          .filter(o -> (Boolean) o.get("is_correct") == correct).findFirst().orElseThrow().get("id").toString()));
      case "FILL_BLANK" -> {
        List<String> blanks = new ArrayList<>();
        config.get("blanks").forEach(b -> blanks.add(correct ? b.get("accepted").get(0).asText() : "falsch"));
        yield Map.of("blanks", blanks);
      }
      case "TRANSLATION" -> Map.of("text", correct ? config.get("accepted").get(0).asText() : "Das ist falsch");
      case "SHORT_ANSWER" -> Map.of("text", "Ich wohne in Sfax.");
      case "SENTENCE_ORDER" -> {
        List<String> order = new ArrayList<>(opts.stream().map(o -> o.get("id").toString()).toList());
        if (!correct) Collections.reverse(order);
        yield Map.of("order", order);
      }
      case "MATCHING" -> {
        List<Map<String, Object>> left = opts.stream().filter(o -> "LEFT".equals(o.get("side"))).toList();
        List<Map<String, Object>> right = opts.stream().filter(o -> "RIGHT".equals(o.get("side"))).toList();
        List<Map<String, String>> pairs = new ArrayList<>();
        for (int i = 0; i < left.size(); i++) {
          Object key = left.get(i).get("match_key");
          Map<String, Object> r = correct
              ? right.stream().filter(x -> key.equals(x.get("match_key"))).findFirst().orElseThrow()
              : right.get((i + 1) % right.size());
          pairs.add(Map.of("left", left.get(i).get("id").toString(), "right", r.get("id").toString()));
        }
        yield Map.of("pairs", pairs);
      }
      default -> throw new IllegalArgumentException(type);
    };
  }

  public List<Map<String, Object>> assessment(UUID assessmentId, boolean correct) throws Exception {
    List<Map<String, Object>> out = new ArrayList<>();
    for (UUID id : jdbc.queryForList("select id from exercises where assessment_id = ? order by position", UUID.class, assessmentId)) {
      out.add(Map.of("exerciseId", id.toString(), "answer", build(id, correct)));
    }
    return out;
  }
}

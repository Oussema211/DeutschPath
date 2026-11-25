package com.deutschpath.ai;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tiny builder for the JSON Schema subset the providers enforce (type, properties, required,
 * enum, items, minItems/maxItems, minimum/maximum), plus helpers to read validated output.
 */
public final class Schema {
  private Schema() {}

  /** Object whose listed properties are all required (keeps model output predictable). */
  public static Map<String, Object> object(Map<String, Object> properties) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("type", "object");
    m.put("properties", properties);
    m.put("required", new ArrayList<>(properties.keySet()));
    m.put("additionalProperties", false);
    return m;
  }

  public static Map<String, Object> props(Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
    return m;
  }

  public static Map<String, Object> string(String description) {
    return Map.of("type", "string", "description", description);
  }

  public static Map<String, Object> nullableString(String description) {
    return Map.of("type", List.of("string", "null"), "description", description);
  }

  public static Map<String, Object> bool(String description) {
    return Map.of("type", "boolean", "description", description);
  }

  public static Map<String, Object> integer(int min, int max, String description) {
    return Map.of("type", "integer", "minimum", min, "maximum", max, "description", description);
  }

  public static Map<String, Object> nullableInteger(int min, int max, String description) {
    return Map.of("type", List.of("integer", "null"), "minimum", min, "maximum", max, "description", description);
  }

  public static Map<String, Object> number(double min, double max, String description) {
    return Map.of("type", "number", "minimum", min, "maximum", max, "description", description);
  }

  public static Map<String, Object> enumOf(Collection<String> values, String description) {
    return Map.of("type", "string", "enum", List.copyOf(values), "description", description);
  }

  /**
   * maxItems is NOT sent as a schema constraint: Gemini compiles the schema into a decoding grammar,
   * and bounded arrays of objects (e.g. 25 writing errors with enums) exceed its state limit
   * ("too many states for serving", HTTP 400). The bound is a description hint for the model and is
   * enforced when reading the answer ({@link #list} truncates to the same maximum).
   */
  public static Map<String, Object> array(Map<String, Object> items, int minItems, int maxItems) {
    return Map.of(
        "type", "array",
        "items", items,
        "minItems", minItems,
        "description", "at most " + maxItems + " items");
  }

  // ---------------------------------------------------------------- reading helpers -----

  public static String text(JsonNode n, String field, int maxLen) {
    JsonNode v = n.get(field);
    if (v == null || !v.isTextual()) throw new AiGateway.InvalidOutput("missing " + field);
    String s = v.asText().strip();
    return s.length() > maxLen ? s.substring(0, maxLen) : s;
  }

  public static String optText(JsonNode n, String field, int maxLen) {
    JsonNode v = n.get(field);
    if (v == null || v.isNull()) return null;
    if (!v.isTextual()) throw new AiGateway.InvalidOutput("bad " + field);
    String s = v.asText().strip();
    if (s.isEmpty()) return null;
    return s.length() > maxLen ? s.substring(0, maxLen) : s;
  }

  public static int integer(JsonNode n, String field, int min, int max) {
    JsonNode v = n.get(field);
    if (v == null || !v.canConvertToInt()) throw new AiGateway.InvalidOutput("missing " + field);
    int i = v.asInt();
    if (i < min || i > max) throw new AiGateway.InvalidOutput(field + " out of range");
    return i;
  }

  public static Integer optInteger(JsonNode n, String field, int min, int max) {
    JsonNode v = n.get(field);
    if (v == null || v.isNull()) return null;
    return integer(n, field, min, max);
  }

  public static double number(JsonNode n, String field, double min, double max) {
    JsonNode v = n.get(field);
    if (v == null || !v.isNumber()) throw new AiGateway.InvalidOutput("missing " + field);
    double d = v.asDouble();
    if (d < min || d > max) throw new AiGateway.InvalidOutput(field + " out of range");
    return d;
  }

  public static boolean bool(JsonNode n, String field) {
    JsonNode v = n.get(field);
    if (v == null || !v.isBoolean()) throw new AiGateway.InvalidOutput("missing " + field);
    return v.asBoolean();
  }

  public static String oneOf(JsonNode n, String field, Collection<String> allowed) {
    String s = text(n, field, 80);
    if (!allowed.contains(s)) throw new AiGateway.InvalidOutput(field + " not allowed");
    return s;
  }

  public static List<JsonNode> list(JsonNode n, String field, int max) {
    JsonNode v = n.get(field);
    if (v == null || !v.isArray()) throw new AiGateway.InvalidOutput("missing " + field);
    List<JsonNode> out = new ArrayList<>();
    v.forEach(x -> {
      if (out.size() < max) out.add(x);
    });
    return out;
  }

  public static List<String> strings(JsonNode n, String field, int max, int maxLen) {
    List<String> out = new ArrayList<>();
    for (JsonNode x : list(n, field, max)) {
      if (x.isTextual() && !x.asText().isBlank()) {
        String s = x.asText().strip();
        out.add(s.length() > maxLen ? s.substring(0, maxLen) : s);
      }
    }
    return out;
  }
}

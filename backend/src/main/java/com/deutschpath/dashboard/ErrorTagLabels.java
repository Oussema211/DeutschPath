package com.deutschpath.dashboard;

import java.util.Map;

/** Student-readable names for error tags set by teachers on exercises. */
public final class ErrorTagLabels {
  private ErrorTagLabels() {}

  private static final Map<String, String> LABELS = Map.ofEntries(
      Map.entry("greeting_time_of_day", "Choisir la salutation selon l'heure"),
      Map.entry("formal_informal", "Tutoiement / vouvoiement (du / Sie)"),
      Map.entry("verb_position_v2", "Place du verbe (2e position)"),
      Map.entry("preposition_aus", "Préposition « aus » (origine)"),
      Map.entry("number_spelling", "Orthographe des nombres"),
      Map.entry("number_recognition", "Reconnaître les nombres"),
      Map.entry("verb_ending_du", "Terminaison du verbe avec « du »"),
      Map.entry("verb_ending_3sg", "Terminaison du verbe avec « er/sie/es »"),
      Map.entry("verb_ending_plural", "Terminaisons du pluriel (wir/ihr/sie)"),
      Map.entry("article_gender", "Genre des noms (der/die/das)"),
      Map.entry("article_plural", "Article au pluriel"));

  public static String label(String tag) {
    String known = LABELS.get(tag);
    if (known != null) return known;
    String human = tag.replace('_', ' ').trim();
    return human.isEmpty() ? tag : Character.toUpperCase(human.charAt(0)) + human.substring(1);
  }
}

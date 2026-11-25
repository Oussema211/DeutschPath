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
      Map.entry("article_plural", "Article au pluriel"),
      // Categories the AI may assign (writing, speaking, generated practice). Closed list:
      // the model chooses from these and never invents tags.
      Map.entry("word_order", "Ordre des mots"),
      Map.entry("verb_position_subordinate", "Verbe à la fin (subordonnée)"),
      Map.entry("verb_conjugation", "Conjugaison du verbe"),
      Map.entry("separable_verb", "Verbes à particule séparable"),
      Map.entry("modal_verb", "Verbes de modalité"),
      Map.entry("tense_perfekt", "Passé composé (Perfekt)"),
      Map.entry("tense_praeteritum", "Prétérit (Präteritum)"),
      Map.entry("case_nominative", "Nominatif"),
      Map.entry("case_accusative", "Accusatif"),
      Map.entry("case_dative", "Datif"),
      Map.entry("case_genitive", "Génitif"),
      Map.entry("adjective_ending", "Terminaisons des adjectifs"),
      Map.entry("preposition_choice", "Choix de la préposition"),
      Map.entry("noun_plural", "Pluriel des noms"),
      Map.entry("noun_capitalization", "Majuscule des noms"),
      Map.entry("pronoun", "Pronoms"),
      Map.entry("negation", "Négation (nicht / kein)"),
      Map.entry("spelling", "Orthographe"),
      Map.entry("punctuation", "Ponctuation"),
      Map.entry("vocabulary_choice", "Choix du vocabulaire"),
      Map.entry("register", "Registre (formel / informel)"),
      Map.entry("pronunciation_vowels", "Prononciation des voyelles (ä, ö, ü, longues/courtes)"),
      Map.entry("pronunciation_consonants", "Prononciation des consonnes (ch, r, z, w…)"),
      Map.entry("pronunciation_stress", "Accent tonique et intonation"));

  /**
   * Finer tags used by the official content pack (A0/A1 exercises). Labelled for students, but not
   * offered to the AI, whose categories stay the closed list above.
   */
  private static final Map<String, String> CONTENT_LABELS = Map.ofEntries(
      Map.entry("greeting_time", "Choisir la salutation selon l'heure"),
      Map.entry("register_formal", "Tutoiement / vouvoiement (du / Sie)"),
      Map.entry("preposition_aus_in", "Prépositions « aus » et « in »"),
      Map.entry("number_order", "Ordre des chiffres (einundzwanzig)"),
      Map.entry("time_preposition", "Prépositions de temps (am, um, im)"),
      Map.entry("time_halb", "Dire l'heure avec « halb »"),
      Map.entry("verb_sein", "Conjugaison de « sein »"),
      Map.entry("verb_haben", "Conjugaison de « haben »"),
      Map.entry("verb_ending", "Terminaisons du verbe au présent"),
      Map.entry("verb_stem_change", "Verbes à changement de voyelle (fahren → fährt)"),
      Map.entry("question_word", "Mots interrogatifs (W-Fragen)"),
      Map.entry("word_order_question", "Ordre des mots dans la question"),
      Map.entry("possessive", "Déterminants possessifs (mein, dein…)"),
      Map.entry("article_indefinite", "Article indéfini (ein / eine)"),
      Map.entry("negation_kein_nicht", "Négation : kein ou nicht"),
      Map.entry("accusative_masculine", "Accusatif masculin (den / einen)"),
      Map.entry("accusative_pronoun", "Pronoms à l'accusatif (mich, dich…)"),
      Map.entry("dative_article", "Articles au datif (dem, der)"),
      Map.entry("dative_contraction", "Contractions au datif (zum, im, am)"),
      Map.entry("dative_pronoun", "Pronoms au datif (mir, dir…)"),
      Map.entry("plural_form", "Pluriel des noms"),
      Map.entry("modal_conjugation", "Conjugaison des verbes de modalité"),
      Map.entry("modal_word_order", "Place de l'infinitif avec un verbe de modalité"),
      Map.entry("modal_meaning", "Sens des verbes de modalité"),
      Map.entry("participle_form", "Forme du participe passé"),
      Map.entry("perfekt_word_order", "Place du participe au Perfekt"),
      Map.entry("perfekt_auxiliary", "Perfekt : haben ou sein ?"),
      Map.entry("job_feminine", "Noms de métiers au féminin (-in)"));

  /** Every tag with a label; the AI's error categories are restricted to this set. */
  public static java.util.Set<String> known() {
    return java.util.Collections.unmodifiableSet(new java.util.TreeSet<>(LABELS.keySet()));
  }

  /** True when students see a real label for this tag (AI categories or content-pack tags). */
  public static boolean hasLabel(String tag) {
    return tag != null && (LABELS.containsKey(tag) || CONTENT_LABELS.containsKey(tag));
  }

  public static boolean isKnown(String tag) {
    return tag != null && LABELS.containsKey(tag);
  }

  public static String label(String tag) {
    String known = LABELS.get(tag);
    if (known != null) return known;
    String content = CONTENT_LABELS.get(tag);
    if (content != null) return content;
    String human = tag.replace('_', ' ').trim();
    return human.isEmpty() ? tag : Character.toUpperCase(human.charAt(0)) + human.substring(1);
  }
}

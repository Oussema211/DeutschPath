package com.deutschpath.common.privacy;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes direct personal identifiers from text before it leaves the server for an AI provider.
 *
 * <p>Applied once, at the provider boundary (the {@code LlmClient} and {@code StructuredAi} views
 * and the Gemini Live setup), so no feature can forget it. What is masked:
 *
 * <ul>
 *   <li>email addresses → {@code [email]}
 *   <li>IBAN-like account numbers → {@code [iban]}
 *   <li>runs of 8 or more digits, possibly separated by spaces, dots, dashes or a leading +
 *       (phone numbers, card numbers, national ID / passport numbers) → {@code [number]}
 * </ul>
 *
 * Short numbers (prices, years, house numbers, times) are kept: German practice is full of them and
 * they identify nobody. The student's own copy of their text is never modified, only what is sent.
 */
public final class PiiRedactor {
  private PiiRedactor() {}

  public static final String EMAIL = "[email]";
  public static final String IBAN = "[iban]";
  public static final String NUMBER = "[number]";

  private static final Pattern EMAIL_PATTERN =
      Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

  /** Two letters, two check digits, then 10–30 alphanumerics, optionally in groups of four. */
  private static final Pattern IBAN_PATTERN =
      Pattern.compile("\\b[A-Z]{2}\\d{2}(?:[ ]?[A-Z0-9]{4}){2,7}(?:[ ]?[A-Z0-9]{1,4})?\\b");

  /** A digit sequence with optional separators; replaced only when it holds 8+ digits. */
  private static final Pattern DIGITS_PATTERN = Pattern.compile("\\+?\\d(?:[\\d .\\-/]*\\d)?");

  private static final int MIN_IDENTIFIER_DIGITS = 8;

  /** Calendar dates (07.12.2026, 7/12/2026, 2026-12-07) are everyday German, not identifiers. */
  private static final Pattern DATE_PATTERN =
      Pattern.compile("\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}|\\d{4}-\\d{1,2}-\\d{1,2}");

  /** The text with identifiers masked; {@code null} stays {@code null}. */
  public static String redact(String text) {
    if (text == null || text.isEmpty()) return text;
    String out = EMAIL_PATTERN.matcher(text).replaceAll(EMAIL);
    out = IBAN_PATTERN.matcher(out).replaceAll(IBAN);
    Matcher m = DIGITS_PATTERN.matcher(out);
    StringBuilder sb = new StringBuilder(out.length());
    while (m.find()) {
      String run = m.group();
      long digits = run.chars().filter(Character::isDigit).count();
      boolean identifier = digits >= MIN_IDENTIFIER_DIGITS && !DATE_PATTERN.matcher(run.strip()).matches();
      m.appendReplacement(sb, Matcher.quoteReplacement(identifier ? NUMBER : run));
    }
    m.appendTail(sb);
    return sb.toString();
  }

  /**
   * Only the first given name is shared with the model ("Amira Ben Salah" → "Amira"); an email used
   * as a display name is dropped entirely.
   */
  public static String firstName(String displayName) {
    if (displayName == null) return "";
    String t = displayName.strip();
    if (t.isEmpty() || t.contains("@")) return "";
    String first = t.split("\\s+")[0];
    return first.length() > 40 ? first.substring(0, 40) : first;
  }
}

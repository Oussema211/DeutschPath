package com.deutschpath.common.i18n;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Set;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Language of the content shown to the student for the current request.
 *
 * <p>The SPA sends {@code X-DP-Lang: fr|en|ar} on every API call (the interface language the
 * student chose, also saved on their profile). French is the source language of all content;
 * {@link #pick} returns the translation for the request language and falls back to French when a
 * field has not been translated yet.
 */
public final class ContentLang {
  public static final String HEADER = "X-DP-Lang";
  public static final String SOURCE = "fr";
  public static final Set<String> SUPPORTED = Set.of("fr", "en", "ar");

  private ContentLang() {}

  /** fr / en / ar for the current HTTP request; fr outside a request or for unknown values. */
  public static String current() {
    if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
      HttpServletRequest req = attrs.getRequest();
      return normalize(req.getHeader(HEADER));
    }
    return SOURCE;
  }

  public static String normalize(String lang) {
    if (lang == null) return SOURCE;
    String l = lang.trim().toLowerCase(java.util.Locale.ROOT);
    if (l.length() > 2) l = l.substring(0, 2);
    return SUPPORTED.contains(l) ? l : SOURCE;
  }

  /**
   * Translated value of {@code field} in the current request language.
   *
   * @param base the French source value
   * @param translations {"en": {"title": "…"}, "ar": {…}} (may be null)
   */
  public static String pick(String base, Map<String, Map<String, String>> translations, String field) {
    return pick(base, translations, field, current());
  }

  public static String pick(
      String base, Map<String, Map<String, String>> translations, String field, String lang) {
    if (translations == null || SOURCE.equals(lang)) return base;
    Map<String, String> t = translations.get(lang);
    if (t == null) return base;
    String v = t.get(field);
    return v == null || v.isBlank() ? base : v;
  }
}

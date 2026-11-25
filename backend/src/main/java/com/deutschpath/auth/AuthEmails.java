package com.deutschpath.auth;

import com.deutschpath.common.mail.Mailer.OutgoingEmail;
import java.util.Map;

/**
 * Account emails in the student's interface language (fr default, en, ar). Plain text plus a light
 * HTML version; user-provided values are HTML-escaped.
 */
final class AuthEmails {
  private AuthEmails() {}

  enum Kind {
    CONFIRMATION,
    LOGIN_CODE,
    PASSWORD_RESET,
    PASSWORD_CHANGED
  }

  private record Copy(
      String subject, String greeting, String intro, String action, String codeLabel, String expiry,
      String ignore) {}

  private static final Map<String, Map<Kind, Copy>> COPY =
      Map.of(
          "fr",
          Map.of(
              Kind.CONFIRMATION,
              new Copy(
                  "Confirme ton adresse e-mail",
                  "Bonjour %s,",
                  "Bienvenue sur DeutschPath ! Confirme ton adresse e-mail pour sécuriser ton compte.",
                  "Confirmer mon e-mail",
                  "Ou saisis ce code :",
                  "Ce lien et ce code expirent dans 24 heures.",
                  "Si tu n’as pas créé de compte, ignore simplement cet e-mail."),
              Kind.LOGIN_CODE,
              new Copy(
                  "Ton code de connexion : %s",
                  "Bonjour %s,",
                  "Voici ton code de connexion à DeutschPath.",
                  "Me connecter",
                  "Code :",
                  "Il expire dans 15 minutes et ne peut servir qu’une fois.",
                  "Si tu n’as rien demandé, ignore cet e-mail : ton compte reste protégé."),
              Kind.PASSWORD_RESET,
              new Copy(
                  "Réinitialise ton mot de passe",
                  "Bonjour %s,",
                  "Tu as demandé à réinitialiser ton mot de passe DeutschPath.",
                  "Choisir un nouveau mot de passe",
                  null,
                  "Ce lien expire dans 1 heure et ne peut servir qu’une fois.",
                  "Si tu n’as rien demandé, ignore cet e-mail : ton mot de passe ne change pas."),
              Kind.PASSWORD_CHANGED,
              new Copy(
                  "Ton mot de passe a été modifié",
                  "Bonjour %s,",
                  "Le mot de passe de ton compte DeutschPath vient d’être modifié. Toutes tes autres sessions ont été déconnectées.",
                  "Ce n’était pas moi",
                  null,
                  null,
                  "Si c’était bien toi, tu n’as rien à faire.")),
          "en",
          Map.of(
              Kind.CONFIRMATION,
              new Copy(
                  "Confirm your email address",
                  "Hi %s,",
                  "Welcome to DeutschPath! Confirm your email address to secure your account.",
                  "Confirm my email",
                  "Or enter this code:",
                  "This link and code expire in 24 hours.",
                  "If you didn’t create an account, just ignore this email."),
              Kind.LOGIN_CODE,
              new Copy(
                  "Your sign-in code: %s",
                  "Hi %s,",
                  "Here is your DeutschPath sign-in code.",
                  "Sign me in",
                  "Code:",
                  "It expires in 15 minutes and works only once.",
                  "If you didn’t ask for it, ignore this email: your account stays protected."),
              Kind.PASSWORD_RESET,
              new Copy(
                  "Reset your password",
                  "Hi %s,",
                  "You asked to reset your DeutschPath password.",
                  "Choose a new password",
                  null,
                  "This link expires in 1 hour and works only once.",
                  "If you didn’t ask for it, ignore this email: your password stays the same."),
              Kind.PASSWORD_CHANGED,
              new Copy(
                  "Your password was changed",
                  "Hi %s,",
                  "The password of your DeutschPath account was just changed. All your other sessions were signed out.",
                  "This wasn’t me",
                  null,
                  null,
                  "If it was you, there is nothing to do.")),
          "ar",
          Map.of(
              Kind.CONFIRMATION,
              new Copy(
                  "أكّد عنوان بريدك الإلكتروني",
                  "مرحبا %s،",
                  "مرحبا بيك في DeutschPath! أكّد بريدك الإلكتروني باش تأمّن حسابك.",
                  "أكّد بريدي",
                  "ولا اكتب الكود هذا:",
                  "الرابط والكود صالحين 24 ساعة.",
                  "كان ما عملتش حساب، تجاهل الإيميل هذا."),
              Kind.LOGIN_CODE,
              new Copy(
                  "كود الدخول متاعك: %s",
                  "مرحبا %s،",
                  "هذا كود الدخول متاعك لـ DeutschPath.",
                  "دخّلني",
                  "الكود:",
                  "صالح 15 دقيقة ويخدم مرة برك.",
                  "كان ما طلبتش كود، تجاهل الإيميل: حسابك محمي."),
              Kind.PASSWORD_RESET,
              new Copy(
                  "بدّل كلمة السر",
                  "مرحبا %s،",
                  "طلبت تبدّل كلمة السر متاع حسابك في DeutschPath.",
                  "اختار كلمة سر جديدة",
                  null,
                  "الرابط صالح ساعة وحدة ويخدم مرة برك.",
                  "كان ما طلبتش، تجاهل الإيميل: كلمة السر ما تتبدّلش."),
              Kind.PASSWORD_CHANGED,
              new Copy(
                  "كلمة السر متاعك تبدّلت",
                  "مرحبا %s،",
                  "كلمة السر متاع حسابك في DeutschPath توّا تبدّلت. الجلسات الأخرى الكل تسكّرت.",
                  "موش أنا",
                  null,
                  null,
                  "كان إنت، ما عندك شي تعملو.")));

  static OutgoingEmail build(
      Kind kind, String locale, String to, String displayName, String link, String code) {
    String lang = COPY.containsKey(locale) ? locale : "fr";
    Copy c = COPY.get(lang).get(kind);
    String name = displayName == null || displayName.isBlank() ? "" : displayName.trim();
    String subject = c.subject().contains("%s") ? c.subject().formatted(code) : c.subject();

    StringBuilder text = new StringBuilder();
    text.append(c.greeting().formatted(name)).append("\n\n").append(c.intro()).append("\n\n");
    if (code != null && c.codeLabel() != null) text.append(c.codeLabel()).append(' ').append(code).append("\n\n");
    if (link != null) text.append(c.action()).append(": ").append(link).append("\n\n");
    if (c.expiry() != null) text.append(c.expiry()).append("\n");
    text.append(c.ignore()).append("\n\n— DeutschPath");

    String dir = "ar".equals(lang) ? "rtl" : "ltr";
    StringBuilder html = new StringBuilder();
    html.append("<!doctype html><html lang=\"").append(lang).append("\" dir=\"").append(dir).append("\">")
        .append("<body style=\"margin:0;background:#fbf8f2;font-family:Segoe UI,Arial,sans-serif;color:#1f2a37\">")
        .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\" style=\"padding:32px 16px\">")
        .append("<table role=\"presentation\" width=\"100%\" style=\"max-width:520px;background:#ffffff;border-radius:16px;padding:32px;border:1px solid #ece6da\">")
        .append("<tr><td style=\"font-size:20px;font-weight:700;color:#1d3557;padding-bottom:16px\">DeutschPath</td></tr>")
        .append("<tr><td style=\"font-size:16px;line-height:1.6\">")
        .append("<p style=\"margin:0 0 12px\">").append(esc(c.greeting().formatted(name))).append("</p>")
        .append("<p style=\"margin:0 0 20px\">").append(esc(c.intro())).append("</p>");
    if (link != null) {
      html.append("<p style=\"margin:0 0 20px\"><a href=\"").append(esc(link))
          .append("\" style=\"display:inline-block;background:#1d3557;color:#ffffff;text-decoration:none;padding:12px 22px;border-radius:10px;font-weight:600\">")
          .append(esc(c.action())).append("</a></p>");
    }
    if (code != null && c.codeLabel() != null) {
      html.append("<p style=\"margin:0 0 6px\">").append(esc(c.codeLabel())).append("</p>")
          .append("<p dir=\"ltr\" style=\"margin:0 0 20px;font-size:28px;letter-spacing:6px;font-weight:700;font-family:Consolas,monospace\">")
          .append(esc(code)).append("</p>");
    }
    if (c.expiry() != null) {
      html.append("<p style=\"margin:0 0 8px;color:#5b6573;font-size:14px\">").append(esc(c.expiry())).append("</p>");
    }
    html.append("<p style=\"margin:0;color:#5b6573;font-size:14px\">").append(esc(c.ignore())).append("</p>")
        .append("</td></tr></table></td></tr></table></body></html>");

    return new OutgoingEmail(to, subject, text.toString(), html.toString());
  }

  static String esc(String s) {
    if (s == null) return "";
    StringBuilder b = new StringBuilder(s.length());
    for (char ch : s.toCharArray()) {
      switch (ch) {
        case '<' -> b.append("&lt;");
        case '>' -> b.append("&gt;");
        case '&' -> b.append("&amp;");
        case '"' -> b.append("&quot;");
        case '\'' -> b.append("&#39;");
        default -> b.append(ch);
      }
    }
    return b.toString();
  }
}

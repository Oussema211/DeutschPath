package com.deutschpath.common.mail;

/**
 * Sends transactional email. Implementations never throw to the caller and never block the request:
 * delivery happens in the background, so response times do not reveal whether an address exists.
 */
public interface Mailer {

  record OutgoingEmail(String to, String subject, String text, String html) {}

  void send(OutgoingEmail email);

  /** True when messages actually leave the server (SMTP configured). */
  boolean delivers();
}

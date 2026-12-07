package com.deutschpath.common.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PiiRedactorTest {

  @Test
  void masksEmailAddresses() {
    assertThat(PiiRedactor.redact("Schreib mir an amira.bs+de@gmail.com bitte"))
        .isEqualTo("Schreib mir an [email] bitte");
  }

  @ParameterizedTest
  @ValueSource(strings = {"+216 98 123 456", "98123456", "0049 151 2345 6789", "98-123-456", "4111 1111 1111 1111"})
  void masksPhoneAndCardNumbers(String number) {
    assertThat(PiiRedactor.redact("Meine Nummer ist " + number + "."))
        .isEqualTo("Meine Nummer ist [number].");
  }

  @Test
  void masksIban() {
    assertThat(PiiRedactor.redact("IBAN: TN59 1000 6035 1835 9847 8831 bitte"))
        .isEqualTo("IBAN: [iban] bitte");
    assertThat(PiiRedactor.redact("DE89370400440532013000")).isEqualTo("[iban]");
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "Ich bin 25 Jahre alt und wohne in 10115 Berlin.",
      "Der Termin ist am 07.12.2026 um 10:30 Uhr.",
      "Das kostet 1.500 Euro, Zimmer 12.",
      "Im Jahr 2026 lerne ich Deutsch auf A2.",
      "grammar 80, vocabulary 72, reading 65",
      "Geburtstag: 2001-04-17"
  })
  void keepsEverydayNumbersAndDates(String text) {
    assertThat(PiiRedactor.redact(text)).isEqualTo(text);
  }

  @Test
  void nullAndEmptyAreUnchanged() {
    assertThat(PiiRedactor.redact(null)).isNull();
    assertThat(PiiRedactor.redact("")).isEmpty();
  }

  @Test
  void firstNameOnly() {
    assertThat(PiiRedactor.firstName("Amira Ben Salah")).isEqualTo("Amira");
    assertThat(PiiRedactor.firstName("  Youssef ")).isEqualTo("Youssef");
    assertThat(PiiRedactor.firstName("someone@mail.tn")).isEmpty();
    assertThat(PiiRedactor.firstName(null)).isEmpty();
  }
}

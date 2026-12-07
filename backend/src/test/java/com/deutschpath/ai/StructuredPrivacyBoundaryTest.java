package com.deutschpath.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Structured features (writing, grading, placement, practice, speaking) share one redacting view. */
class StructuredPrivacyBoundaryTest {

  @Test
  void inputIsRedactedInstructionsSchemaAndMediaAreUnchanged() {
    AtomicReference<StructuredAi.Request> seen = new AtomicReference<>();
    StructuredAi provider = new StructuredAi() {
      @Override
      public boolean available() {
        return true;
      }

      @Override
      public String provider() {
        return "fake";
      }

      @Override
      public String model(Tier tier) {
        return "fake-1";
      }

      @Override
      public Result generate(Request request) {
        seen.set(request);
        return new Result(null, "fake", "fake-1", 0, 0, false);
      }
    };
    var media = List.of(new StructuredAi.Media("audio/wav", new byte[] {1, 2}));
    Map<String, Object> schema = Schema.object(Schema.props("ok", Schema.bool("ok")));
    var request = new StructuredAi.Request(StructuredAi.Tier.STANDARD, WritingCoach.INSTRUCTIONS,
        "Student's text:\n<<<\nLiebe Frau Weber, meine E-Mail ist yassine.k@outlook.fr, Tel. 22 333 444.\n>>>",
        media, schema, 900);

    AiConfig.structuredView(provider).generate(request);

    StructuredAi.Request sent = seen.get();
    assertThat(sent.input()).isEqualTo(
        "Student's text:\n<<<\nLiebe Frau Weber, meine E-Mail ist [email], Tel. [number].\n>>>");
    assertThat(sent.instructions()).isEqualTo(WritingCoach.INSTRUCTIONS);
    assertThat(sent.schema()).isSameAs(schema);
    assertThat(sent.media()).isEqualTo(media);
    assertThat(sent.tier()).isEqualTo(StructuredAi.Tier.STANDARD);
    assertThat(sent.maxOutputTokens()).isEqualTo(900);
  }
}

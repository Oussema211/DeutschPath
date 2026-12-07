package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What the tutor's provider receives: identifiers masked, the student's meaning intact. */
class TutorPrivacyBoundaryTest {

  /** Records the request the provider would receive. */
  static final class Capturing implements LlmClient {
    final List<Request> seen = new ArrayList<>();

    @Override
    public boolean available() {
      return true;
    }

    @Override
    public String provider() {
      return "fake";
    }

    @Override
    public String model() {
      return "fake-1";
    }

    @Override
    public Result complete(Request request) {
      seen.add(request);
      return new Result("ok", Finish.COMPLETE, "fake", "fake-1", 1, 1, 0, 0);
    }
  }

  private static LlmClient.Request request() {
    return new LlmClient.Request(
        TutorPrompt.INSTRUCTIONS,
        "STUDENT CONTEXT\n- First name: Amira\n- Notes: reach her at amira@mail.tn",
        List.of(
            new LlmClient.Turn(LlmClient.Role.USER, "Wie sage ich: mein Handy ist +216 98 123 456?"),
            new LlmClient.Turn(LlmClient.Role.ASSISTANT, "⟦Meine Handynummer ist ...⟧"),
            new LlmClient.Turn(LlmClient.Role.USER, "Ich wohne in 10115 Berlin.")),
        800);
  }

  @Test
  void completeSendsRedactedContextAndTurns() {
    Capturing provider = new Capturing();
    TutorConfig.chatView(provider).complete(request());

    LlmClient.Request sent = provider.seen.get(0);
    assertThat(sent.stableInstructions()).isEqualTo(TutorPrompt.INSTRUCTIONS);
    assertThat(sent.studentContext()).contains("Amira").contains("[email]").doesNotContain("amira@mail.tn");
    assertThat(sent.turns().get(0).text()).isEqualTo("Wie sage ich: mein Handy ist [number]?");
    assertThat(sent.turns().get(2).text()).isEqualTo("Ich wohne in 10115 Berlin.");
    assertThat(sent.turns()).extracting(LlmClient.Turn::role)
        .containsExactly(LlmClient.Role.USER, LlmClient.Role.ASSISTANT, LlmClient.Role.USER);
    assertThat(sent.maxOutputTokens()).isEqualTo(800);
  }

  @Test
  void streamingIsRedactedToo() {
    Capturing provider = new Capturing();
    List<String> chunks = new ArrayList<>();
    TutorConfig.chatView(provider).stream(request(), chunks::add);

    assertThat(provider.seen.get(0).turns().get(0).text()).doesNotContain("98 123 456");
    assertThat(chunks).containsExactly("ok");
  }
}

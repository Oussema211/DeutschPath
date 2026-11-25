package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class FallbackLlmClientTest {
  static final LlmClient.Request REQ = new LlmClient.Request("i", "c", List.of(), 10);

  static final class Scripted implements LlmClient {
    final String name;
    RuntimeException fail;
    boolean emitBeforeFailing;
    int calls;

    Scripted(String name) {
      this.name = name;
    }

    public boolean available() { return true; }
    public String provider() { return "p"; }
    public String model() { return name; }

    public Result complete(Request r) {
      calls++;
      if (fail != null) throw fail;
      return new Result(name, Finish.COMPLETE, "p", name, 1, 1, 0, 0);
    }

    @Override
    public Result stream(Request r, Consumer<String> onText) {
      calls++;
      if (fail != null) {
        if (emitBeforeFailing) onText.accept("half ");
        throw fail;
      }
      onText.accept(name);
      return new Result(name, Finish.COMPLETE, "p", name, 1, 1, 0, 0);
    }
  }

  static final class MutableClock extends Clock {
    Instant now = Instant.parse("2026-11-19T10:00:00Z");
    public ZoneOffset getZone() { return ZoneOffset.UTC; }
    public Clock withZone(java.time.ZoneId z) { return this; }
    public Instant instant() { return now; }
  }

  @Test
  void busyPrimaryFallsBackThenIsSkippedDuringTheCoolDown() {
    Scripted strong = new Scripted("strong");
    Scripted regular = new Scripted("regular");
    MutableClock clock = new MutableClock();
    FallbackLlmClient c = new FallbackLlmClient(strong, regular, clock);

    assertThat(c.complete(REQ).text()).isEqualTo("strong");
    strong.fail = new LlmClient.LlmException("Provider error 503", true, null);
    assertThat(c.complete(REQ).text()).isEqualTo("regular");
    assertThat(strong.calls).isEqualTo(2);

    c.complete(REQ); // cooling down: the busy model is not even tried
    assertThat(strong.calls).isEqualTo(2);

    clock.now = clock.now.plus(FallbackLlmClient.COOL_DOWN).plusSeconds(1);
    strong.fail = null;
    assertThat(c.complete(REQ).text()).isEqualTo("strong");
  }

  @Test
  void nonRetryableErrorsAndMidStreamFailuresAreNotHidden() {
    Scripted strong = new Scripted("strong");
    Scripted regular = new Scripted("regular");
    FallbackLlmClient c = new FallbackLlmClient(strong, regular, new MutableClock());

    strong.fail = new LlmClient.LlmException("Provider rejected the request", false, null);
    assertThatThrownBy(() -> c.complete(REQ)).isSameAs(strong.fail);

    strong.fail = new LlmClient.LlmException("Provider stream interrupted", true, null);
    strong.emitBeforeFailing = true;
    List<String> seen = new ArrayList<>();
    assertThatThrownBy(() -> c.stream(REQ, seen::add)).isSameAs(strong.fail);
    assertThat(seen).containsExactly("half ");
    assertThat(regular.calls).isZero();

    strong.emitBeforeFailing = false;
    seen.clear();
    assertThat(c.stream(REQ, seen::add).text()).isEqualTo("regular");
    assertThat(seen).containsExactly("regular");
  }
}

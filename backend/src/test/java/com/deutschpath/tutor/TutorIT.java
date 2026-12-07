package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.Answers;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Tutor behaviour with a scripted LLM (no network, no API key). */
@Import(TutorIT.FakeLlmConfig.class)
@TestPropertySource(properties = "app.tutor.daily-message-limit=4")
class TutorIT extends IntegrationTest {
  static final String L1 = "40000000-0000-4000-8000-000000000001";
  static final String L2 = "40000000-0000-4000-8000-000000000002";

  /** Records requests; replies with whatever the test scripts. */
  static class FakeLlm implements LlmClient {
    final List<Request> requests = new ArrayList<>();
    final AtomicReference<Object> next = new AtomicReference<>();

    public boolean available() { return true; }
    public String provider() { return "fake"; }
    public String model() { return "fake-model"; }

    public synchronized Result complete(Request r) {
      requests.add(r);
      Object n = next.getAndSet(null);
      if (n instanceof LlmException e) throw e;
      if (n instanceof Finish f) return new Result("", f, "fake", "fake-model", 10, 0, 0, 0);
      return new Result("Mrigel! ⟦Guten Morgen⟧ = صباح الخير. Jarreb: kifech t9oul ⟦Guten Abend⟧?",
          Finish.COMPLETE, "fake", "fake-model", 1200, 80, 900, 0);
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class FakeLlmConfig {
    @Bean
    @Primary
    FakeLlm fakeLlm() {
      return new FakeLlm();
    }
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired FakeLlm llm;

  @BeforeEach
  void reset() {
    llm.requests.clear();
    llm.next.set(null);
  }

  TestAuth.Session student() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    post(s, "/api/student/onboarding", Map.of("learningGoal", "PFLEGE", "dailyMinutes", 20, "startLevel", "A0"))
        .andExpect(status().isOk());
    return s;
  }

  ResultActions post(TestAuth.Session s, String url, Object body) throws Exception {
    return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
        .header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body)));
  }

  String conversation(TestAuth.Session s, String lessonId) throws Exception {
    String res = post(s, "/api/tutor/conversations", lessonId == null ? Map.of() : Map.of("lessonId", lessonId))
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    return json.readTree(res).get("id").asText();
  }

  @Test
  void lessonConversationSendsDatabaseContextAndStoresBothTurns() throws Exception {
    TestAuth.Session s = student();
    // Make a mistake first so the tutor context contains a real weak area.
    new Answers(jdbc, json);
    post(s, "/api/exercises/60000000-0000-4000-8000-000000000101/submit",
        Map.of("answer", new Answers(jdbc, json).build(UUID.fromString("60000000-0000-4000-8000-000000000101"), false)))
        .andExpect(status().isOk());

    String id = conversation(s, L1);
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Kifech nsallem 3la jari el sbe7?"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.student.role").value("STUDENT"))
        .andExpect(jsonPath("$.tutor.role").value("TUTOR"))
        .andExpect(jsonPath("$.tutor.content").value(org.hamcrest.Matchers.containsString("⟦Guten Morgen⟧")))
        .andExpect(jsonPath("$.remainingToday").value(3));

    LlmClient.Request req = llm.requests.get(0);
    assertThat(req.stableInstructions()).contains("⟦").contains("Never call an incorrect sentence correct");
    assertThat(req.studentContext())
        // Only the first given name reaches the model (PiiRedactor.firstName), never the full name.
        .containsPattern("- First name: Test\\R")
        .doesNotContain("Test Student")
        .contains("Arabic letters")
        .contains("Goal: PFLEGE")
        .contains("CURRENT LESSON: Saluer et prendre congé (exemple)")
        .contains("Saluer quelqu'un selon le moment de la journée.")
        .contains("[not mastered yet]")
        .contains("Choisir la salutation selon l'heure")
        .contains("sample content");
    assertThat(req.turns()).hasSize(1);
    assertThat(req.turns().get(0).role()).isEqualTo(LlmClient.Role.USER);

    mvc.perform(get("/api/tutor/conversations/" + id + "/messages").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$", hasSize(2)));
    Integer tokens = jdbc.queryForObject(
        "select input_tokens from tutor_messages where conversation_id = ?::uuid and role = 'TUTOR'", Integer.class, id);
    assertThat(tokens).isEqualTo(2100); // input + cache read are both counted for budgets
  }

  @Test
  void historyIsSentAsAlternatingTurns() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Salut")).andExpect(status().isOk());
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Et le soir ?")).andExpect(status().isOk());
    List<LlmClient.Turn> turns = llm.requests.get(1).turns();
    assertThat(turns).extracting(LlmClient.Turn::role)
        .containsExactly(LlmClient.Role.USER, LlmClient.Role.ASSISTANT, LlmClient.Role.USER);
    assertThat(turns.get(2).text()).isEqualTo("Et le soir ?");
    assertThat(llm.requests.get(1).studentContext()).doesNotContain("CURRENT LESSON");
  }

  @Test
  void conversationsArePrivate() throws Exception {
    TestAuth.Session a = student();
    TestAuth.Session b = student();
    String id = conversation(a, L1);
    post(a, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Hallo")).andExpect(status().isOk());

    mvc.perform(get("/api/tutor/conversations/" + id + "/messages").header("Authorization", b.bearer()))
        .andExpect(status().isNotFound());
    post(b, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Hack")).andExpect(status().isNotFound());
    mvc.perform(get("/api/tutor/conversations").header("Authorization", b.bearer()))
        .andExpect(jsonPath("$", hasSize(0)));
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/tutor/conversations/" + id)
            .header("Authorization", b.bearer()))
        .andExpect(status().isNotFound());
  }

  @Test
  void lockedLessonsCannotBeDiscussed() throws Exception {
    TestAuth.Session s = student();
    post(s, "/api/tutor/conversations", Map.of("lessonId", L2))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("LESSON_LOCKED"));
  }

  @Test
  void dailyMessageQuotaIsEnforced() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    for (int i = 0; i < 4; i++) {
      post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Frage " + i)).andExpect(status().isOk());
    }
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Noch eine"))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("TUTOR_QUOTA_EXCEEDED"));
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.available").value(true))
        .andExpect(jsonPath("$.remainingToday").value(0));
  }

  @Test
  void providerFailureStoresNothingAndRefundsTheMessage() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    llm.next.set(new LlmClient.LlmException("down", true, null));
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Hallo"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("TUTOR_FAILED"));
    mvc.perform(get("/api/tutor/conversations/" + id + "/messages").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$", hasSize(0)));
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.messagesUsedToday").value(0));
  }

  @Test
  void refusalIsNeverShownAsAnAnswer() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    llm.next.set(LlmClient.Finish.REFUSED);
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Something off-topic"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tutor.content").value(org.hamcrest.Matchers.containsString("سامحني")));
  }

  @Test
  void invalidMessagesAreRejected() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "  "))
        .andExpect(status().isBadRequest());
    post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "x".repeat(1600)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("MESSAGE_TOO_LONG"));
    assertThat(llm.requests).isEmpty();
  }

  @Test
  void streamingEndpointSendsDeltasThenTheSavedExchange() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    var started = post(s, "/api/tutor/conversations/" + id + "/messages/stream", Map.of("content", "Hallo!", "voice", true, "voiceLang", "ar-TN"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.request().asyncStarted())
        .andReturn();
    String body = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    List<String> lines = body.lines().filter(l -> !l.isBlank()).toList();
    assertThat(lines).hasSizeGreaterThanOrEqualTo(2);
    assertThat(json.readTree(lines.get(0)).get("type").asText()).isEqualTo("delta");
    var done = json.readTree(lines.get(lines.size() - 1));
    assertThat(done.get("type").asText()).isEqualTo("done");
    assertThat(done.at("/exchange/tutor/content").asText()).contains("⟦Guten Morgen⟧");
    assertThat(done.at("/exchange/remainingToday").asInt()).isEqualTo(3);
    // voice=true asks the model for a short, speakable reply; the cached prefix is unchanged.
    assertThat(llm.requests.get(0).studentContext()).contains("Voice conversation mode");
    assertThat(llm.requests.get(0).stableInstructions()).doesNotContain("Voice conversation mode");
    // Talking in Derja in the voice panel overrides the app language (French for this student).
    assertThat(llm.requests.get(0).studentContext())
        .contains("Explanation language: French")
        .contains("Spoken language (overrides the Explanation language above)")
        .contains("Tunisian Derja, written in Arabic letters");
    mvc.perform(get("/api/tutor/conversations/" + id + "/messages").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$", hasSize(2)));
  }

  @Test
  void streamingRejectsAnUnknownVoiceLanguage() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    post(s, "/api/tutor/conversations/" + id + "/messages/stream", Map.of("content", "Hallo", "voice", true, "voiceLang", "xx"))
        .andExpect(status().isBadRequest());
    assertThat(llm.requests).isEmpty();
  }

  @Test
  void streamingRejectsOverQuotaBeforeStreaming() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    for (int i = 0; i < 4; i++) {
      post(s, "/api/tutor/conversations/" + id + "/messages", Map.of("content", "Frage " + i)).andExpect(status().isOk());
    }
    post(s, "/api/tutor/conversations/" + id + "/messages/stream", Map.of("content", "Noch eine"))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("TUTOR_QUOTA_EXCEEDED"));
  }

  @Test
  void streamingReportsProviderFailureAsAnErrorEventAndReleasesQuota() throws Exception {
    TestAuth.Session s = student();
    String id = conversation(s, null);
    llm.next.set(new LlmClient.LlmException("down", true, null));
    var started = post(s, "/api/tutor/conversations/" + id + "/messages/stream", Map.of("content", "Hallo"))
        .andReturn();
    String body = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(started))
        .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    assertThat(body).contains("\"type\":\"error\"").contains("TUTOR_FAILED");
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.messagesUsedToday").value(0));
  }

  @Test
  void withoutVoiceProviderTheBrowserSpeaks() throws Exception {
    TestAuth.Session s = student();
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.voice").value("browser"));
    post(s, "/api/tutor/speech", Map.of("text", "Hallo"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("VOICE_UNAVAILABLE"));
  }
}

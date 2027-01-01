package com.deutschpath.tutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Live voice calls and the teacher's memory, against a local stub of Google's token endpoint
 * (no network, no real key). The scripted LLM from TutorIT answers the memory refresh.
 */
@Import(TutorIT.FakeLlmConfig.class)
@org.springframework.test.context.TestPropertySource(properties = {
  "app.live.daily-seconds-per-student=1800", "app.live.max-session-seconds=600", "app.live.max-concurrent=3"
})
class LiveTutorIT extends IntegrationTest {
  static final HttpServer google;
  static final AtomicReference<String> lastTokenRequest = new AtomicReference<>();
  static final AtomicInteger tokenStatus = new AtomicInteger(200);

  static {
    try {
      google = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    google.createContext("/v1beta/auth_tokens", ex -> {
      lastTokenRequest.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      byte[] body = (tokenStatus.get() == 200 ? "{\"name\":\"auth_tokens/test-token\"}" : "{\"error\":{}}")
          .getBytes(StandardCharsets.UTF_8);
      ex.getResponseHeaders().add("Content-Type", "application/json");
      ex.sendResponseHeaders(tokenStatus.get(), body.length);
      ex.getResponseBody().write(body);
      ex.close();
    });
    google.start();
  }

  @DynamicPropertySource
  static void geminiStub(DynamicPropertyRegistry r) {
    r.add("app.ai.gemini.api-key", () -> "test-key");
    r.add("app.ai.gemini.base-url", () -> "http://127.0.0.1:" + google.getAddress().getPort() + "/v1beta");
  }

  @AfterAll
  static void stop() {
    google.stop(0);
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired TutorIT.FakeLlm llm;
  @Autowired TutorMemoryService memory;

  @BeforeEach
  void reset() {
    tokenStatus.set(200);
    lastTokenRequest.set(null);
    jdbc.update("delete from tutor_live_sessions");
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

  JsonNode body(ResultActions r) throws Exception {
    return json.readTree(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
  }

  @Test
  void startingACallIssuesATokenLockedToThisStudentsTeacher() throws Exception {
    TestAuth.Session s = student();
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.live.available").value(true))
        .andExpect(jsonPath("$.live.secondsLeftToday").value(1800));

    JsonNode session = body(post(s, "/api/tutor/live/sessions", Map.of("voiceLang", "ar-TN")).andExpect(status().isCreated()));
    assertThat(session.get("token").asText()).isEqualTo("auth_tokens/test-token");
    assertThat(session.get("websocketUrl").asText()).startsWith("wss://").contains("BidiGenerateContentConstrained");
    assertThat(session.get("maxSeconds").asInt()).isEqualTo(600);
    assertThat(session.get("conversationId").asText()).isNotBlank();

    // The key stays on the server; the token is single-use and locks the whole teacher setup.
    JsonNode req = json.readTree(lastTokenRequest.get());
    assertThat(req.get("uses").asInt()).isEqualTo(1);
    assertThat(req.at("/bidiGenerateContentSetup/model").asText()).isEqualTo("models/gemini-3.8-live");
    assertThat(req.get("fieldMask").asText()).contains("systemInstruction").contains("generationConfig").contains("model");
    assertThat(req.at("/bidiGenerateContentSetup/generationConfig/responseModalities/0").asText()).isEqualTo("AUDIO");
    assertThat(req.at("/bidiGenerateContentSetup/generationConfig/speechConfig/voiceConfig/prebuiltVoiceConfig/voiceName").asText())
        .isEqualTo("Sulafat");
    assertThat(req.at("/bidiGenerateContentSetup/inputAudioTranscription").isObject()).isTrue();
    String instruction = req.at("/bidiGenerateContentSetup/systemInstruction/parts/0/text").asText();
    assertThat(instruction)
        .contains("You are the German teacher of DeutschPath")
        .containsPattern("- First name: Test\\R")
        .doesNotContain("Test Student")
        .contains("How to talk to this student: Absolute beginner")
        .contains("LIVE VOICE CONVERSATION")
        .contains("chose to talk with you in Tunisian Derja");
    assertThat(req.toString()).doesNotContain("test-key");

    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.live.secondsLeftToday").value(1200)); // 600 reserved while the call runs
  }

  @Test
  void endingACallSettlesRealTimeAndSavesTheTranscript() throws Exception {
    TestAuth.Session s = student();
    JsonNode session = body(post(s, "/api/tutor/live/sessions", Map.of()).andExpect(status().isCreated()));
    String id = session.get("sessionId").asText();
    String conversation = session.get("conversationId").asText();

    TestAuth.Session other = student();
    post(other, "/api/tutor/live/sessions/" + id + "/end", Map.of("seconds", 10)).andExpect(status().isNotFound());

    var turns = List.of(
        Map.of("role", "TUTOR", "text", "Aslema! Chnowa t7eb tetmarren lyoum?"),
        Map.of("role", "STUDENT", "text", "Nheb nqoul guten Morgen"),
        Map.of("role", "TUTOR", "text", "Behi! Guten Morgen. Awed m3aya."),
        Map.of("role", "STUDENT", "text", "  "));
    JsonNode ended = body(post(s, "/api/tutor/live/sessions/" + id + "/end", Map.of("seconds", 99999, "turns", turns))
        .andExpect(status().isOk()));
    // A client cannot claim more than really elapsed (the call lasted ~0 s here).
    assertThat(ended.get("usedSeconds").asInt()).isLessThanOrEqualTo(10);
    assertThat(ended.get("secondsLeftToday").asInt()).isGreaterThanOrEqualTo(1790);
    assertThat(ended.get("savedTurns").asInt()).isEqualTo(3);
    post(s, "/api/tutor/live/sessions/" + id + "/end", Map.of("seconds", 1)).andExpect(status().isConflict());

    mvc.perform(get("/api/tutor/conversations/" + conversation + "/messages").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$", hasSize(3)))
        .andExpect(jsonPath("$[0].role").value("TUTOR"))
        .andExpect(jsonPath("$[1].content").value("Nheb nqoul guten Morgen"));

    // The next call continues the same conversation with the transcript in its instructions.
    post(s, "/api/tutor/live/sessions", Map.of("conversationId", conversation)).andExpect(status().isCreated());
    assertThat(json.readTree(lastTokenRequest.get()).at("/bidiGenerateContentSetup/systemInstruction/parts/0/text").asText())
        .contains("EARLIER IN THIS CONVERSATION").contains("Student: Nheb nqoul guten Morgen");
  }

  @Test
  void dailyLiveTimeIsEnforcedAndProviderFailuresReserveNothing() throws Exception {
    TestAuth.Session s = student();
    tokenStatus.set(500);
    post(s, "/api/tutor/live/sessions", Map.of()).andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("LIVE_FAILED"));
    assertThat(jdbc.queryForObject("select count(*) from tutor_live_sessions where user_id = ?", Integer.class, s.userId()))
        .isZero();

    tokenStatus.set(200);
    String conversation = body(post(s, "/api/tutor/conversations", Map.of()).andExpect(status().isCreated())).get("id").asText();
    jdbc.update(
        """
        insert into tutor_live_sessions (user_id, conversation_id, usage_date, reserved_seconds, used_seconds, model, ended_at)
        values (?, ?::uuid, (now() at time zone 'Africa/Tunis')::date, 1790, 1790, 'm', now())
        """,
        s.userId(), conversation);
    post(s, "/api/tutor/live/sessions", Map.of()).andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("LIVE_QUOTA_EXCEEDED"));
  }

  @Test
  void onlyAFewStudentsCallAtTheSameTime() throws Exception {
    TestAuth.Session first = student();
    for (int i = 0; i < 2; i++) { // restarting a call does not take a second line
      post(first, "/api/tutor/live/sessions", Map.of()).andExpect(status().isCreated());
    }
    post(student(), "/api/tutor/live/sessions", Map.of()).andExpect(status().isCreated());
    TestAuth.Session s3 = student();
    JsonNode third = body(post(s3, "/api/tutor/live/sessions", Map.of()).andExpect(status().isCreated()));

    TestAuth.Session waiting = student();
    post(waiting, "/api/tutor/live/sessions", Map.of()).andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("LIVE_BUSY"));
    post(s3, "/api/tutor/live/sessions/" + third.get("sessionId").asText() + "/end", Map.of("seconds", 1)).andExpect(status().isOk());
    post(waiting, "/api/tutor/live/sessions", Map.of()).andExpect(status().isCreated());
  }

  @Test
  void theTeacherKeepsNotesAcrossConversations() throws Exception {
    TestAuth.Session s = student();
    String conversation = body(post(s, "/api/tutor/conversations", Map.of()).andExpect(status().isCreated())).get("id").asText();
    post(s, "/api/tutor/conversations/" + conversation + "/messages", Map.of("content", "Kifech nqoul sbe7 el khir?"))
        .andExpect(status().isOk());

    llm.next.set(null);
    assertThat(memory.refresh(s.userId(), true)).isTrue();
    assertThat(llm.requests.get(llm.requests.size() - 1).stableInstructions()).contains("private notes a German teacher keeps");
    assertThat(memory.notes(s.userId())).isPresent();
    assertThat(memory.refresh(s.userId(), true)).as("nothing new since the last refresh").isFalse();

    // A brand-new conversation already knows the student.
    String fresh = body(post(s, "/api/tutor/conversations", Map.of()).andExpect(status().isCreated())).get("id").asText();
    post(s, "/api/tutor/conversations/" + fresh + "/messages", Map.of("content", "Hallo!")).andExpect(status().isOk());
    assertThat(llm.requests.get(llm.requests.size() - 1).studentContext()).contains("YOUR NOTES ABOUT THIS STUDENT");
  }
}

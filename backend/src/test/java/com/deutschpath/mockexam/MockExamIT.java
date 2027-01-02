package com.deutschpath.mockexam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.ai.ScriptedAi;
import com.deutschpath.mockexam.MockExams.ExamModule;
import com.deutschpath.mockexam.MockExams.Module;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Mock exam sittings: hidden answers, server clock, grading by the AI or by the student. */
@Import(MockExamIT.ScriptedConfig.class)
class MockExamIT extends IntegrationTest {
  private static final String TEXT = "Lieber Jonas, ich wohne jetzt in einer neuen Wohnung und sie gefällt mir sehr gut.";
  private static final String WRITING = """
      {'isGerman':true,'overallComment':'Gut.','correctedText':'Gut.','improvedVersion':'Gut.',
       'scores':{'grammar':4,'vocabulary':4,'spelling':4,'structure':4,'taskCompletion':4},
       'errors':[],'suggestions':[],'estimatedLevel':'B1'}""";
  private static final String SPEAKING = """
      {'audioQuality':'%s','transcript':'Ich schlage Samstag vor.','pronunciation':{'score':4,'issues':[]},
       'fluency':{'score':4,'comment':'Klar.'},'grammar':{'score':4,'errors':[]},
       'taskCompletion':4,'overallComment':'Gut.','nextStep':'Weiter.'}""";

  @TestConfiguration(proxyBeanMethods = false)
  static class ScriptedConfig {
    @Bean
    @Primary
    ScriptedAi scriptedAi() {
      return new ScriptedAi();
    }
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockExams exams;
  @Autowired ScriptedAi ai;
  private TestAuth.Session s;

  @BeforeEach
  void setUp() throws Exception {
    ai.reset();
    s = TestAuth.register(mvc, json);
    send(post("/api/student/onboarding"), Map.of("learningGoal", "STUDIUM", "dailyMinutes", 15, "startLevel", "A0"))
        .andExpect(status().isOk());
  }

  private ResultActions send(MockHttpServletRequestBuilder req, Object body) throws Exception {
    return mvc.perform(req.header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body)));
  }

  private JsonNode body(ResultActions r) throws Exception {
    return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
  }

  private JsonNode start(String exam, Module m) throws Exception {
    return body(send(post("/api/mock-exams/" + exam + "/" + m + "/start"), Map.of()));
  }

  private JsonNode sitting(String id) throws Exception {
    return body(mvc.perform(get("/api/mock-exams/sittings/" + id).header("Authorization", s.bearer())));
  }

  /** Right answers for the first {@code right} questions, wrong ones for the rest. */
  private Map<String, String> answers(String exam, Module m, int right) {
    Map<String, String> out = new TreeMap<>();
    ExamModule module = exams.find(exam).orElseThrow().module(m);
    int n = 0;
    for (int p = 0; p < module.parts().size(); p++) {
      var questions = module.parts().get(p).questions();
      for (int q = 0; q < questions.size(); q++) {
        out.put(p + "-" + q, n++ < right ? questions.get(q).answer() : "?");
      }
    }
    return out;
  }

  private static byte[] wav(int seconds) {
    int data = 32000 * seconds;
    ByteBuffer b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
    b.put("RIFF".getBytes()).putInt(36 + data).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1)
        .putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16)
        .put("data".getBytes()).putInt(data);
    return b.array();
  }

  private ResultActions speak(String id, int part, int seconds) throws Exception {
    return mvc.perform(post("/api/mock-exams/sittings/" + id + "/parts/" + part + "/speaking")
        .header("Authorization", s.bearer()).contentType("audio/wav").content(wav(seconds)));
  }

  @Test
  void readingHidesAnswersThenGradesAndExplains() throws Exception {
    JsonNode st = start("b1-1", Module.LESEN);
    String id = st.get("id").asText();
    assertThat(st.get("state").asText()).isEqualTo("RUNNING");
    assertThat(st.get("secondsLeft").asInt()).isBetween(65 * 60 - 20, 65 * 60);
    assertThat(st.toString()).doesNotContain("\"answer\"").doesNotContain("\"evidence\"");
    assertThat(start("b1-1", Module.LESEN).get("id").asText()).as("the open sitting continues").isEqualTo(id);

    JsonNode done = body(send(post("/api/mock-exams/sittings/" + id + "/submit"),
        Map.of("answers", answers("b1-1", Module.LESEN, 18))));
    assertThat(done.get("correct").asInt()).isEqualTo(18);
    assertThat(done.get("questions").asInt()).isEqualTo(30);
    assertThat(done.get("score").asInt()).isEqualTo(60);
    assertThat(done.get("passed").asBoolean()).isTrue();
    assertThat(done.at("/parts/0/questions/0/evidence").asText()).isNotBlank();

    JsonNode exam = body(mvc.perform(get("/api/mock-exams").header("Authorization", s.bearer()))).get(0);
    assertThat(exam.get("slug").asText()).isEqualTo("b1-1");
    assertThat(exam.at("/modules/0/best").asInt()).isEqualTo(60);
    assertThat(exam.get("passed").asBoolean()).as("three modules are missing").isFalse();
  }

  @Test
  void listeningHidesTheTranscript() throws Exception {
    JsonNode st = start("b2-1", Module.HOEREN);
    assertThat(st.at("/parts/0/blocks/0/audio").asText()).startsWith("/audio/b2/");
    assertThat(st.at("/parts/0/blocks/0").has("text")).isFalse();
    JsonNode done = body(send(post("/api/mock-exams/sittings/" + st.get("id").asText() + "/submit"),
        Map.of("answers", answers("b2-1", Module.HOEREN, 30))));
    assertThat(done.get("score").asInt()).isEqualTo(100);
    assertThat(done.at("/parts/0/blocks/0/text").asText()).isNotBlank();
  }

  @Test
  void timeRunsOutOnTheServerWithTheSavedAnswers() throws Exception {
    String id = start("b2-2", Module.LESEN).get("id").asText();
    String base = "/api/mock-exams/sittings/" + id;
    send(put(base + "/answers"), Map.of("answers", answers("b2-2", Module.LESEN, 15))).andExpect(status().isNoContent());
    send(put(base + "/answers"), Map.of("answers", Map.of("evil", "x"))).andExpect(status().isBadRequest());
    assertThat(sitting(id).get("answers")).hasSize(30);

    jdbc.update("update mock_exam_sittings set deadline = now() - interval '5 minutes' where id = ?::uuid", id);
    send(put(base + "/answers"), Map.of("answers", answers("b2-2", Module.LESEN, 30)))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TIME_OVER"));
    JsonNode late = body(send(post(base + "/submit"), Map.of("answers", answers("b2-2", Module.LESEN, 30))));
    assertThat(late.get("score").asInt()).as("only what was saved in time counts").isEqualTo(50);
    assertThat(start("b2-2", Module.LESEN).get("id").asText()).as("a new sitting").isNotEqualTo(id);
  }

  @Test
  void writingIsGradedPartByPart() throws Exception {
    String id = start("b1-2", Module.SCHREIBEN).get("id").asText();
    String base = "/api/mock-exams/sittings/" + id;
    send(post(base + "/parts/0/writing"), Map.of()).andExpect(status().isConflict());
    JsonNode st = body(send(post(base + "/submit"), Map.of("answers", Map.of("text-0", TEXT, "text-1", TEXT, "text-2", "kurz"))));
    assertThat(st.get("state").asText()).isEqualTo("GRADING");
    assertThat(st.at("/evaluations/2/by").asText()).as("no answer, no points").isEqualTo("NONE");
    assertThat(st.at("/parts/0/model")).isNotEmpty();

    ai.reply(WRITING);
    st = body(send(post(base + "/parts/0/writing"), Map.of()));
    assertThat(st.at("/evaluations/0/percent").asInt()).isEqualTo(80);
    send(post(base + "/parts/0/self"), Map.of("scores", List.of(5, 5, 5, 5))).andExpect(status().isConflict());

    st = body(send(post(base + "/parts/1/self"), Map.of("scores", List.of(3, 3, 3, 3))));
    assertThat(st.get("state").asText()).isEqualTo("DONE");
    assertThat(st.get("score").asInt()).isEqualTo(56); // 40 * 80 % + 40 * 60 % + 20 * 0
    assertThat(st.get("selfAssessed").asBoolean()).isTrue();
    assertThat(st.get("passed").asBoolean()).isFalse();

    ai.reply(WRITING);
    st = body(send(post(base + "/parts/1/writing"), Map.of()));
    assertThat(st.get("score").asInt()).as("the AI replaces a self-assessment").isEqualTo(64);
    assertThat(st.get("selfAssessed").asBoolean()).isFalse();
  }

  @Test
  void speakingIsGradedFromRecordings() throws Exception {
    String id = start("b2-1", Module.SPRECHEN).get("id").asText();
    assertThat(sitting(id).has("secondsLeft")).as("no clock for speaking").isFalse();
    speak(id, 0, 130).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AUDIO_TOO_LONG"));

    ai.reply(SPEAKING.formatted("NOISY"));
    JsonNode noisy = body(speak(id, 0, 5));
    assertThat(noisy.get("audioQuality").asText()).isEqualTo("NOISY");
    assertThat(noisy.at("/sitting/evaluations")).isEmpty();

    ai.reply(SPEAKING.formatted("GOOD"));
    assertThat(body(speak(id, 0, 110)).at("/sitting/evaluations/0/percent").asInt()).isEqualTo(80);
    ai.reply(SPEAKING.formatted("GOOD"));
    JsonNode st = body(speak(id, 1, 100)).get("sitting");
    assertThat(st.get("state").asText()).isEqualTo("DONE");
    assertThat(st.get("score").asInt()).isEqualTo(80);
    assertThat(st.at("/parts/1/model")).isNotEmpty();
  }

  @Test
  void sittingsArePrivateAndExported() throws Exception {
    String id = start("b1-1", Module.SPRECHEN).get("id").asText();
    assertThat(body(mvc.perform(get("/api/mock-exams/sittings/" + id + "/parts/0/model")
        .header("Authorization", s.bearer())))).isNotEmpty();
    TestAuth.Session other = TestAuth.register(mvc, json);
    mvc.perform(get("/api/mock-exams/sittings/" + id).header("Authorization", other.bearer())).andExpect(status().isNotFound());
    mvc.perform(get("/api/mock-exams")).andExpect(status().isUnauthorized());
    send(post("/api/mock-exams/nope/LESEN/start"), Map.of()).andExpect(status().isNotFound());
  }
}

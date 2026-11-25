package com.deutschpath.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.exercise.AnswerEvaluator;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** AI features end to end with a scripted provider: quotas, caching, validation, persistence. */
@Import(AiFeaturesIT.ScriptedConfig.class)
@TestPropertySource(properties = {
    "app.ai.limits.writing-per-day=3",
    "app.ai.limits.speaking-per-day=5",
    "app.ai.limits.max-recording-seconds=20"})
class AiFeaturesIT extends IntegrationTest {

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
  @Autowired ScriptedAi ai;
  @Autowired AnswerEvaluator evaluator;

  @BeforeEach
  void reset() {
    ai.reset();
  }

  TestAuth.Session student() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    send(s, post("/api/student/onboarding"), Map.of("learningGoal", "PFLEGE", "dailyMinutes", 20, "startLevel", "A0"))
        .andExpect(status().isOk());
    return s;
  }

  ResultActions send(TestAuth.Session s, MockHttpServletRequestBuilder req, Object body) throws Exception {
    return mvc.perform(req.header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body)));
  }

  ResultActions getAs(TestAuth.Session s, String url) throws Exception {
    return mvc.perform(get(url).header("Authorization", s.bearer()));
  }

  JsonNode body(ResultActions r) throws Exception {
    return json.readTree(r.andReturn().getResponse().getContentAsString());
  }

  int requestsToday(UUID user, String feature) {
    Integer n = jdbc.queryForObject(
        "select coalesce(sum(requests),0) from ai_usage_daily where user_id = ? and feature = ?", Integer.class, user, feature);
    return n == null ? 0 : n;
  }

  // ------------------------------------------------------------------ status -----------

  @Test
  void statusReportsAvailabilityAndRemainingQuota() throws Exception {
    TestAuth.Session s = student();
    getAs(s, "/api/ai/status").andExpect(status().isOk())
        .andExpect(jsonPath("$.available").value(true))
        .andExpect(jsonPath("$.remaining[?(@.feature=='WRITING')].remaining").value(3))
        .andExpect(jsonPath("$.maxRecordingSeconds").value(20));
  }

  // ------------------------------------------------------------------ writing ----------

  static final String WRITING_REPLY = """
      {'isGerman':true,'overallComment':'Sehr gut, kleine Fehler.','correctedText':'Ich bin gestern ins Kino gegangen.',
       'improvedVersion':'Gestern bin ich ins Kino gegangen.',
       'scores':{'grammar':3,'vocabulary':4,'spelling':4,'structure':4,'taskCompletion':null},
       'errors':[{'original':'habe','correction':'bin','category':'GRAMMAR','errorTag':'tense_perfekt','explanation':'gehen bildet das Perfekt mit sein.'}],
       'suggestions':['Perfekt mit sein wiederholen'],'estimatedLevel':'A2'}""";

  @Test
  void writingIsCorrectedStoredRecordedAndCached() throws Exception {
    TestAuth.Session s = student();
    String text = "Ich habe gestern in Kino gegangen. Nummer " + UUID.randomUUID().toString().substring(0, 8);
    ai.reply(WRITING_REPLY);
    JsonNode res = body(send(s, post("/api/ai/writing"), Map.of("text", text)).andExpect(status().isOk()));
    assertThat(res.get("score").asInt()).isEqualTo(75);
    assertThat(res.at("/feedback/errors/0/correction").asText()).isEqualTo("bin");
    assertThat(res.get("id").isNull()).isFalse();
    assertThat(ai.calls()).isEqualTo(1);
    // The prompt carries level and the student text, never the raw schema in the input.
    assertThat(ai.requests.get(0).input()).contains("Student CEFR level: A0").contains(text);

    // The mistake feeds the revision center / tutor context.
    assertThat(jdbc.queryForObject("select count(*) from student_errors where user_id = ? and error_tag = 'tense_perfekt'",
        Integer.class, s.userId())).isEqualTo(1);

    // Same text again: answered from the cache, no provider call, no quota used.
    send(s, post("/api/ai/writing"), Map.of("text", text)).andExpect(status().isOk());
    assertThat(ai.calls()).isEqualTo(1);
    assertThat(requestsToday(s.userId(), "WRITING")).isEqualTo(1);

    getAs(s, "/api/ai/writing").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
    String id = res.get("id").asText();
    getAs(s, "/api/ai/writing/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(75));

    // Private: another student cannot read or delete it.
    TestAuth.Session other = student();
    getAs(other, "/api/ai/writing/" + id).andExpect(status().isNotFound());
    mvc.perform(delete("/api/ai/writing/" + id).header("Authorization", other.bearer())).andExpect(status().isNotFound());
    mvc.perform(delete("/api/ai/writing/" + id).header("Authorization", s.bearer())).andExpect(status().isNoContent());
  }

  @Test
  void writingQuotaIsEnforcedPerDay() throws Exception {
    TestAuth.Session s = student();
    for (int i = 0; i < 3; i++) {
      ai.reply(WRITING_REPLY);
      send(s, post("/api/ai/writing"), Map.of("text", "Ich habe gestern Fußball gespielt, Text " + i + " " + UUID.randomUUID()))
          .andExpect(status().isOk());
    }
    send(s, post("/api/ai/writing"), Map.of("text", "Noch ein Text über mein Wochenende " + UUID.randomUUID()))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("AI_QUOTA_EXCEEDED"));
    assertThat(ai.calls()).isEqualTo(3);
  }

  @Test
  void invalidOutputIsRetriedOnceThenRefunded() throws Exception {
    TestAuth.Session s = student();
    ai.replyInvalid();
    ai.replyInvalid();
    send(s, post("/api/ai/writing"), Map.of("text", "Ich wohne in Tunis und lerne Deutsch. " + UUID.randomUUID()))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("AI_INVALID_OUTPUT"));
    assertThat(ai.calls()).isEqualTo(2);
    assertThat(requestsToday(s.userId(), "WRITING")).isZero();
    // The tokens of both attempts were billed and are accounted for.
    assertThat(jdbc.queryForObject("select input_tokens from ai_usage_daily where user_id = ? and feature = 'WRITING'",
        Long.class, s.userId())).isEqualTo(200);
  }

  @Test
  void invalidThenValidOutputSucceeds() throws Exception {
    TestAuth.Session s = student();
    ai.replyInvalid();
    ai.reply(WRITING_REPLY);
    send(s, post("/api/ai/writing"), Map.of("text", "Ich habe gestern gearbeitet und gekocht. " + UUID.randomUUID()))
        .andExpect(status().isOk());
    assertThat(ai.calls()).isEqualTo(2);
  }

  @Test
  void providerFailureRefundsTheRequest() throws Exception {
    TestAuth.Session s = student();
    ai.fail(true);
    send(s, post("/api/ai/writing"), Map.of("text", "Mein Name ist Sami und ich bin Student. " + UUID.randomUUID()))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("AI_FAILED"));
    assertThat(requestsToday(s.userId(), "WRITING")).isZero();
  }

  @Test
  void writingInputIsValidated() throws Exception {
    TestAuth.Session s = student();
    send(s, post("/api/ai/writing"), Map.of("text", "Hallo")).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TEXT_TOO_SHORT"));
    send(s, post("/api/ai/writing"), Map.of("text", "Wort ".repeat(600))).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TEXT_TOO_LONG"));
    assertThat(ai.calls()).isZero();
  }

  // ------------------------------------------------------------------ speaking ---------

  static byte[] wav(int seconds) {
    int rate = 16000;
    int data = rate * 2 * seconds;
    ByteBuffer b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
    b.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes());
    b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2)
        .putShort((short) 2).putShort((short) 16);
    b.put("data".getBytes()).putInt(data);
    return b.array();
  }

  ResultActions speak(TestAuth.Session s, String task, byte[] audio) throws Exception {
    return mvc.perform(post("/api/ai/speaking/feedback").param("taskId", task)
        .header("Authorization", s.bearer()).contentType("audio/wav").content(audio));
  }

  @Test
  void speakingFeedbackUsesTheRealRecordingAndKeepsNoAudio() throws Exception {
    TestAuth.Session s = student();
    getAs(s, "/api/ai/speaking/tasks").andExpect(status().isOk()).andExpect(jsonPath("$[0].id").exists());
    ai.reply("""
        {'audioQuality':'GOOD','transcript':'Hallo, ich heise Sami.','pronunciation':{'score':3,'issues':[
          {'word':'heiße','problem':'ß wie z','tip':'Scharfes s wie in Bus','errorTag':'pronunciation_consonants'}]},
         'fluency':{'score':4,'comment':'Ruhig und klar.'},'grammar':{'score':null,'errors':[]},
         'taskCompletion':null,'overallComment':'Gut gemacht!','nextStep':'Übe ß und s.'}""");
    JsonNode res = body(speak(s, "a1-read-intro", wav(3)).andExpect(status().isOk()));
    assertThat(res.get("score").asInt()).isEqualTo(70);
    assertThat(res.get("aiEstimate").asBoolean()).isTrue();
    assertThat(res.get("seconds").asDouble()).isEqualTo(3.0);
    StructuredAi.Request sent = ai.requests.get(0);
    assertThat(sent.media()).hasSize(1);
    assertThat(sent.media().get(0).mimeType()).isEqualTo("audio/wav");
    assertThat(sent.input()).contains("Hallo, ich heiße Sami.");
    assertThat(jdbc.queryForObject("select audio_seconds from ai_usage_daily where user_id = ? and feature = 'SPEAKING'",
        Integer.class, s.userId())).isEqualTo(3);
    assertThat(jdbc.queryForObject("select count(*) from student_errors where user_id = ? and error_tag = 'pronunciation_consonants'",
        Integer.class, s.userId())).isEqualTo(1);
  }

  @Test
  void speakingRejectsBadAudioBeforeCallingTheProvider() throws Exception {
    TestAuth.Session s = student();
    speak(s, "a1-read-intro", "definitely not a wav file, just some text bytes".getBytes())
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_AUDIO"));
    speak(s, "a1-read-intro", wav(25)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AUDIO_TOO_LONG"));
    speak(s, "nope", wav(2)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNKNOWN_TASK"));
    assertThat(ai.calls()).isZero();
  }

  // ------------------------------------------------------------------ practice ---------

  static final String GRAMMAR_SET = """
      {'title':'Negation','passage':null,'items':[
       {'type':'MULTIPLE_CHOICE','question':'Ich habe ___ Auto.','options':['kein','keine','nicht','keinen'],'answerIndex':0,'accepted':[],'answer':null,
        'explanation':'das Auto → kein','errorTag':'negation','guidance':null,'minWords':null,'maxWords':null},
       {'type':'MULTIPLE_CHOICE','question':'Er kommt heute ___.','options':['nicht','kein','keine'],'answerIndex':0,'accepted':[],'answer':null,
        'explanation':'Verb → nicht','errorTag':'negation','guidance':null,'minWords':null,'maxWords':null},
       {'type':'FILL_BLANK','question':'Das ist ___ Problem.','options':[],'answerIndex':null,'accepted':['kein'],'answer':null,
        'explanation':'das Problem → kein','errorTag':'negation','guidance':null,'minWords':null,'maxWords':null},
       {'type':'FILL_BLANK','question':'Wir haben ___ Zeit.','options':[],'answerIndex':null,'accepted':['keine'],'answer':null,
        'explanation':'die Zeit → keine','errorTag':'negation','guidance':null,'minWords':null,'maxWords':null}]}""";

  @Test
  void practiceSetsAreGeneratedOnceReusedAndGradedOnTheServer() throws Exception {
    jdbc.update("delete from ai_practice_sets where topic = 'negation'");
    TestAuth.Session s = student();
    getAs(s, "/api/ai/practice/topics").andExpect(status().isOk()).andExpect(jsonPath("$.cefr").value("A1"));

    ai.reply(GRAMMAR_SET);
    Map<String, Object> req = Map.of("skill", "GRAMMAR", "topic", "negation", "explainIn", "fr");
    JsonNode set = body(send(s, post("/api/ai/practice/sets"), req).andExpect(status().isOk()));
    assertThat(set.get("reused").asBoolean()).isFalse();
    assertThat(set.get("items")).hasSize(4);
    String raw = set.toString();
    assertThat(raw).doesNotContain("answerIndex").doesNotContain("accepted").doesNotContain("explanation");

    // Another student at the same level gets the stored set: no new provider call.
    TestAuth.Session other = student();
    JsonNode again = body(send(other, post("/api/ai/practice/sets"), req).andExpect(status().isOk()));
    assertThat(again.get("id").asText()).isEqualTo(set.get("id").asText());
    assertThat(again.get("reused").asBoolean()).isTrue();
    assertThat(ai.calls()).isEqualTo(1);

    String id = set.get("id").asText();
    List<Map<String, Object>> answers = new ArrayList<>();
    answers.add(Map.of("choice", 0));
    answers.add(Map.of("choice", 1));
    answers.add(Map.of("text", "Kein."));
    answers.add(Map.of("text", "kein"));
    JsonNode result = body(send(s, post("/api/ai/practice/sets/" + id + "/submit"), Map.of("answers", answers))
        .andExpect(status().isOk()));
    assertThat(result.get("scorePercent").asInt()).isEqualTo(50);
    assertThat(result.at("/items/1/correctAnswer").asText()).isEqualTo("nicht");
    assertThat(result.at("/items/1/explanation").asText()).isEqualTo("Verb → nicht");
    send(s, post("/api/ai/practice/sets/" + id + "/submit"), Map.of("answers", answers)).andExpect(status().isConflict());

    // Reports: two students withdraw a set.
    send(s, post("/api/ai/practice/sets/" + id + "/report"), Map.of()).andExpect(status().isNoContent());
    send(s, post("/api/ai/practice/sets/" + id + "/report"), Map.of()).andExpect(status().isNoContent()); // idempotent
    send(other, post("/api/ai/practice/sets/" + id + "/report"), Map.of()).andExpect(status().isNoContent());
    assertThat(jdbc.queryForObject("select reports from ai_practice_sets where id = ?::uuid", Integer.class, id)).isEqualTo(2);
    TestAuth.Session third = student();
    ai.reply(GRAMMAR_SET);
    JsonNode fresh = body(send(third, post("/api/ai/practice/sets"), req).andExpect(status().isOk()));
    assertThat(fresh.get("id").asText()).isNotEqualTo(id);

    // Unknown set / topic.
    send(s, post("/api/ai/practice/sets/" + UUID.randomUUID() + "/submit"), Map.of("answers", answers)).andExpect(status().isNotFound());
    send(s, post("/api/ai/practice/sets"), Map.of("skill", "GRAMMAR", "topic", "rocket_science")).andExpect(status().isBadRequest());
  }

  // ------------------------------------------------------------------ grading ----------

  @Test
  void gradingFollowsTheRubricAndIsCachedPerAnswer() throws Exception {
    TestAuth.Session s = student();
    UUID exercise = UUID.randomUUID();
    AnswerEvaluator.Request req = new AnswerEvaluator.Request(s.userId(), exercise, AnswerEvaluator.Kind.SHORT_ANSWER,
        "Écris où tu habites.", "Phrase complète\nwohnen conjugué\nin + ville", "Ich wohne in Tunis.", List.of(),
        "Ich wohne in Sfax.", "A1");
    ai.reply("{'criteria':[{'number':1,'met':true},{'number':2,'met':true},{'number':3,'met':true}],"
        + "'matchedAcceptedAnswer':null,'verdict':'CORRECT','confidence':0.95,'feedback':'Très bien.'}");
    var v = evaluator.evaluate(req).orElseThrow();
    assertThat(v.correct()).isTrue();
    assertThat(ai.requests.get(0).tier()).isEqualTo(StructuredAi.Tier.LIGHT);
    assertThat(ai.requests.get(0).input()).contains("1. Phrase complète").contains("3. in + ville");

    // Same answer (different spacing/case) → cached verdict, no new call.
    var again = evaluator.evaluate(new AnswerEvaluator.Request(s.userId(), exercise, AnswerEvaluator.Kind.SHORT_ANSWER,
        req.prompt(), req.rubric(), req.sampleAnswer(), List.of(), "  ich wohne   in Sfax. ", "A1"));
    assertThat(again).isPresent();
    assertThat(ai.calls()).isEqualTo(1);

    // Provider down → no verdict (the answer stays pending), never an exception for the student.
    ai.fail(true);
    assertThat(evaluator.evaluate(new AnswerEvaluator.Request(s.userId(), exercise, AnswerEvaluator.Kind.SHORT_ANSWER,
        req.prompt(), req.rubric(), req.sampleAnswer(), List.of(), "Ich lebe in Sousse.", "A1"))).isEmpty();
  }

  // ------------------------------------------------------------------ placement --------

  Map<String, Integer> answerKey() throws Exception {
    JsonNode bank = json.readTree(getClass().getResourceAsStream("/placement/items.json"));
    Map<String, Integer> key = new HashMap<>();
    bank.get("items").forEach(i -> key.put(i.get("id").asText(), i.get("answer").asInt()));
    return key;
  }

  @Test
  void placementClimbsToB2AndPlacesWithinTheAvailableCourse() throws Exception {
    TestAuth.Session s = student();
    Map<String, Integer> key = answerKey();
    JsonNode p = body(send(s, post("/api/placement/start"), Map.of()).andExpect(status().isCreated()));
    String raw = p.toString();
    assertThat(raw).doesNotContain("\"answer\"");
    int asked = 0;
    while ("QUESTIONS".equals(p.get("stage").asText())) {
      String item = p.at("/question/itemId").asText();
      p = body(send(s, post("/api/placement/answer"), Map.of("itemId", item, "choice", key.get(item))).andExpect(status().isOk()));
      asked++;
    }
    assertThat(asked).isEqualTo(16);
    assertThat(p.get("stage").asText()).isEqualTo("WRITING");
    assertThat(p.get("writingPrompt").asText()).contains("Homeoffice");

    JsonNode result = body(send(s, post("/api/placement/finish"), Map.of()).andExpect(status().isOk()));
    assertThat(result.get("overall").asText()).isEqualTo("B2");
    assertThat(result.at("/skills/LISTENING").asText()).isEqualTo("B2");
    // The sample course ends at A1: the student is placed at the highest available level.
    assertThat(result.get("applied").asBoolean()).isTrue();
    assertThat(result.get("placedCefr").asText()).isEqualTo("A1");
    assertThat(jdbc.queryForObject("select current_level_id::text from student_profiles where user_id = ?", String.class, s.userId()))
        .isEqualTo("20000000-0000-4000-8000-0000000000a1");
    getAs(s, "/api/placement/result").andExpect(status().isOk()).andExpect(jsonPath("$.overall").value("B2"));
    getAs(s, "/api/placement").andExpect(status().isOk()).andExpect(jsonPath("$.current").doesNotExist());
    assertThat(ai.calls()).isZero(); // objective part costs nothing
  }

  @Test
  void placementWritingSampleIsAddedAsASkillButNeverRaisesTheOverallLevel() throws Exception {
    TestAuth.Session s = student();
    JsonNode p = body(send(s, post("/api/placement/start"), Map.of()).andExpect(status().isCreated()));
    // Rejects stale question ids.
    send(s, post("/api/placement/answer"), Map.of("itemId", "b2-g1", "choice", 0)).andExpect(status().isConflict());
    while ("QUESTIONS".equals(p.get("stage").asText())) {
      Map<String, Object> dontKnow = new HashMap<>();
      dontKnow.put("itemId", p.at("/question/itemId").asText());
      dontKnow.put("choice", null);
      p = body(send(s, post("/api/placement/answer"), dontKnow).andExpect(status().isOk()));
    }
    ai.reply("{'isGerman':true,'estimatedLevel':'B1','confidence':0.8,'comment':'Bon texte.','strengths':['Wortschatz'],'weaknesses':['Kasus']}");
    JsonNode result = body(send(s, post("/api/placement/writing"),
        Map.of("text", "Ich heiße Amira und wohne in Tunis. Ich arbeite gern mit Menschen und möchte in Deutschland als Pflegerin arbeiten."))
        .andExpect(status().isOk()));
    assertThat(result.get("overall").asText()).isEqualTo("A0");
    assertThat(result.at("/skills/WRITING").asText()).isEqualTo("B1");
    assertThat(result.at("/writing/comment").asText()).isEqualTo("Bon texte.");
    assertThat(result.get("applied").asBoolean()).isFalse(); // A0 is not above the current A0
  }

  // ------------------------------------------------------------------ admin ------------

  @Test
  void adminSeesUsageAndCostStudentsDoNot() throws Exception {
    TestAuth.Session s = student();
    getAs(s, "/api/admin/ai/usage").andExpect(status().isForbidden());

    String email = TestAuth.uniqueEmail();
    TestAuth.Session a = TestAuth.register(mvc, json, email, "Passwort123");
    jdbc.update("insert into user_roles (user_id, role_id) values (?, 3)", a.userId());
    var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("email", email, "password", "Passwort123")))).andReturn().getResponse();
    TestAuth.Session admin = TestAuth.toSession(res, json, email);

    getAs(admin, "/api/admin/ai/usage").andExpect(status().isOk())
        .andExpect(jsonPath("$.provider").value("scripted"))
        .andExpect(jsonPath("$.monthlyTokenBudget").isNumber())
        .andExpect(jsonPath("$.features").isArray());
    ai.reply("{'german':'danke'}");
    send(admin, post("/api/admin/ai/check"), Map.of()).andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
  }
}

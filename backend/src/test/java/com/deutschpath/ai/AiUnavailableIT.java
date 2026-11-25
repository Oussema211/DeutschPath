package com.deutschpath.ai;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Without GEMINI_API_KEY: AI features say so clearly, everything else keeps working. */
class AiUnavailableIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  @Test
  void aiFeaturesReportUnavailableButPlacementStillWorks() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(post("/api/student/onboarding").header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("learningGoal", "WORK", "dailyMinutes", 10, "startLevel", "A0"))))
        .andExpect(status().isOk());

    mvc.perform(get("/api/ai/status").header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
    mvc.perform(post("/api/ai/writing").header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("text", "Ich wohne in Tunis und lerne Deutsch."))))
        .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
    mvc.perform(post("/api/ai/practice/sets").header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("skill", "VOCABULARY", "topic", "family", "explainIn", "en"))))
        .andExpect(status().isServiceUnavailable());
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));

    mvc.perform(post("/api/placement/start").header("Authorization", s.bearer()))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.stage").value("QUESTIONS"))
        .andExpect(jsonPath("$.aiAvailable").value(false));
  }

  @Test
  void aiEndpointsRequireAuthentication() throws Exception {
    mvc.perform(get("/api/ai/status")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/placement/start")).andExpect(status().isUnauthorized());
  }
}

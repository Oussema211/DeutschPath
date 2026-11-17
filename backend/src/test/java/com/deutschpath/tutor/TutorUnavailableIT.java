package com.deutschpath.tutor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Default configuration (no provider / key): the app works, the tutor says it is unavailable. */
class TutorUnavailableIT extends IntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  @Test
  void tutorReportsUnavailableAndStoresNothing() throws Exception {
    TestAuth.Session s = TestAuth.register(mvc, json);
    mvc.perform(get("/api/tutor/status").header("Authorization", s.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.available").value(false));

    String res = mvc.perform(post("/api/tutor/conversations").header("Authorization", s.bearer())
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    String id = json.readTree(res).get("id").asText();

    mvc.perform(post("/api/tutor/conversations/" + id + "/messages").header("Authorization", s.bearer())
            .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Hallo\"}"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("TUTOR_UNAVAILABLE"));
    mvc.perform(get("/api/tutor/conversations/" + id + "/messages").header("Authorization", s.bearer()))
        .andExpect(jsonPath("$.length()").value(0));
  }
}

package com.deutschpath.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/** Registers real users through the public API and returns their tokens. */
public final class TestAuth {
  private TestAuth() {}

  public record Session(String accessToken, Cookie refreshCookie, UUID userId, String email) {
    public String bearer() {
      return "Bearer " + accessToken;
    }
  }

  public static String uniqueEmail() {
    return "student-" + UUID.randomUUID() + "@test.tn";
  }

  public static Session register(MockMvc mvc, ObjectMapper json) throws Exception {
    return register(mvc, json, uniqueEmail(), "Passwort123");
  }

  public static Session register(MockMvc mvc, ObjectMapper json, String email, String password)
      throws Exception {
    String body =
        json.writeValueAsString(
            java.util.Map.of("email", email, "password", password, "displayName", "Test Student"));
    MockHttpServletResponse res =
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse();
    return toSession(res, json, email);
  }

  public static Session toSession(MockHttpServletResponse res, ObjectMapper json, String email)
      throws Exception {
    JsonNode node = json.readTree(res.getContentAsString());
    return new Session(
        node.get("accessToken").asText(),
        res.getCookie("dp_refresh"),
        UUID.fromString(node.at("/user/id").asText()),
        email);
  }
}

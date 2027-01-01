package com.deutschpath.studytime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

class StudyTimeIT extends IntegrationTest {
  private static final Instant NOON = Instant.parse("2026-12-01T11:00:00Z");

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired StudyTimeService service;

  private int seconds(UUID user, String day) {
    return jdbc.queryForObject(
        "select coalesce(sum(seconds), 0) from study_time_daily where user_id = ? and study_date = ?",
        Integer.class, user, LocalDate.parse(day));
  }

  @Test
  void neverCreditsMoreThanTheElapsedTime() throws Exception {
    UUID user = TestAuth.register(mvc, json).userId();
    service.credit(user, 30, NOON);
    service.credit(user, 30, NOON.plusSeconds(30));
    assertThat(seconds(user, "2026-12-01")).isEqualTo(60);

    // A second tab reporting the same half minute adds nothing but the 5 real seconds.
    service.credit(user, 30, NOON.plusSeconds(35));
    assertThat(seconds(user, "2026-12-01")).isEqualTo(65);

    // After a long break only the claimed slice counts; a late, older report counts for nothing.
    service.credit(user, 30, NOON.plusSeconds(3600));
    service.credit(user, 30, NOON.plusSeconds(3000));
    assertThat(seconds(user, "2026-12-01")).isEqualTo(95);
  }

  @Test
  void carriesSubSecondRemaindersInsteadOfLosingThem() throws Exception {
    UUID user = TestAuth.register(mvc, json).userId();
    service.credit(user, 10, NOON);
    for (int i = 1; i <= 4; i++) service.credit(user, 15, NOON.plusMillis(i * 9_750L));
    assertThat(seconds(user, "2026-12-01")).isEqualTo(10 + 39);
  }

  @Test
  void daysFollowTunisTime() throws Exception {
    UUID user = TestAuth.register(mvc, json).userId();
    service.credit(user, 20, Instant.parse("2026-12-01T22:59:00Z")); // 23:59 in Tunis
    service.credit(user, 20, Instant.parse("2026-12-01T23:01:00Z")); // 00:01 the next day
    assertThat(seconds(user, "2026-12-01")).isEqualTo(20);
    assertThat(seconds(user, "2026-12-02")).isEqualTo(20);
  }

  @Test
  void apiReportsOnlyMyTimeAndValidatesTheSlice() throws Exception {
    TestAuth.Session me = TestAuth.register(mvc, json);
    TestAuth.Session other = TestAuth.register(mvc, json);
    mvc.perform(get("/api/student/study-time")).andExpect(status().isUnauthorized());

    mvc.perform(post("/api/student/study-time").header("Authorization", me.bearer())
            .contentType(MediaType.APPLICATION_JSON).content("{\"seconds\":30}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.todaySeconds").value(30))
        .andExpect(jsonPath("$.weekSeconds").value(30))
        .andExpect(jsonPath("$.totalSeconds").value(30))
        .andExpect(jsonPath("$.week.length()").value(7))
        .andExpect(jsonPath("$.week[6].seconds").value(30));
    for (String bad : new String[] {"{\"seconds\":0}", "{\"seconds\":61}", "{}"}) {
      mvc.perform(post("/api/student/study-time").header("Authorization", me.bearer())
          .contentType(MediaType.APPLICATION_JSON).content(bad)).andExpect(status().isBadRequest());
    }
    mvc.perform(get("/api/student/study-time").header("Authorization", other.bearer()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.totalSeconds").value(0));
  }
}

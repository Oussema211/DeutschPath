package com.deutschpath.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.deutschpath.ai.GeminiQuota.QuotaExhausted;
import com.deutschpath.common.config.AiProperties;
import com.deutschpath.support.IntegrationTest;
import com.deutschpath.support.TestAuth;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

/** Many students on one free key: real client, real limits, and a local stand-in for Google. */
@TestPropertySource(properties = {
  "app.ai.free-tier.enabled=true",
  "app.ai.free-tier.requests-per-minute=1000",
  "app.ai.free-tier.requests-per-day=100",
  "app.ai.free-tier.strong-requests-per-minute=1000",
  "app.ai.free-tier.strong-requests-per-day=10",
  "app.ai.gemini.api-key=test-key",
  "app.ai.gemini.model=main",
  "app.ai.gemini.light-model=light",
  "app.tutor.gemini-model=strong"
})
class GeminiFreeTierIT extends IntegrationTest {
  static final Map<String, AtomicInteger> received = new ConcurrentHashMap<>();
  static HttpServer google;

  @DynamicPropertySource
  static void fakeGoogle(DynamicPropertyRegistry r) throws Exception {
    ObjectMapper json = new ObjectMapper();
    google = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    google.setExecutor(Executors.newCachedThreadPool());
    google.createContext("/", ex -> {
      String model = json.readTree(ex.getRequestBody()).path("model").asText();
      received.computeIfAbsent(model, m -> new AtomicInteger()).incrementAndGet();
      byte[] b = """
          {"model":"%s","status":"completed","steps":[{"type":"model_output","content":[{"type":"text","text":"Hallo!"}]}],
           "usage":{"total_input_tokens":10,"total_output_tokens":5}}""".formatted(model).getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(200, b.length);
      try (var os = ex.getResponseBody()) {
        os.write(b);
      }
    });
    google.start();
    r.add("app.ai.gemini.base-url", () -> "http://127.0.0.1:" + google.getAddress().getPort());
  }

  @AfterAll
  static void stop() {
    google.stop(0);
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  @Autowired AiProperties props;
  @Autowired PlatformTransactionManager txm;

  @BeforeEach
  void clean() {
    received.clear();
    jdbc.update("delete from ai_provider_daily");
    jdbc.update("delete from tutor_usage_daily");
    jdbc.update("delete from ai_usage_daily");
  }

  @Test
  void fortyStudentsAtOnceNeverPassTheLimitAndEveryoneGetsAnswers() throws Exception {
    int students = 40;
    List<TestAuth.Session> sessions = new ArrayList<>();
    List<String> chats = new ArrayList<>();
    for (int i = 0; i < students; i++) {
      TestAuth.Session s = TestAuth.register(mvc, json);
      send(s, "/api/student/onboarding", Map.of("learningGoal", "PFLEGE", "dailyMinutes", 20, "startLevel", "A0"));
      sessions.add(s);
      chats.add(json.readTree(send(s, "/api/tutor/conversations", Map.of()).getContentAsString()).path("id").asText());
    }

    int[] answered = new int[students];
    ConcurrentHashMap<String, AtomicInteger> refusals = new ConcurrentHashMap<>();
    // 4 rounds, all students at once in each: 160 questions for 110 requests.
    try (var pool = Executors.newFixedThreadPool(20)) {
      for (int round = 0; round < 4; round++) {
        List<Future<?>> jobs = new ArrayList<>();
        for (int i = 0; i < students; i++) {
          int n = i;
          jobs.add(pool.submit(() -> {
            var res = send(sessions.get(n), "/api/tutor/conversations/" + chats.get(n) + "/messages", Map.of("content", "Hallo"));
            if (res.getStatus() / 100 == 2) answered[n]++;
            else refusals.computeIfAbsent(res.getStatus() + " " + json.readTree(res.getContentAsString()).path("code").asText(),
                k -> new AtomicInteger()).incrementAndGet();
            return null;
          }));
        }
        for (Future<?> f : jobs) f.get();
      }
    }

    assertThat(received.get("strong").get()).isEqualTo(10);
    assertThat(received.get("main").get()).isLessThanOrEqualTo(100);
    assertThat(java.util.Arrays.stream(answered).min().getAsInt()).isGreaterThanOrEqualTo(2);
    assertThat(refusals.keySet()).isSubsetOf("429 TUTOR_DAY_FULL", "429 TUTOR_QUOTA_EXCEEDED");
  }

  @Test
  void theShareShrinksWithMoreStudents() throws Exception {
    GeminiQuota q = quota(100, 1000, new MutableClock());
    var day = java.time.LocalDate.parse("2027-01-01");
    var me = userId(TestAuth.register(mvc, json));
    assertThat(q.share(me, day, false).left()).isEqualTo(6); // 90 / 15
    for (int i = 0; i < 30; i++) {
      jdbc.update("insert into tutor_usage_daily (user_id, usage_date, messages) values (?, ?, 1)", userId(TestAuth.register(mvc, json)), day.minusDays(1));
    }
    assertThat(q.share(me, day, false).left()).isEqualTo(3); // 90 / 30, yesterday's crowd
    jdbc.update("insert into tutor_usage_daily (user_id, usage_date, messages) values (?, ?, 3)", me, day);
    assertThat(q.share(me, day, false)).isEqualTo(new GeminiQuota.Share(0, false));
  }

  @Test
  void minuteLimitPauseAfterGoogles429AndDailyReset() {
    MutableClock clock = new MutableClock();
    GeminiQuota q = quota(5, 2, clock);
    q.acquire("main", false);
    q.acquire("main", false);
    assertThatThrownBy(() -> q.acquire("main", true)).isInstanceOfSatisfying(QuotaExhausted.class, e -> assertThat(e.dayFull()).isFalse());
    clock.plus(Duration.ofSeconds(61));
    q.acquire("main", false);

    q.throttled("main");
    clock.plus(Duration.ofSeconds(59));
    assertThatThrownBy(() -> q.acquire("main", false)).isInstanceOf(QuotaExhausted.class);
    clock.plus(Duration.ofSeconds(2));
    q.acquire("main", false);
    q.throttled("main"); // again: two minutes this time
    clock.plus(Duration.ofSeconds(90));
    assertThatThrownBy(() -> q.acquire("main", false)).isInstanceOf(QuotaExhausted.class);
    clock.plus(Duration.ofSeconds(60));
    q.acquire("main", false);

    clock.plus(Duration.ofSeconds(61));
    assertThatThrownBy(() -> q.acquire("main", false)).isInstanceOfSatisfying(QuotaExhausted.class, e -> assertThat(e.dayFull()).isTrue());
    clock.plus(Duration.ofDays(1));
    q.acquire("main", false);
  }

  @Test
  void aShortBurstWaitsForItsTurn() {
    MutableClock clock = new MutableClock();
    GeminiQuota q = quota(50, 1, clock);
    q.acquire("main", false);
    clock.plus(Duration.ofMillis(59_700));
    long t = System.nanoTime();
    q.acquire("main", true);
    assertThat(Duration.ofNanos(System.nanoTime() - t)).isGreaterThanOrEqualTo(Duration.ofMillis(290));
  }

  // ------------------------------------------------------------------ helpers ----------

  GeminiQuota quota(int perDay, int perMinute, Clock clock) {
    return new GeminiQuota(new AiProperties(true, props.gemini(), props.limits(), props.pricing(),
        new AiProperties.FreeTier(true, perMinute, perDay, 1, 1, Duration.ofSeconds(2)), 180), jdbc, txm, clock);
  }

  java.util.UUID userId(TestAuth.Session s) throws Exception {
    return jdbc.queryForObject("select id from users order by created_at desc limit 1", java.util.UUID.class);
  }

  org.springframework.mock.web.MockHttpServletResponse send(TestAuth.Session s, String url, Object body) throws Exception {
    return mvc.perform(post(url).header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body))).andReturn().getResponse();
  }

  static final class MutableClock extends Clock {
    private Instant now = Instant.parse("2027-01-01T12:00:00Z");

    void plus(Duration d) {
      now = now.plus(d);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId z) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}

package com.deutschpath.ai;

import com.deutschpath.tutor.LlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

/** Mock provider for tests: replies with scripted JSON (or failures) and records every request. */
public class ScriptedAi implements StructuredAi {
  static final ObjectMapper JSON = new ObjectMapper();

  final List<Request> requests = new ArrayList<>();
  final ConcurrentLinkedDeque<Object> replies = new ConcurrentLinkedDeque<>();

  public void reset() {
    requests.clear();
    replies.clear();
  }

  /** JSON text with single quotes allowed for readability. */
  public void reply(String json) {
    try {
      replies.add(JSON.readTree(json.replace('\'', '"')));
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
  }

  public void replyInvalid() {
    replies.add("INVALID");
  }

  public void fail(boolean retryable) {
    replies.add(new LlmClient.LlmException("scripted failure", retryable, null));
  }

  public int calls() {
    return requests.size();
  }

  @Override
  public boolean available() {
    return true;
  }

  @Override
  public String provider() {
    return "scripted";
  }

  @Override
  public String model(Tier tier) {
    return tier == Tier.LIGHT ? "scripted-light" : "scripted-main";
  }

  @Override
  public synchronized Result generate(Request request) {
    requests.add(request);
    Object next = replies.poll();
    if (next == null) throw new IllegalStateException("No scripted reply left");
    if (next instanceof LlmClient.LlmException e) throw e;
    if ("INVALID".equals(next)) return new Result(null, "scripted", model(request.tier()), 100, 20, false);
    return new Result((JsonNode) next, "scripted", model(request.tier()), 1000, 200, false);
  }
}

package com.deutschpath.tutor;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.helpers.BetaMessageAccumulator;
import com.anthropic.models.beta.messages.BetaRawMessageStreamEvent;
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaFallbacksParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlockParam;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.deutschpath.common.config.AppProperties;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Claude adapter (official Anthropic Java SDK).
 *
 * <ul>
 *   <li>The stable teacher instructions are the first system block, marked for prompt caching; the
 *       per-student context comes after the breakpoint so it never invalidates the cached prefix.
 *   <li>Effort is explicit (default low: conversational tutoring) — thinking is adaptive by default.
 *   <li>Server-side refusal fallbacks are enabled ("default" routing); a remaining refusal is
 *       surfaced as {@link LlmClient.Finish#REFUSED}, never as an answer.
 *   <li>Only text blocks are returned to the student; prompts and keys are never logged.
 * </ul>
 */
public class AnthropicLlmClient implements LlmClient {
  private static final Logger log = LoggerFactory.getLogger(AnthropicLlmClient.class);
  static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

  private final AnthropicClient client;
  private final AppProperties.Tutor cfg;

  public AnthropicLlmClient(AppProperties.Tutor cfg) {
    this.cfg = cfg;
    this.client =
        AnthropicOkHttpClient.builder()
            .apiKey(cfg.apiKey())
            .baseUrl(cfg.baseUrl())
            .timeout(cfg.requestTimeout())
            .maxRetries(2)
            .build();
  }

  @Override
  public boolean available() {
    return true;
  }

  @Override
  public String provider() {
    return "anthropic";
  }

  @Override
  public String model() {
    return cfg.model();
  }

  @Override
  public Result complete(Request request) {
    BetaMessage response = call(() -> client.beta().messages().create(params(request)));
    return toResult(response);
  }

  /**
   * True token streaming: text deltas are forwarded as they arrive; the accumulator rebuilds the
   * final message so usage and stop reason are recorded exactly as for {@link #complete}.
   */
  @Override
  public Result stream(Request request, java.util.function.Consumer<String> onText) {
    BetaMessage message =
        call(() -> {
          BetaMessageAccumulator acc = BetaMessageAccumulator.create();
          try (StreamResponse<BetaRawMessageStreamEvent> events =
              client.beta().messages().createStreaming(params(request))) {
            events.stream()
                .peek(acc::accumulate)
                .flatMap(e -> e.contentBlockDelta().stream())
                .flatMap(d -> d.delta().text().stream())
                .forEach(t -> onText.accept(t.text()));
          }
          return acc.message();
        });
    return toResult(message);
  }

  private MessageCreateParams params(Request request) {
    MessageCreateParams.Builder params =
        MessageCreateParams.builder()
            .model(cfg.model())
            .maxTokens(request.maxOutputTokens())
            .systemOfBetaTextBlockParams(
                List.of(
                    BetaTextBlockParam.builder()
                        .text(request.stableInstructions())
                        .cacheControl(BetaCacheControlEphemeral.builder().build())
                        .build(),
                    BetaTextBlockParam.builder().text(request.studentContext()).build()))
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.of(cfg.effort())).build())
            .addBeta(FALLBACK_BETA)
            .fallbacks(BetaFallbacksParam.ofDefault());
    for (Turn t : request.turns()) {
      if (t.role() == Role.USER) params.addUserMessage(t.text());
      else params.addAssistantMessage(t.text());
    }
    return params.build();
  }

  /** Maps SDK failures onto {@link LlmException} (retryable vs not); never logs prompts or keys. */
  private static BetaMessage call(java.util.function.Supplier<BetaMessage> request) {
    try {
      return request.get();
    } catch (RateLimitException e) {
      throw new LlmException("Provider rate limit", true, e);
    } catch (UnauthorizedException e) {
      log.error("Tutor provider rejected the API key (check TUTOR_API_KEY)");
      throw new LlmException("Provider authentication failed", false, e);
    } catch (BadRequestException e) {
      log.error("Tutor provider rejected the request: {}", e.errorType().map(Object::toString).orElse("unknown"));
      throw new LlmException("Provider rejected the request", false, e);
    } catch (InternalServerException e) {
      throw new LlmException("Provider error", true, e);
    } catch (AnthropicServiceException e) {
      throw new LlmException("Provider error " + e.statusCode(), e.statusCode() >= 500, e);
    } catch (AnthropicIoException e) {
      throw new LlmException("Provider unreachable", true, e);
    }
  }

  private Result toResult(BetaMessage response) {
    String text =
        response.content().stream()
            .map(BetaContentBlock::text)
            .flatMap(java.util.Optional::stream)
            .map(b -> b.text())
            .collect(Collectors.joining("\n"))
            .trim();
    BetaStopReason stop = response.stopReason().orElse(null);
    Finish finish =
        BetaStopReason.REFUSAL.equals(stop)
            ? Finish.REFUSED
            : BetaStopReason.MAX_TOKENS.equals(stop)
                ? Finish.TRUNCATED
                : BetaStopReason.END_TURN.equals(stop) ? Finish.COMPLETE : Finish.OTHER;
    var usage = response.usage();
    return new Result(
        text,
        finish,
        provider(),
        response.model().toString(),
        usage.inputTokens(),
        usage.outputTokens(),
        usage.cacheReadInputTokens().orElse(0L),
        usage.cacheCreationInputTokens().orElse(0L));
  }
}

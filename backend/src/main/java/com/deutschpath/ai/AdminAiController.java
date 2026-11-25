package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.tutor.LlmClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** AI usage and estimated cost for the current month, and a provider connectivity check. */
@RestController
@RequestMapping("/api/admin/ai")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
@Tag(name = "Admin · AI")
@SecurityRequirement(name = "bearer")
public class AdminAiController {
  private final AiUsageRepository usage;
  private final AiProperties props;
  private final StructuredAi ai;
  private final LlmClient tutor;
  private final AiGateway gateway;

  public AdminAiController(
      AiUsageRepository usage,
      AiProperties props,
      @org.springframework.beans.factory.annotation.Qualifier("structuredAi") StructuredAi ai,
      @org.springframework.beans.factory.annotation.Qualifier("llmClient") LlmClient tutor,
      AiGateway gateway) {
    this.usage = usage;
    this.props = props;
    this.ai = ai;
    this.tutor = tutor;
    this.gateway = gateway;
  }

  public record FeatureUsage(String feature, long requests, long inputTokens, long outputTokens, long audioSeconds, long students, double estimatedUsd) {}

  public record UsageReport(
      LocalDate from,
      String provider,
      String model,
      String lightModel,
      String tutorProvider,
      long monthlyTokenBudget,
      long tokensUsed,
      double budgetUsedPercent,
      long activeStudents,
      double estimatedUsd,
      double estimatedUsdPerActiveStudent,
      List<FeatureUsage> features) {}

  @GetMapping("/usage")
  @Operation(summary = "This month's AI usage per feature with an estimated cost (USD)")
  public UsageReport usage() {
    LocalDate from = gateway.today().withDayOfMonth(1);
    AiProperties.Pricing p = props.pricing();
    List<FeatureUsage> features = usage.totalsSince(from).stream()
        .map(t -> {
          boolean light = "GRADING".equals(t.feature());
          double in = light ? p.lightInputPerMillion() : p.inputPerMillion();
          double out = light ? p.lightOutputPerMillion() : p.outputPerMillion();
          double usd = (t.inputTokens() * in + t.outputTokens() * out) / 1_000_000.0;
          return new FeatureUsage(t.feature(), t.requests(), t.inputTokens(), t.outputTokens(), t.audioSeconds(), t.students(), round(usd));
        })
        .toList();
    long tokens = features.stream().mapToLong(f -> f.inputTokens() + f.outputTokens()).sum();
    double usd = features.stream().mapToDouble(FeatureUsage::estimatedUsd).sum();
    long active = usage.activeStudentsSince(from);
    return new UsageReport(from, ai.provider(), ai.model(StructuredAi.Tier.STANDARD), ai.model(StructuredAi.Tier.LIGHT),
        tutor.available() ? tutor.provider() : "none",
        props.limits().monthlyTokenBudget(), tokens,
        round(100.0 * tokens / props.limits().monthlyTokenBudget()), active, round(usd),
        active == 0 ? 0 : round(usd / active), features);
  }

  public record CheckResult(boolean ok, String provider, String model, long inputTokens, long outputTokens) {}

  /** One tiny structured call (~100 tokens) to verify the API key, model name and JSON mode. */
  @PostMapping("/check")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "Verify the AI provider configuration with one tiny request")
  public CheckResult check() {
    if (!gateway.available()) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", "No AI provider is configured (GEMINI_API_KEY).");
    }
    try {
      StructuredAi.Result r = ai.generate(new StructuredAi.Request(StructuredAi.Tier.STANDARD,
          "Answer with the requested JSON only.", "Translate 'thank you' into German.", List.of(),
          Schema.object(Schema.props("german", Schema.string("the translation"))), 50));
      boolean ok = r.json() != null && r.json().path("german").isTextual();
      return new CheckResult(ok, r.provider(), r.model(), r.inputTokens(), r.outputTokens());
    } catch (LlmClient.LlmException e) {
      throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_CHECK_FAILED", "Provider check failed: " + e.getMessage());
    }
  }

  private static double round(double v) {
    return Math.round(v * 10000) / 10000.0;
  }
}

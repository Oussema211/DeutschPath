package com.deutschpath.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * AI learning features (app.ai.*): the Gemini provider, per-feature quotas and the global cost
 * ceiling. The API key comes from GEMINI_API_KEY only and never leaves the backend.
 */
@Validated
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
    /* Master switch: false disables every AI call (writing, speaking, grading, practice, placement writing). */
    boolean enabled,
    @Valid @NotNull Gemini gemini,
    @Valid @NotNull Limits limits,
    @Valid @NotNull Pricing pricing,
    @Valid @NotNull FreeTier freeTier,
    /* Writing submissions and cached AI answers older than this are deleted. */
    @Min(1) int retentionDays) {

  public boolean geminiConfigured() {
    return enabled && gemini.apiKey() != null && !gemini.apiKey().isBlank();
  }

  /** One free Gemini key shared by everyone; limits stay a little below Google's (see GeminiQuota). */
  public record FreeTier(
      /* false once billing is enabled for the key. */
      boolean enabled,
      /* GEMINI_MODEL and GEMINI_LIGHT_MODEL, each. */
      @Min(1) int requestsPerMinute,
      @Min(1) int requestsPerDay,
      /* Any other model (stronger tutor model, server voice): much smaller free allowance. */
      @Min(1) int strongRequestsPerMinute,
      @Min(1) int strongRequestsPerDay,
      /* How long a request may wait for its turn when many students ask at once. */
      @NotNull Duration maxWait) {}

  public record Gemini(
      String apiKey,
      /* e.g. https://generativelanguage.googleapis.com/v1beta (the Interactions API lives below it). */
      @NotBlank String baseUrl,
      /* Sent as the Api-Revision header; blank sends none. */
      String apiRevision,
      /* Quality-sensitive work: tutor chat, writing and speaking feedback, practice generation. */
      @NotBlank String model,
      /* High-volume, simple work: short-answer grading. */
      @NotBlank String lightModel,
      /* Optional thinking_level (minimal|low|medium|high). Blank = model default (cheapest). */
      String thinkingLevel,
      @NotNull Duration requestTimeout,
      @Min(0) @Max(4) int maxRetries) {}

  /** Cost controls. Every limit is enforced server-side before a provider call is made. */
  public record Limits(
      @Min(0) int writingPerDay,
      @Min(0) int speakingPerDay,
      @Min(0) int gradingPerDay,
      @Min(0) int practicePerDay,
      @Min(0) int placementPerDay,
      /* Seconds of recorded speech a student may send per day. */
      @Min(0) int speakingSecondsPerDay,
      @Min(5) @Max(120) int maxRecordingSeconds,
      @Min(100) @Max(10000) int maxWritingChars,
      /* Tokens (in + out) one student may use per day across these features (tutor has its own). */
      @Min(1) long dailyTokensPerStudent,
      /* Platform-wide ceiling for the month, tutor included. Reaching it pauses AI features. */
      @Min(1) long monthlyTokenBudget) {}

  /** USD per 1M tokens, used only to estimate cost in the admin usage report. */
  public record Pricing(
      @DecimalMin("0") double inputPerMillion,
      @DecimalMin("0") double outputPerMillion,
      @DecimalMin("0") double lightInputPerMillion,
      @DecimalMin("0") double lightOutputPerMillion,
      /* Server voice (TTS), USD per 1M characters spoken; 0 = not estimated. */
      @DecimalMin("0") double voicePerMillionChars,
      /* Live voice calls, USD per minute of call; 0 = not estimated. */
      @DecimalMin("0") double livePerMinute) {}
}

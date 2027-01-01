package com.deutschpath.tutor;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Real-time voice with the AI teacher (Gemini Live, app.live.*). Uses GEMINI_API_KEY; the browser
 * only ever receives a short-lived, single-use token locked to the teacher's configuration.
 */
@Validated
@ConfigurationProperties(prefix = "app.live")
public record LiveProperties(
    /* Off falls back to the classic voice mode (browser recognition + text-to-speech). */
    boolean enabled,
    /* Native-audio Live model, without the "models/" prefix. */
    @NotBlank String model,
    /* Prebuilt voice name (multilingual). */
    @NotBlank String voice,
    /* Seconds of live conversation per student per day (shares the project's free-tier rate limits fairly). */
    @Min(60) int dailySecondsPerStudent,
    /* One session never runs longer than this (the token expires); the student can start another. */
    @Min(60) @Max(1800) int maxSessionSeconds,
    /* Calls open at the same time on the whole site; above it students get the standard voice mode. */
    @Min(1) int maxConcurrent,
    /* wss URL of the constrained (ephemeral-token) Live endpoint. */
    @NotBlank String websocketUrl) {}

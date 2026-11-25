package com.deutschpath.ai;

/**
 * Wraps the optional Gemini adapter so other configurations (the tutor) can reuse the same
 * instance without a nullable bean. {@code client} is null when Gemini is not configured.
 */
public record GeminiHolder(GeminiClient client) {}

package com.jobtrack.ai;

public record LlmResult<T>(T value, int inputTokens, int outputTokens, String model) { }

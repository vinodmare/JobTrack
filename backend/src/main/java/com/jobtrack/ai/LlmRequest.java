package com.jobtrack.ai;

public record LlmRequest(String systemPrompt, String userPrompt, String model) { }

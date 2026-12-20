package com.jobtrack.ai;

public class AnalysisUnavailableException extends RuntimeException {
    public AnalysisUnavailableException(Throwable cause) { super("AI analysis is temporarily unavailable", cause); }

    public String userMessage() {
        if (getCause() instanceof LlmProviderException provider) return provider.userMessage();
        if (getCause() instanceof InvalidLlmResponseException || getCause() instanceof InvalidAnalysisException) {
            return "The AI provider returned an incomplete report. Please try again.";
        }
        return "AI analysis is temporarily unavailable. Please try again.";
    }
}

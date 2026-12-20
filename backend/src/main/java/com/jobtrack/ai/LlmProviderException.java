package com.jobtrack.ai;

public class LlmProviderException extends RuntimeException {
    private final int status;
    private final String providerCode;

    public LlmProviderException(Throwable cause) { this(0, "", cause); }

    public LlmProviderException(int status, String providerCode, Throwable cause) {
        super("The configured AI provider is unavailable", cause);
        this.status = status;
        this.providerCode = providerCode == null ? "" : providerCode;
    }

    public int status() { return status; }
    public String providerCode() { return providerCode; }

    public String userMessage() {
        switch (providerCode) {
            case "credit_balance_exhausted":
                return "OpenAI API credits are exhausted. Add credits in the OpenAI API billing dashboard, then try again.";
            case "project_spend_limit_exceeded", "organization_spend_limit_exceeded", "api_key_spend_limit_exceeded",
                    "organization_usage_limit_exceeded", "usage_limit_exceeded", "insufficient_quota":
                return "The OpenAI API billing or usage limit was reached. Review the API account limits before trying again.";
            case "rate_limit_exceeded", "slow_down":
                return "The AI provider request rate limit was reached. Wait briefly before trying again.";
            default:
                break;
        }
        return switch (status) {
            case 400, 404 -> "The AI provider rejected the request or model. Check OPENAI_MODEL and the provider configuration.";
            case 401, 403 -> "The AI provider rejected the configured credentials or model access. Check the backend configuration.";
            case 429 -> "The AI provider rate or usage limit was reached. Check the API account limits and try again later.";
            case 0 -> "The backend could not reach the AI provider or the request timed out. Please try again.";
            default -> "The AI provider is temporarily unavailable. Please try again.";
        };
    }
}

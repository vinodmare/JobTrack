package com.jobtrack.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AiConfiguration {
    @Bean
    LlmClient llmClient(ObjectMapper mapper, RestClient.Builder restClientBuilder,
                        @Value("${app.ai.provider:local}") String provider,
                        @Value("${app.ai.api-key:}") String apiKey,
                        @Value("${app.ai.base-url:https://api.openai.com/v1}") String baseUrl,
                        @Value("${app.ai.model:gpt-4o-mini}") String model,
                        @Value("${app.ai.connect-timeout-seconds:10}") int connectTimeoutSeconds,
                        @Value("${app.ai.read-timeout-seconds:120}") int readTimeoutSeconds,
                        LocalResumeAnalyzer localResumeAnalyzer) {
        if ("fake".equalsIgnoreCase(provider)) return new FakeLlmClient(mapper);
        if ("local".equalsIgnoreCase(provider)) return new LocalLlmClient(mapper, localResumeAnalyzer);
        if (!"openai-compatible".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("AI_PROVIDER must be local, fake, or openai-compatible");
        }
        if (apiKey == null || apiKey.isBlank()) return new LocalLlmClient(mapper, localResumeAnalyzer);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(Math.max(1, connectTimeoutSeconds)));
        factory.setReadTimeout(Duration.ofSeconds(Math.max(1, readTimeoutSeconds)));
        RestClient client = restClientBuilder.requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
        return new OpenAiCompatibleLlmClient(client, mapper,
                baseUrl.replaceAll("/+$", "") + "/chat/completions", model);
    }

    @Bean
    Clock analysisClock() { return Clock.systemUTC(); }
}

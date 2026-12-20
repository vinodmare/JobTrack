package com.jobtrack.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import com.jobtrack.career.dto.CareerGuidanceReport;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Uses Chat Completions structured outputs for reports. */
public class OpenAiCompatibleLlmClient implements LlmClient {
    private static final Set<String> KNOWN_PROVIDER_CODES = Set.of(
            "credit_balance_exhausted", "project_spend_limit_exceeded", "organization_spend_limit_exceeded",
            "api_key_spend_limit_exceeded", "organization_usage_limit_exceeded", "usage_limit_exceeded",
            "insufficient_quota", "rate_limit_exceeded", "slow_down");
    private static final String RESUME_ANALYSIS_SCHEMA = """
            {
              "type":"object","additionalProperties":false,
              "required":["overallScore","atsScore","summary","skillsDetected","experienceYears","sectionFeedback","improvementSuggestions","jobMatch","subScores","strengths","weaknesses","suggestions","missingKeywords","targetRole"],
              "properties":{
                "overallScore":{"type":"integer","minimum":0,"maximum":100},
                "atsScore":{"type":"integer","minimum":0,"maximum":100},
                "summary":{"type":"string","minLength":1,"maxLength":1200},
                "skillsDetected":{"type":"array","maxItems":40,"items":{"type":"string","minLength":1,"maxLength":80}},
                "experienceYears":{"type":["integer","null"],"minimum":0,"maximum":60},
                "sectionFeedback":{"type":"object","additionalProperties":false,
                  "required":["summary","experience","education","skills","projects"],
                  "properties":{
                    "summary":{"type":"string","minLength":1,"maxLength":400},
                    "experience":{"type":"string","minLength":1,"maxLength":400},
                    "education":{"type":"string","minLength":1,"maxLength":400},
                    "skills":{"type":"string","minLength":1,"maxLength":400},
                    "projects":{"type":"string","minLength":1,"maxLength":400}
                  }
                },
                "improvementSuggestions":{"type":"array","maxItems":12,"items":{"type":"string","minLength":1,"maxLength":500}},
                "jobMatch":{"anyOf":[
                  {"type":"object","additionalProperties":false,"required":["score","matchedSkills","missingSkills","verdict"],
                    "properties":{
                      "score":{"type":"integer","minimum":0,"maximum":100},
                      "matchedSkills":{"type":"array","maxItems":40,"items":{"type":"string","minLength":1,"maxLength":80}},
                      "missingSkills":{"type":"array","maxItems":40,"items":{"type":"string","minLength":1,"maxLength":80}},
                      "verdict":{"type":"string","minLength":1,"maxLength":120}
                    }
                  },
                  {"type":"null"}
                ]},
                "subScores":{"type":"object","additionalProperties":false,
                  "required":["impact","clarity","keywords","formattingAts","structure"],
                  "properties":{
                    "impact":{"type":"integer","minimum":0,"maximum":100},
                    "clarity":{"type":"integer","minimum":0,"maximum":100},
                    "keywords":{"type":"integer","minimum":0,"maximum":100},
                    "formattingAts":{"type":"integer","minimum":0,"maximum":100},
                    "structure":{"type":"integer","minimum":0,"maximum":100}
                  }
                },
                "strengths":{"type":"array","minItems":1,"maxItems":8,"items":{"type":"string","minLength":1,"maxLength":400}},
                "weaknesses":{"type":"array","minItems":1,"maxItems":8,"items":{"type":"string","minLength":1,"maxLength":400}},
                "suggestions":{"type":"array","maxItems":8,"items":{"type":"object","additionalProperties":false,
                  "required":["originalBullet","rewrittenBullet","reason"],
                  "properties":{
                    "originalBullet":{"type":"string","minLength":1,"maxLength":600},
                    "rewrittenBullet":{"type":"string","minLength":1,"maxLength":700},
                    "reason":{"type":"string","minLength":1,"maxLength":400}
                  }
                }},
                "missingKeywords":{"type":"array","maxItems":20,"items":{"type":"string","minLength":1,"maxLength":100}},
                "targetRole":{"type":["string","null"],"maxLength":160}
              }
            }
            """;
    private static final String CAREER_GUIDANCE_SCHEMA = """
            {"type":"object","additionalProperties":false,"required":["careerSummary","nextActions","skillRoadmap","applicationStrategy","interviewPlan","questionsToReflectOn"],"properties":{
              "careerSummary":{"type":"string","maxLength":2000},
              "nextActions":{"type":"array","minItems":1,"maxItems":8,"items":{"type":"object","additionalProperties":false,"required":["title","action","reason","timeframe","resumeEvidence"],"properties":{"title":{"type":"string","maxLength":120},"action":{"type":"string","maxLength":600},"reason":{"type":"string","maxLength":500},"timeframe":{"type":"string","maxLength":60},"resumeEvidence":{"type":"string","maxLength":500}}}},
              "skillRoadmap":{"type":"array","maxItems":8,"items":{"type":"object","additionalProperties":false,"required":["skill","reason","practice"],"properties":{"skill":{"type":"string","maxLength":100},"reason":{"type":"string","maxLength":500},"practice":{"type":"string","maxLength":500}}}},
              "applicationStrategy":{"type":"array","minItems":1,"maxItems":8,"items":{"type":"string","maxLength":500}},
              "interviewPlan":{"type":"array","minItems":1,"maxItems":8,"items":{"type":"string","maxLength":500}},
              "questionsToReflectOn":{"type":"array","maxItems":8,"items":{"type":"string","maxLength":500}}
            }}
            """;
    private final RestClient client;
    private final ObjectMapper mapper;
    private final String endpoint;
    private final String model;

    public OpenAiCompatibleLlmClient(RestClient client, ObjectMapper mapper, String endpoint, String model) {
        this.client = client;
        this.mapper = mapper;
        this.endpoint = endpoint;
        this.model = model;
    }

    @Override
    public <T> T generateJson(LlmRequest request, Class<T> schema) {
        return generateJsonWithUsage(request, schema).value();
    }

    @Override
    public <T> LlmResult<T> generateJsonWithUsage(LlmRequest request, Class<T> schema) {
        Object responseFormat = Map.of("type", "json_object");
        if (schema == ResumeAnalysisReport.class) {
            try {
                responseFormat = Map.of("type", "json_schema", "json_schema", Map.of("name", "resume_analysis", "strict", true,
                        "schema", mapper.readTree(RESUME_ANALYSIS_SCHEMA)));
            } catch (java.io.IOException ex) {
                throw new IllegalStateException("Resume analysis JSON schema is invalid", ex);
            }
        } else if (schema == CareerGuidanceReport.class) {
            try {
                responseFormat = Map.of("type", "json_schema", "json_schema", Map.of("name", "career_guidance", "strict", true,
                        "schema", mapper.readTree(CAREER_GUIDANCE_SCHEMA)));
            } catch (java.io.IOException ex) {
                throw new IllegalStateException("Career guidance JSON schema is invalid", ex);
            }
        }
        Map<String, Object> body = Map.of(
                "model", request.model(),
                "response_format", responseFormat,
                "messages", List.of(
                        Map.of("role", "system", "content", request.systemPrompt()),
                        Map.of("role", "user", "content", request.userPrompt())));
        JsonNode response;
        try {
            response = client.post().uri(endpoint).body(body).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            throw new LlmProviderException(ex.getStatusCode().value(), providerErrorCode(ex), ex);
        } catch (RestClientException ex) {
            throw new LlmProviderException(ex);
        }
        if (response == null) throw new LlmProviderException(new IllegalStateException("Empty provider response"));
        String finishReason = response.at("/choices/0/finish_reason").asText("");
        if ((!finishReason.isEmpty() && !"stop".equals(finishReason))
                || response.at("/choices/0/message/refusal").isTextual()) {
            throw new InvalidLlmResponseException();
        }
        JsonNode contentNode = response.at("/choices/0/message/content");
        if (!contentNode.isTextual() || contentNode.asText().isBlank()) throw new InvalidLlmResponseException();

        T value;
        try {
            value = mapper.readValue(contentNode.asText(), schema);
        } catch (Exception ex) {
            throw new InvalidLlmResponseException(ex);
        }
        int inputTokens = nonNegative(response.path("usage").path("prompt_tokens").asInt(0));
        int outputTokens = nonNegative(response.path("usage").path("completion_tokens").asInt(0));
        return new LlmResult<>(value, inputTokens, outputTokens, model);
    }

    @Override public String modelName() { return model; }

    private String providerErrorCode(RestClientResponseException ex) {
        try {
            JsonNode error = mapper.readTree(ex.getResponseBodyAsByteArray()).path("error");
            String code = error.path("code").asText("");
            if (KNOWN_PROVIDER_CODES.contains(code)) return code;
            String type = error.path("type").asText("");
            return KNOWN_PROVIDER_CODES.contains(type) ? type : "";
        } catch (java.io.IOException | RuntimeException ignored) {
            return "";
        }
    }

    private static int nonNegative(int value) { return Math.max(0, value); }
}

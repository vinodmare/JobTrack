package com.jobtrack.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import com.jobtrack.career.dto.CareerGuidanceReport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleLlmClientTest {
    private static final String ENDPOINT = "https://llm.example.invalid/v1/chat/completions";
    private static final String VALID_REPORT = "{\"overallScore\":78,\"atsScore\":80,\"summary\":\"Clear technical focus\",\"skillsDetected\":[\"Java\"],\"experienceYears\":3,\"sectionFeedback\":{\"summary\":\"Tighten it\",\"experience\":\"Add results\",\"education\":\"Clear\",\"skills\":\"Group\",\"projects\":\"Explain\"},\"improvementSuggestions\":[\"Add verified outcomes\"],\"jobMatch\":null,\"subScores\":{\"impact\":76,\"clarity\":82,\"keywords\":73,\"formattingAts\":80,\"structure\":79},\"strengths\":[\"Clear focus\"],\"weaknesses\":[\"Add outcomes\"],\"suggestions\":[],\"missingKeywords\":[\"Docker\"],\"targetRole\":null}";

    @Test
    void readsStrictJsonSchemaContentAndUsageWithoutLoggingOrReturningRawText() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String response = "{\"choices\":[{\"message\":{\"content\":" + quote(VALID_REPORT) + "}}],\"usage\":{\"prompt_tokens\":43,\"completion_tokens\":19}}";
        server.expect(requestTo(ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("json_schema")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"strict\":true")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleLlmClient(builder.build(), new ObjectMapper(), ENDPOINT, "test-model");

        LlmResult<ResumeAnalysisReport> result = client.generateJsonWithUsage(
                new LlmRequest("rules", "safe resume", "test-model"), ResumeAnalysisReport.class);

        assertThat(result.value().overallScore()).isEqualTo(78);
        assertThat(result.inputTokens()).isEqualTo(43);
        assertThat(result.outputTokens()).isEqualTo(19);
        assertThat(result.model()).isEqualTo("test-model");
        server.verify();
    }

    @Test
    void rejectsMalformedModelJsonWithoutExposingIt() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess(
                "{\"choices\":[{\"message\":{\"content\":\"private raw response\"}}]}", MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleLlmClient(builder.build(), new ObjectMapper(), ENDPOINT, "test-model");

        assertThatThrownBy(() -> client.generateJson(new LlmRequest("rules", "safe", "test-model"), ResumeAnalysisReport.class))
                .isInstanceOf(InvalidLlmResponseException.class).hasMessageNotContaining("private raw response");
        server.verify();
    }

    @Test
    void sendsCareerGuidanceUsingStrictStructuredOutputSchema() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String careerReport = "{\"careerSummary\":\"Ground the plan in verified resume evidence.\",\"nextActions\":[{\"title\":\"Add outcomes\",\"action\":\"Describe a measurable result you can verify.\",\"reason\":\"The resume lists work without an outcome.\",\"timeframe\":\"This week\",\"resumeEvidence\":\"The project section lists a backend service.\"}],\"skillRoadmap\":[],\"applicationStrategy\":[\"Prioritize roles aligned with the listed Java experience.\"],\"interviewPlan\":[\"Prepare a true example from the backend project.\"],\"questionsToReflectOn\":[]}";
        String response = "{\"choices\":[{\"message\":{\"content\":" + quote(careerReport) + "}}]}";
        server.expect(requestTo(ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("career_guidance")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"strict\":true")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleLlmClient(builder.build(), new ObjectMapper(), ENDPOINT, "test-model");

        CareerGuidanceReport result = client.generateJson(new LlmRequest("career rules", "safe resume", "test-model"), CareerGuidanceReport.class);

        assertThat(result.nextActions()).hasSize(1);
        assertThat(result.nextActions().getFirst().title()).isEqualTo("Add outcomes");
        server.verify();
    }

    private static String quote(String value) throws Exception { return new ObjectMapper().writeValueAsString(value); }
}

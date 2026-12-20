package com.jobtrack.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import com.jobtrack.interview.dto.InterviewAnswerFeedback;
import com.jobtrack.interview.dto.InterviewPreparationReport;
import com.jobtrack.career.dto.CareerGuidanceReport;
import java.util.List;

/** Stable offline response for local demos and all automated tests. */
public class FakeLlmClient implements LlmClient {
    private final ObjectMapper mapper;

    public FakeLlmClient(ObjectMapper mapper) { this.mapper = mapper; }

    @Override
    public <T> T generateJson(LlmRequest request, Class<T> schema) {
        return schema.cast(sample(request, schema));
    }

    @Override
    public <T> LlmResult<T> generateJsonWithUsage(LlmRequest request, Class<T> schema) {
        return new LlmResult<>(generateJson(request, schema), 0, 0, modelName());
    }

    @Override
    public String modelName() { return "jobtrack-fake-v1"; }

    private Object sample(LlmRequest request, Class<?> schema) {
        if (schema == InterviewPreparationReport.class) {
            return new InterviewPreparationReport(List.of(
                    new InterviewPreparationReport.Question("Technical", "How would you design a Spring Boot REST endpoint for a job application?",
                            "Use a validated request DTO, keep ownership checks in the service, and return a response DTO. Connect each example to a project you have actually built.",
                            "Use the backend projects and skills that are actually present in your resume.", List.of("Explains validation", "Explains ownership", "Gives a concrete example")),
                    new InterviewPreparationReport.Question("SQL", "How would you use an index to improve a slow application query, and how would you verify the change?",
                            "Identify the filter and sort columns, inspect the query plan, add a focused index, and compare the plan and measured latency.",
                            "Use a database task you have actually worked on; do not claim an optimization you did not perform.", List.of("Connects index to query shape", "Mentions EXPLAIN", "Uses measured results")),
                    new InterviewPreparationReport.Question("System design", "How would you design a reliable job-application tracking service?",
                            "Start with user-scoped application data, validated APIs, a relational schema, health checks, and observable background work. Explain trade-offs at the scale you have actually handled.",
                            "Ground the answer in project architecture that is present in your resume.", List.of("Clarifies requirements", "Explains data ownership", "Discusses reliability trade-offs")),
                    new InterviewPreparationReport.Question("Behavioural", "Tell me about a difficult bug you solved. Use the STAR structure.",
                            "Describe a real situation, the task you owned, the actions you took, and a result you can verify. Do not invent metrics.",
                            "Choose a real project example from your resume; add details only if you can support them.", List.of("Clear situation and task", "Specific actions", "Verifiable result")),
                    new InterviewPreparationReport.Question("HR", "What would you like to learn in your first three months in this role?",
                            "Connect your answer to the role's responsibilities and explain how you would learn the team's systems.",
                            "Your resume provides the technical background; state your learning goals in your own words.", List.of("Role-specific", "Practical", "Communicates curiosity"))),
                    List.of("Read the supplied role description for product and team context.", "Use only verified company facts from the employer's own materials."),
                    List.of("What would success look like after 90 days?", "How does the team review and deploy changes?"));
        }
        if (schema == InterviewAnswerFeedback.class) {
            return new InterviewAnswerFeedback(70, "Good starting point. Add a specific example from your own experience and explain the result without guessing metrics.",
                    List.of("Addressed the question", "Could include clearer actions", "Add a verifiable outcome"));
        }
        if (schema == CareerGuidanceReport.class) {
            return new CareerGuidanceReport(
                    "DEMO ONLY — this is a sample plan and does not analyze your resume.",
                    List.of(new CareerGuidanceReport.NextAction("Review role requirements",
                            "Compare the role description with skills you can demonstrate in your work.",
                            "The offline demo does not interpret resume content.", "Before using this report",
                            "No resume evidence was evaluated in demo mode.")),
                    List.of(),
                    List.of("Review the target role description and note which requirements you can demonstrate from real work."),
                    List.of("Prepare one truthful project example that shows your role, actions, and verifiable outcome."),
                    List.of("Which role requirements can you support with a concrete example?"));
        }
        ResumeAnalysisReport report = new ResumeAnalysisReport(0, 0,
                "DEMO ONLY — this placeholder report is not based on your uploaded resume. Select the local provider for text analysis.",
                List.of(), null,
                new ResumeAnalysisReport.SectionFeedback("Demo feedback is unavailable.", "Demo feedback is unavailable.",
                        "Demo feedback is unavailable.", "Demo feedback is unavailable.", "Demo feedback is unavailable."),
                List.of("Set AI_PROVIDER=local and rebuild the backend to use local resume analysis."), null,
                new ResumeAnalysisReport.SubScores(0, 0, 0, 0, 0),
                List.of("Demo mode is enabled; no conclusions about your resume were generated."),
                List.of("Resume-specific feedback is unavailable until an AI provider is configured."),
                List.of(), List.of(),
                request.userPrompt().contains("Target role: ") ? extractRole(request.userPrompt()) : null);
        return mapper.convertValue(report, ResumeAnalysisReport.class);
    }

    private static String extractRole(String prompt) {
        int start = prompt.indexOf("Target role: ") + "Target role: ".length();
        int end = prompt.indexOf('\n', start);
        String value = end < 0 ? prompt.substring(start) : prompt.substring(start, end);
        return value.isBlank() || value.equals("(not provided)") ? null : value;
    }

}

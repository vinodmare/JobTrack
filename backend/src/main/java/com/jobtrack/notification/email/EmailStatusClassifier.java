package com.jobtrack.notification.email;

import com.jobtrack.application.entity.ApplicationStatus;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Deterministic, auditable rules. This never updates an application by itself. */
@Component
public class EmailStatusClassifier {
    public record Classification(ApplicationStatus status, String signal) { }

    public Optional<Classification> classify(String subject, String body) {
        String text = ((subject == null ? "" : subject) + " " + (body == null ? "" : body)).toLowerCase(Locale.ROOT);
        if (containsAny(text, "offer", "pleased to offer", "congratulations")) return Optional.of(new Classification(ApplicationStatus.OFFER, "offer"));
        if (containsAny(text, "rejection", "regret to inform", "not moving forward", "unsuccessful")) return Optional.of(new Classification(ApplicationStatus.REJECTED, "rejection"));
        if (containsAny(text, "interview", "schedule a call", "interview availability")) return Optional.of(new Classification(ApplicationStatus.INTERVIEW, "interview"));
        if (containsAny(text, "screening", "assessment", "application received", "recruiter")) return Optional.of(new Classification(ApplicationStatus.SCREENING, "screening"));
        return Optional.empty();
    }

    private static boolean containsAny(String value, String... signals) {
        for (String signal : signals) if (value.contains(signal)) return true;
        return false;
    }
}

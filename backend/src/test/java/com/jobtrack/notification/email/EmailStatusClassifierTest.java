package com.jobtrack.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobtrack.application.entity.ApplicationStatus;
import org.junit.jupiter.api.Test;

class EmailStatusClassifierTest {
    private final EmailStatusClassifier classifier = new EmailStatusClassifier();

    @Test
    void recognizesInterviewOfferRejectionAndScreeningSignals() {
        assertThat(classifier.classify("Interview invitation", "Acme would like to meet"))
                .contains(new EmailStatusClassifier.Classification(ApplicationStatus.INTERVIEW, "interview"));
        assertThat(classifier.classify("Offer from Acme", "Congratulations"))
                .contains(new EmailStatusClassifier.Classification(ApplicationStatus.OFFER, "offer"));
        assertThat(classifier.classify("Application update", "We regret to inform you"))
                .contains(new EmailStatusClassifier.Classification(ApplicationStatus.REJECTED, "rejection"));
        assertThat(classifier.classify("Assessment invitation", "Please complete this test"))
                .contains(new EmailStatusClassifier.Classification(ApplicationStatus.SCREENING, "screening"));
    }

    @Test
    void ignoresMailWithoutARecognizedSignal() {
        assertThat(classifier.classify("Monthly newsletter", "Company news and events")).isEmpty();
    }
}

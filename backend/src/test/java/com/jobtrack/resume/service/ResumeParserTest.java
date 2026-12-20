package com.jobtrack.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobtrack.ResumePdfFixtures;
import com.jobtrack.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

class ResumeParserTest {

    private final ResumeParser parser = new ResumeParser(new DefaultResourceLoader());

    @Test
    void extractsSectionsSkillsEducationAndYearsWithoutContactDetails() {
        ParsedResume parsed = parser.parse(ResumePdfFixtures.validPdf());

        assertThat(parsed.sections()).containsKeys("Summary", "Skills", "Experience", "Education");
        assertThat(parsed.skills()).contains("Java", "Spring Boot", "SQL", "Docker");
        assertThat(parsed.estimatedYearsExperience()).isEqualTo(4);
        assertThat(parsed.education()).contains("Bachelor of Computer Science");
        assertThat(parsed.contactStrippedText()).doesNotContain("alex@example.invalid", "555 123 4567", "10 Example Road");
    }

    @Test
    void rejectsBadMagicCorruptEncryptedTextlessAndOverTenPagePdfs() {
        assertThatThrownBy(() -> parser.parse("not a PDF".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("does not contain a PDF");
        assertThatThrownBy(() -> parser.parse("%PDF-corrupt".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("corrupt");
        assertThatThrownBy(() -> parser.parse(ResumePdfFixtures.encryptedPdf()))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Encrypted");
        assertThatThrownBy(() -> parser.parse(ResumePdfFixtures.manyPagePdf()))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("10 pages");
        assertThatThrownBy(() -> parser.parse(ResumePdfFixtures.textPdf()))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("no extractable text");
    }

    @Test
    void stripsShortLabeledPhoneNumbersAndPostalCodesWithoutDroppingEmploymentDates() {
        ParsedResume parsed = parser.parse(ResumePdfFixtures.textPdf(
                "Experience:", "Engineer 2020 - 2024", "Contact: 555-1234", "Bengaluru, Karnataka 560001",
                "Education:", "Bachelor of Science"));

        assertThat(parsed.contactStrippedText()).contains("Engineer 2020 - 2024", "Bachelor of Science")
                .doesNotContain("555-1234", "560001");
    }
}

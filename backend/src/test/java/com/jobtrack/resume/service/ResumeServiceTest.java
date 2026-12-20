package com.jobtrack.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jobtrack.exception.BadRequestException;
import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.repository.ResumeRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ResumeServiceTest {

    private final ResumeRepository resumes = mock(ResumeRepository.class);
    private final ResumeParser parser = mock(ResumeParser.class);
    private final FileStorage storage = mock(FileStorage.class);
    private final ResumeService service = new ResumeService(resumes, parser, storage, 5 * 1024 * 1024L);
    private final ParsedResume parsed = new ParsedResume("Java engineer", java.util.Map.of("Skills", List.of("Java")),
            List.of("Java"), 3, List.of());

    @Test
    void storesAValidatedPdfAndMakesTheFirstUploadPrimary() {
        byte[] bytes = "%PDF-valid".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(parser.parse("resume.pdf", bytes)).thenReturn(parsed);
        when(resumes.lockOwner(7L)).thenReturn(7L);
        when(resumes.existsByUserId(7L)).thenReturn(false);
        when(storage.store(7L, bytes)).thenReturn("7/private-id.pdf");
        when(resumes.saveAndFlush(any(Resume.class))).thenAnswer(call -> call.getArgument(0));

        var response = service.upload(7L, new MockMultipartFile("file", "resume.pdf", "application/pdf", bytes));

        assertThat(response.primary()).isTrue();
        assertThat(response.sha256()).hasSize(64);
        assertThat(response.parsed().skills()).contains("Java");
        verify(storage).store(7L, bytes);
    }

    @Test
    void rejectsUnsupportedExtensionsBeforeParsingOrStoring() {
        assertThatThrownBy(() -> service.upload(7L, new MockMultipartFile("file", "resume.txt", "text/plain", "text".getBytes())))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Only PDF and DOCX");
        verifyNoInteractions(resumes, parser, storage);
    }

    @Test
    void rejectsFilesOverFiveMiBBeforeReadingOrParsing() {
        byte[] tooLarge = new byte[5 * 1024 * 1024 + 1];
        assertThatThrownBy(() -> service.upload(7L, new MockMultipartFile("file", "resume.pdf", "application/pdf", tooLarge)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("5 MB");
        verifyNoInteractions(resumes, parser, storage);
    }

    @Test
    void deletionRemovesThePrivateFileAndOwnerScopedRow() {
        Resume resume = new Resume(7L, "resume.pdf", "7/private-id.pdf", 10, "hash", "text", Instant.now(), true);
        when(resumes.findByIdAndUserId(12L, 7L)).thenReturn(java.util.Optional.of(resume));

        service.delete(7L, 12L);

        verify(storage).delete("7/private-id.pdf");
        verify(resumes).delete(resume);
    }
}

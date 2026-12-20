package com.jobtrack.resume.service;

import com.jobtrack.exception.BadRequestException;
import com.jobtrack.exception.NotFoundException;
import com.jobtrack.exception.UnauthorizedException;
import com.jobtrack.resume.dto.ResumeResponse;
import com.jobtrack.resume.dto.ResumeSummaryResponse;
import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.repository.ResumeRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ResumeService {

    private static final int MAX_FILENAME_LENGTH = 255;
    private static final int FALLBACK_MAX_SIZE = 5 * 1024 * 1024;

    private final ResumeRepository resumes;
    private final ResumeParser parser;
    private final FileStorage storage;
    private final long maxSizeBytes;
    private com.jobtrack.notification.email.MailQueueService mailQueue;

    public ResumeService(ResumeRepository resumes, ResumeParser parser, FileStorage storage,
                         @Value("${app.resume.max-size-bytes:5242880}") long maxSizeBytes) {
        this.resumes = resumes;
        this.parser = parser;
        this.storage = storage;
        this.maxSizeBytes = maxSizeBytes > 0 ? Math.min(maxSizeBytes, FALLBACK_MAX_SIZE) : FALLBACK_MAX_SIZE;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setMailQueue(com.jobtrack.notification.email.MailQueueService mailQueue) { this.mailQueue = mailQueue; }

    @Transactional
    public ResumeResponse upload(long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BadRequestException("Choose a PDF or DOCX file to upload", "file");
        if (file.getSize() > maxSizeBytes) throw new BadRequestException("The resume must be 5 MB or smaller", "file");
        String filename = safeFilename(file.getOriginalFilename());
        String lowerName = filename.toLowerCase(Locale.ROOT);
        if (!lowerName.endsWith(".pdf") && !lowerName.endsWith(".docx")) {
            throw new BadRequestException("Only PDF and DOCX files are supported", "file");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (java.io.IOException ex) {
            throw new BadRequestException("The uploaded resume could not be read", "file");
        }
        if (bytes.length != file.getSize() || bytes.length > maxSizeBytes) {
            throw new BadRequestException("The resume must be 5 MB or smaller", "file");
        }
        ParsedResume parsed = parser.parse(filename, bytes);

        if (resumes.lockOwner(userId) == null) throw new UnauthorizedException("Authentication required");
        boolean primary = !resumes.existsByUserId(userId);
        String key = storage.store(userId, bytes);
        Resume resume = new Resume(userId, filename, key, bytes.length, sha256(bytes),
                parsed.contactStrippedText(), Instant.now(), primary);
        try {
            Resume saved = resumes.saveAndFlush(resume);
            if (mailQueue != null) mailQueue.enqueue(userId, "RESUME_ACTIVITY", "Resume uploaded to JobTrack",
                    "Your resume " + filename + " was uploaded and parsed successfully.", "resume-upload:" + saved.getId());
            return ResumeResponse.from(saved, parsed);
        } catch (DataIntegrityViolationException ex) {
            storage.delete(key);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<ResumeSummaryResponse> list(long userId) {
        return resumes.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(resume -> ResumeSummaryResponse.from(resume, parser.parseStoredText(resume.getParsedText())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ResumeResponse get(long userId, long resumeId) {
        Resume resume = findOwned(userId, resumeId);
        return ResumeResponse.from(resume, parser.parseStoredText(resume.getParsedText()));
    }

    @Transactional
    public ResumeResponse setPrimary(long userId, long resumeId) {
        if (resumes.lockOwner(userId) == null) throw new UnauthorizedException("Authentication required");
        resumes.clearPrimary(userId);
        Resume resume = findOwned(userId, resumeId);
        resume.setPrimary(true);
        Resume saved = resumes.saveAndFlush(resume);
        return ResumeResponse.from(saved, parser.parseStoredText(saved.getParsedText()));
    }

    @Transactional
    public void delete(long userId, long resumeId) {
        Resume resume = findOwned(userId, resumeId);
        storage.delete(resume.getStoredKey());
        resumes.delete(resume);
    }

    private Resume findOwned(long userId, long resumeId) {
        return resumes.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume not found"));
    }

    private static String safeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new BadRequestException("The uploaded PDF needs a filename", "file");
        }
        String basename = originalFilename.replace('\\', '/');
        basename = basename.substring(basename.lastIndexOf('/') + 1).strip()
                .replaceAll("[\\p{Cntrl}]", "");
        if (basename.isBlank() || basename.length() > MAX_FILENAME_LENGTH) {
            throw new BadRequestException("The PDF filename must be between 1 and 255 characters", "file");
        }
        return basename;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}

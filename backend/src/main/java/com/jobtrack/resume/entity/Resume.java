package com.jobtrack.resume.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "resumes")
public class Resume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "stored_key", nullable = false, length = 512)
    private String storedKey;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "parsed_text", nullable = false, columnDefinition = "longtext")
    private String parsedText;

    @Column(name = "parsed_at", nullable = false)
    private Instant parsedAt;

    @Column(name = "is_primary", nullable = false)
    private boolean isPrimary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Resume() { }

    public Resume(Long userId, String originalFilename, String storedKey, long sizeBytes,
                  String sha256, String parsedText, Instant parsedAt, boolean primary) {
        this.userId = userId;
        this.originalFilename = originalFilename;
        this.storedKey = storedKey;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.parsedText = parsedText;
        this.parsedAt = parsedAt;
        this.isPrimary = primary;
    }

    @PrePersist
    void onCreate() { this.createdAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getOriginalFilename() { return originalFilename; }
    public String getStoredKey() { return storedKey; }
    public long getSizeBytes() { return sizeBytes; }
    public String getSha256() { return sha256; }
    public String getParsedText() { return parsedText; }
    public Instant getParsedAt() { return parsedAt; }
    public boolean isPrimary() { return isPrimary; }
    public Instant getCreatedAt() { return createdAt; }

    public void setPrimary(boolean primary) { this.isPrimary = primary; }
}

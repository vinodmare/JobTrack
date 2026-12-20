package com.jobtrack.application.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_tags")
public class ApplicationTag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id", nullable = false, updatable = false)
    private Long applicationId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false, length = 40)
    private String tag;

    protected ApplicationTag() { }

    public ApplicationTag(Long userId, Long applicationId, String tag) {
        this.userId = userId;
        this.applicationId = applicationId;
        this.tag = tag;
    }

    public Long getApplicationId() { return applicationId; }
    public Long getUserId() { return userId; }
    public String getTag() { return tag; }
}

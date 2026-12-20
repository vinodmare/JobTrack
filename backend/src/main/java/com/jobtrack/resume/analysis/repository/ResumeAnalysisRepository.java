package com.jobtrack.resume.analysis.repository;

import com.jobtrack.resume.analysis.entity.ResumeAnalysis;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeAnalysisRepository extends JpaRepository<ResumeAnalysis, Long> {
    List<ResumeAnalysis> findAllByResumeIdAndUserIdOrderByCreatedAtDesc(long resumeId, long userId);
    Optional<ResumeAnalysis> findByIdAndResumeIdAndUserId(long id, long resumeId, long userId);
}

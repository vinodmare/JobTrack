package com.jobtrack.application.repository;

import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.entity.JobApplication;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobApplicationRepository
        extends JpaRepository<JobApplication, Long>, JpaSpecificationExecutor<JobApplication> {

    /** Every single-row lookup is scoped by owner, so a foreign id behaves exactly like a missing id. */
    Optional<JobApplication> findByIdAndUserId(Long id, Long userId);
    Optional<JobApplication> findByIdAndUserIdAndArchivedAtIsNull(Long id, Long userId);
    Optional<JobApplication> findByIdAndUserIdAndArchivedAtIsNotNull(Long id, Long userId);

    interface StatusCount {
        ApplicationStatus getStatus();
        long getTotal();
    }

    @Query("select a.status as status, count(a) as total from JobApplication a "
            + "where a.userId = :userId and a.archivedAt is null group by a.status")
    List<StatusCount> countByStatusForUser(@Param("userId") Long userId);
}

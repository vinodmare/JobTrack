package com.jobtrack.repository;

import com.jobtrack.entity.Interview;
import com.jobtrack.dto.UpcomingInterviewResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InterviewRepository extends JpaRepository<Interview, Long> {
    List<Interview> findByApplicationIdOrderByScheduledAtAsc(Long applicationId);
    Optional<Interview> findByIdAndApplicationId(Long id, Long applicationId);

    @Query("select new com.jobtrack.dto.UpcomingInterviewResponse(i.id, i.applicationId, a.company, a.roleTitle, i.type, i.scheduledAt) "
            + "from Interview i join JobApplication a on a.id = i.applicationId "
            + "where a.userId = :userId and a.archivedAt is null and i.scheduledAt >= :now "
            + "and (i.outcome is null or trim(i.outcome) = '') order by i.scheduledAt asc")
    List<UpcomingInterviewResponse> findUpcomingForUser(@Param("userId") Long userId,
                                                        @Param("now") Instant now,
                                                        Pageable pageable);
}

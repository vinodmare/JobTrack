package com.jobtrack.application.repository;

import com.jobtrack.application.entity.ApplicationStatusHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationStatusHistoryRepository extends JpaRepository<ApplicationStatusHistory, Long> {
    List<ApplicationStatusHistory> findByUserIdAndApplicationIdOrderByChangedAtAscIdAsc(Long userId,
                                                                                        Long applicationId);
}

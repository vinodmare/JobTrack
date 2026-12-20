package com.jobtrack.application.repository;

import com.jobtrack.application.entity.ApplicationTag;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApplicationTagRepository extends JpaRepository<ApplicationTag, Long> {

    @Query("select t from ApplicationTag t where t.userId = :userId and t.applicationId in :applicationIds")
    List<ApplicationTag> findForApplications(@Param("userId") Long userId,
                                             @Param("applicationIds") Collection<Long> applicationIds);

    @Modifying
    @Query("delete from ApplicationTag t where t.userId = :userId and t.applicationId = :applicationId")
    void deleteForApplication(@Param("userId") Long userId, @Param("applicationId") Long applicationId);
}

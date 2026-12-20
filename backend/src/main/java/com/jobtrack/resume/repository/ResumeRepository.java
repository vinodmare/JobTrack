package com.jobtrack.resume.repository;

import com.jobtrack.resume.entity.Resume;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResumeRepository extends JpaRepository<Resume, Long> {

    List<Resume> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Resume> findByIdAndUserId(Long id, Long userId);

    Optional<Resume> findFirstByUserIdAndIsPrimaryTrue(Long userId);

    boolean existsByUserId(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Resume r set r.isPrimary = false where r.userId = :userId and r.isPrimary = true")
    int clearPrimary(@Param("userId") Long userId);

    @Query(value = "select id from users where id = :userId for update", nativeQuery = true)
    Long lockOwner(@Param("userId") Long userId);

    void deleteAllByUserId(Long userId);
}

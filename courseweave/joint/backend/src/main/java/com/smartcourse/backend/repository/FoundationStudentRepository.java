package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.FoundationStudent;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoundationStudentRepository extends JpaRepository<FoundationStudent, Long> {
    Optional<FoundationStudent> findByStudentNoAndDeletedFalse(String studentNo);
    List<FoundationStudent> findByDeletedFalse();
    List<FoundationStudent> findByAdminClassNameAndDeletedFalse(String adminClassName);
}
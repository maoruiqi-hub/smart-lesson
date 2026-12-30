package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.StudentProfile;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUserIdAndDeletedFalse(Long userId);

    Optional<StudentProfile> findByStudentNoAndDeletedFalse(String studentNo);
}

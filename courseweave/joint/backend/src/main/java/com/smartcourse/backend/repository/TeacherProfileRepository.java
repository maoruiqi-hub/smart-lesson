package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.TeacherProfile;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeacherProfileRepository extends JpaRepository<TeacherProfile, Long> {
    Optional<TeacherProfile> findByUserIdAndDeletedFalse(Long userId);

    Optional<TeacherProfile> findByTeacherNoAndDeletedFalse(String teacherNo);
}

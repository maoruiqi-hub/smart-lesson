package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.FoundationTeacher;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoundationTeacherRepository extends JpaRepository<FoundationTeacher, Long> {
    Optional<FoundationTeacher> findByTeacherNoAndDeletedFalse(String teacherNo);
    List<FoundationTeacher> findByDeletedFalse();
}
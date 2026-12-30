package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.TeachingClass;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeachingClassRepository extends JpaRepository<TeachingClass, Long> {
    List<TeachingClass> findByTeacherIdAndDeletedFalse(Long teacherId);

    Optional<TeachingClass> findByInviteCodeAndDeletedFalse(String inviteCode);
}

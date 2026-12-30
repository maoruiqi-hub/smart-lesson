package com.smartcourse.backend.kingbase.repository;

import com.smartcourse.backend.kingbase.entity.KbStudentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface KbStudentProfileRepository extends JpaRepository<KbStudentProfile, Long> {
    Optional<KbStudentProfile> findByUserIdAndDeletedFalse(Long userId);
}

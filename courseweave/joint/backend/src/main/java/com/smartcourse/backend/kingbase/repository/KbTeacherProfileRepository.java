package com.smartcourse.backend.kingbase.repository;

import com.smartcourse.backend.kingbase.entity.KbTeacherProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface KbTeacherProfileRepository extends JpaRepository<KbTeacherProfile, Long> {
    Optional<KbTeacherProfile> findByUserIdAndDeletedFalse(Long userId);
}

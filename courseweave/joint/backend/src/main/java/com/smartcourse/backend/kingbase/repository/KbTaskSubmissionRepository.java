package com.smartcourse.backend.kingbase.repository;

import com.smartcourse.backend.kingbase.entity.KbTaskSubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface KbTaskSubmissionRepository extends JpaRepository<KbTaskSubmission, Long> {
    List<KbTaskSubmission> findByTaskIdAndDeletedFalse(Long taskId);
    List<KbTaskSubmission> findByStudentIdAndDeletedFalse(Long studentId);
}

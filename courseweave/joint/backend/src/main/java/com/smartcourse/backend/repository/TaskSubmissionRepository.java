package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.TaskSubmission;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskSubmissionRepository extends JpaRepository<TaskSubmission, Long> {
    List<TaskSubmission> findBySubmitFileUrl(String submitFileUrl);

    List<TaskSubmission> findByTaskId(Long taskId);

    List<TaskSubmission> findByTaskIdAndDeletedFalse(Long taskId);

    Optional<TaskSubmission> findByTaskIdAndStudentId(Long taskId, Long studentId);

    List<TaskSubmission> findByStudentIdAndDeletedFalse(Long studentId);
}

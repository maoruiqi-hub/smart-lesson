package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.ExamAttempt;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, Long> {
    @org.springframework.data.jpa.repository.Query("select a.taskId from ExamAttempt a where a.id = ?1")
    Optional<Long> taskForAttempt(Long id);

    interface Running {
        Long getTaskId();
        java.time.LocalDateTime getStartedAt();
    }
    List<Running> findByStatus(String status);

    List<ExamAttempt> findByTaskIdIn(java.util.Collection<Long> taskIds);

    Optional<ExamAttempt> findByTaskIdAndStudentId(Long taskId, Long studentId);

    List<ExamAttempt> findByTaskIdOrderBySubmittedAtDesc(Long taskId);

    List<ExamAttempt> findByStudentId(Long studentId);
}

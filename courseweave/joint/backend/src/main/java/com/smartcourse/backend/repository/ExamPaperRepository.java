package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.ExamPaper;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamPaperRepository extends JpaRepository<ExamPaper, Long> {
    List<ExamPaper> findByCreatedByAndDeletedFalse(Long createdBy);
    List<ExamPaper> findByClassIdAndDeletedFalse(Long classId);
    java.util.Optional<ExamPaper> findFirstByClassIdAndDeletedFalseOrderByCreatedAtDesc(Long classId);
}

package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.GradeCorrection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GradeCorrectionRepository extends JpaRepository<GradeCorrection,Long> {
    List<GradeCorrection> findByTaskIdAndStudentIdOrderByIdDesc(Long taskId, Long studentId);
}

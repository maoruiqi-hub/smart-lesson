package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.GradeItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GradeItemRepository extends JpaRepository<GradeItem, Long> {
    List<GradeItem> findByClassId(Long classId);

    List<GradeItem> findByClassIdAndStudentId(Long classId, Long studentId);

    List<GradeItem> findByStudentId(Long studentId);

    Optional<GradeItem> findByTaskIdAndStudentId(Long taskId, Long studentId);

    List<GradeItem> findByTaskId(Long taskId);
}

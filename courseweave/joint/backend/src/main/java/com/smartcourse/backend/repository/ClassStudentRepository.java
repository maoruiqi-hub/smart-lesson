package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.ClassStudent;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassStudentRepository extends JpaRepository<ClassStudent, Long> {
    List<ClassStudent> findByClassId(Long classId);

    List<ClassStudent> findByClassIdAndDeletedFalse(Long classId);

    Optional<ClassStudent> findByClassIdAndStudentId(Long classId, Long studentId);

    Optional<ClassStudent> findByClassIdAndStudentIdAndDeletedFalse(Long classId, Long studentId);

    List<ClassStudent> findByStudentId(Long studentId);

    List<ClassStudent> findByStudentIdAndDeletedFalse(Long studentId);
}

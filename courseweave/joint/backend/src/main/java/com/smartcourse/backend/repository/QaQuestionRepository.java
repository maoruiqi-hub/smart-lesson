package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QaQuestion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaQuestionRepository extends JpaRepository<QaQuestion, Long> {
    List<QaQuestion> findByStudentIdAndDeletedFalse(Long studentId);

    List<QaQuestion> findByTeacherIdAndDeletedFalse(Long teacherId);

    List<QaQuestion> findByTeacherIdAndStatusAndDeletedFalse(Long teacherId, String status);
}

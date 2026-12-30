package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QaMeeting;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaMeetingRepository extends JpaRepository<QaMeeting, Long> {
    Optional<QaMeeting> findFirstByQuestionIdAndDeletedFalseOrderByScheduledAtDesc(Long questionId);

    List<QaMeeting> findByStudentIdAndDeletedFalse(Long studentId);

    List<QaMeeting> findByTeacherIdAndDeletedFalse(Long teacherId);

    // 学生查询：未删除且学生未单向删除
    List<QaMeeting> findByStudentIdAndDeletedFalseAndStudentDeletedFalse(Long studentId);

    // 教师查询：未删除且教师未单向删除
    List<QaMeeting> findByTeacherIdAndDeletedFalseAndTeacherDeletedFalse(Long teacherId);
}

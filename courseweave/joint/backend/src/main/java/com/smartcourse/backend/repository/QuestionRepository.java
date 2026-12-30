package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.Question;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionRepository extends JpaRepository<Question, Long> {
    // Mirrors QuestionRules.readable and TeachingScope.ownsCourseItem, including legacy class rows.
    @Query("""
        select q from Question q where q.deleted = false and (
           (q.bankCode is not null and q.courseId = :course and q.classId is null)
           or (q.bankCode is null and q.createdBy = :teacher
               and (q.classId is null or q.classId in :classes)
               and (q.courseId = :course or (q.courseId is null and q.classId is not null)))
        ) order by q.id desc
        """)
    Page<Question> pageForTeacher(@Param("teacher") Long teacher, @Param("course") Long course,
                                  @Param("classes") Set<Long> classes, Pageable pageable);

    List<Question> findByQuestionTypeAndDifficultyAndDeletedFalse(String questionType, String difficulty);

    List<Question> findByDeletedFalse();

    List<Question> findByCourseIdAndBankCodeIsNotNullAndDeletedFalse(Long courseId);
    List<Question> findByCourseIdAndBankCodeIsNotNull(Long courseId);

    List<Question> findByCreatedByAndDeletedFalse(Long createdBy);

    List<Question> findByClassIdAndDeletedFalse(Long classId);

    List<Question> findByClassIdAndQuestionTypeAndDeletedFalse(Long classId, String questionType);

    Optional<Question> findByIdAndDeletedFalse(Long id);
}

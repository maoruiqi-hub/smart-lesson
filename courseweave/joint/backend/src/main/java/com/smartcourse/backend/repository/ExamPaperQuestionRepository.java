package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.ExamPaperQuestion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamPaperQuestionRepository extends JpaRepository<ExamPaperQuestion, Long> {
    @org.springframework.data.jpa.repository.Query("select i.questionId, count(distinct i.paperId) from ExamPaperQuestion i " +
            "join ExamPaper p on p.id=i.paperId where p.deleted=false and p.createdBy=?1 " +
            "and p.courseId=?2 and p.classId is null and (p.status='READY' or p.status is null) group by i.questionId")
    List<Object[]> usageByTeacher(Long teacher, Long course);
    List<ExamPaperQuestion> findByPaperIdInOrderBySortOrderAsc(java.util.Collection<Long> paperIds);

    List<ExamPaperQuestion> findByQuestionIdIn(java.util.Collection<Long> questionIds);

    List<ExamPaperQuestion> findByPaperIdOrderBySortOrderAsc(Long paperId);

    List<ExamPaperQuestion> findByQuestionId(Long questionId);
}

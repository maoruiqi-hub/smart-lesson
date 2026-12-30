package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.LearningTask;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LearningTaskRepository extends JpaRepository<LearningTask, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from LearningTask t where t.id=?1")
    java.util.Optional<LearningTask> lockTask(Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from LearningTask t where t.id=(select s.taskId from TaskSubmission s where s.id=?1)")
    java.util.Optional<LearningTask> lockForGrading(Long submissionId);

    List<LearningTask> findByPaperIdInAndDeletedFalse(java.util.Collection<Long> paperIds);

    List<LearningTask> findByClassIdAndDeletedFalse(Long classId);

    List<LearningTask> findByClassIdInAndDeletedFalse(List<Long> classIds);

    List<LearningTask> findByPaperIdAndDeletedFalse(Long paperId);
}

package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.ExamPublication;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Collection;

public interface ExamPublicationRepository extends JpaRepository<ExamPublication, Long> {
    List<ExamPublication> findByTeacherIdAndRequestId(Long teacherId, String requestId);

    interface Summary {
        Long getTaskId();
        Integer getRevision();
        Integer getDurationMinutes();
        Integer getQuestionCount();
    }

    List<Summary> findByTaskIdIn(Collection<Long> taskIds);
}

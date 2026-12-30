package com.smartcourse.backend.kingbase.repository;

import com.smartcourse.backend.kingbase.entity.KbLearningTask;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface KbLearningTaskRepository extends JpaRepository<KbLearningTask, Long> {
    List<KbLearningTask> findByClassIdAndDeletedFalse(Long classId);
}

package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.CourseChapter;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseChapterRepository extends JpaRepository<CourseChapter, Long> {
    List<CourseChapter> findByCourseIdAndDeletedFalseOrderBySortOrderAscIdAsc(Long courseId);
    boolean existsByCourseIdAndIdAndDeletedFalse(Long courseId, Long id);
}

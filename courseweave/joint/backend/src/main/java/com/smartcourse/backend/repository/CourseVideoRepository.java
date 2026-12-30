package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.CourseVideo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseVideoRepository extends JpaRepository<CourseVideo, Long> {
    List<CourseVideo> findByFileUrl(String fileUrl);

    List<CourseVideo> findByClassIdAndDeletedFalseOrderBySortOrderAsc(Long classId);
}

package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.CourseResource;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseResourceRepository extends JpaRepository<CourseResource, Long> {
    List<CourseResource> findByFileUrl(String fileUrl);

    List<CourseResource> findByClassIdInAndDeletedFalse(java.util.Collection<Long> classIds);

    List<CourseResource> findByClassIdAndDeletedFalse(Long classId);
}

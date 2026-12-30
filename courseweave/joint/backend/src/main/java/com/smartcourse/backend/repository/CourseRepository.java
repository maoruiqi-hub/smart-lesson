package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.Course;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, Long> {
    Optional<Course> findByCourseCodeAndDeletedFalse(String code);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from Course c where c.courseCode = :code and c.deleted = false")
    Optional<Course> lockByCode(@org.springframework.data.repository.query.Param("code") String code);
}

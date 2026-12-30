package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.TeachingRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface TeachingRecordRepository extends JpaRepository<TeachingRecord,Long> {
    List<TeachingRecord> findByTeacherAndCourseAndKindAndDeletedFalseAndIdLessThanOrderByIdDesc(Long teacher,Long course,String kind,Long before,Pageable page);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<TeachingRecord> findLockedByTeacherAndCourseAndKindAndRecordKey(Long teacher,Long course,String kind,String key);
    List<TeachingRecord> findByTeacherAndCourseAndKindAndRecordKeyStartingWithAndDeletedFalse(Long teacher,Long course,String kind,String prefix);
    List<TeachingRecord> findByTeacherAndCourseAndKindAndRecordKeyInAndDeletedFalse(Long teacher,Long course,String kind,Collection<String> keys);
    Optional<TeachingRecord> findByTeacherAndCourseAndKindAndRecordKey(Long teacher,Long course,String kind,String key);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<TeachingRecord> findLockedByKindAndRecordKey(String kind,String recordKey);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<TeachingRecord> findLockedByIdAndTeacherAndCourseAndKindAndDeletedFalse(Long id,Long teacher,Long course,String kind);
    Optional<TeachingRecord> findByKindAndRecordKey(String kind,String key);
    List<TeachingRecord> findByCourseAndKindAndDeletedFalseOrderByIdDesc(Long course,String kind);
    List<TeachingRecord> findByCourseAndKindAndTeacherNotAndDeletedFalseOrderByIdDesc(Long course,String kind,Long teacher,Pageable pageable);
    List<TeachingRecord> findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(Long teacher,Long course,String kind);
    List<TeachingRecord> findByTeacherAndCourseAndKindAndDeletedFalseOrderByIdDesc(Long teacher,Long course,String kind,Pageable pageable);
}

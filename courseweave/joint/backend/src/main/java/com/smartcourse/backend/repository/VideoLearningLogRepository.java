package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.VideoLearningLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface VideoLearningLogRepository extends JpaRepository<VideoLearningLog, Long> {
    List<VideoLearningLog> findByVideoId(Long videoId);

    List<VideoLearningLog> findByResourceId(Long resourceId);

    // Standalone videos have positive IDs. Older uploads copied that ID into resource_id as well,
    // so resource_id alone cannot identify a video resource without mixing unrelated classes.
    @Query("""
            select l from VideoLearningLog l where l.deleted = false
              and ((l.videoId = ?2 and (l.resourceId is null or l.resourceId = ?1))
                or (l.videoId is null and l.resourceId = ?1))
            """)
    List<VideoLearningLog> findByResourceIdOrVideoId(Long resourceId, Long videoId);

    List<VideoLearningLog> findByVideoIdAndStudentId(Long videoId, Long studentId);

    List<VideoLearningLog> findByStudentId(Long studentId);
}

package com.smartcourse.backend.controller;

import com.smartcourse.backend.entity.VideoLearningLog;
import com.smartcourse.backend.repository.VideoLearningLogRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ResourceLogIsolationTest {
    @Autowired VideoLearningLogRepository logs;

    @Test
    void independentVideoAndResourceWithTheSameIdKeepSeparateHistories() {
        recordWatch(781L, 781L, false);
        recordWatch(-781L, 781L, true);
        recordWatch(-781L, 782L, false);
        Long current = recordWatch(-781L, 781L, false);
        Long legacy = recordWatch(-781L, null, false);
        assertThat(logs.findByResourceIdOrVideoId(781L, -781L))
                .extracting(VideoLearningLog::getId).containsExactlyInAnyOrder(current, legacy);
    }

    private Long recordWatch(Long videoId, Long resourceId, boolean deleted) {
        VideoLearningLog log = new VideoLearningLog();
        log.setVideoId(videoId);
        log.setResourceId(resourceId);
        log.setStudentId(101L);
        log.setActionType("PLAY");
        log.setPlayStartSecond(0);
        log.setPlayEndSecond(5);
        log.setWatchedSeconds(5);
        log.setEventAt(LocalDateTime.now());
        log.setDeleted(deleted);
        return logs.save(log).getId();
    }
}

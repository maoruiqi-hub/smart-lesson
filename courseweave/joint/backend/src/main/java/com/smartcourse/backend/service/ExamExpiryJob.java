package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.LearningTask;
import com.smartcourse.backend.repository.ExamAttemptRepository;
import com.smartcourse.backend.repository.LearningTaskRepository;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** The deadline is enforced on every write, independently of this cleanup job. */
@Component
@EnableScheduling
@Profile("!test")
public class ExamExpiryJob {
    private final ExamAttemptRepository attempts;
    private final LearningTaskRepository tasks;
    private final ExamPublicationService publications;
    private final ExamSessionService sessions;

    public ExamExpiryJob(ExamAttemptRepository attempts, LearningTaskRepository tasks,
                         ExamPublicationService publications, ExamSessionService sessions) {
        this.attempts = attempts;
        this.tasks = tasks;
        this.publications = publications;
        this.sessions = sessions;
    }

    @Scheduled(fixedDelay=30000, initialDelay=30000)
    public void closeDueExams() {
        var running = attempts.findByStatus("IN_PROGRESS");
        if (running.isEmpty()) return;
        var ids = running.stream().map(ExamAttemptRepository.Running::getTaskId).distinct().toList();
        var timing = publications.summaries(ids);
        var entries = tasks.findAllById(ids).stream().collect(Collectors.toMap(LearningTask::getId,t -> t));
        var now = ExamClock.now();
        Set<Long> due = new HashSet<>();
        for (var row : running) {
            var t = entries.get(row.getTaskId());
            if (t == null || row.getStartedAt() == null || Boolean.TRUE.equals(t.getDeleted())) continue;
            var meta = timing.get(t.getId());
            if (meta == null || !now.isBefore(ExamSessionService.expiresAt(t,row.getStartedAt(),meta.getDurationMinutes())))
                due.add(t.getId());
        }
        for (Long id : due) {
            try { sessions.expire(id); }
            catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn("考试 {} 到期处理失败，将在下一轮重试",id);
            }
        }
    }
}

package com.smartcourse.backend.service;

import com.smartcourse.backend.entity.Notification;
import com.smartcourse.backend.repository.ClassStudentRepository;
import com.smartcourse.backend.repository.NotificationRepository;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

@Component
public class ExamNotifications {
    private final ClassStudentRepository roster;
    private final NotificationRepository notifications;
    private final TransactionTemplate tx;

    public ExamNotifications(ClassStudentRepository roster, NotificationRepository notifications, PlatformTransactionManager manager) {
        this.roster = roster;
        this.notifications = notifications;
        tx = new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener
    public void send(ExamPublicationService.Published published) {
        try {
            tx.executeWithoutResult(status -> {
                var recipients = roster.findByClassIdAndDeletedFalse(published.classId()).stream()
                        .filter(s -> "ACTIVE".equals(s.getStatus())).map(s -> s.getStudentId()).distinct().toList();
                for (Long id : recipients) {
                    Notification n = new Notification();
                    n.setUserId(id);
                    n.setTitle("考试通知 · " + published.title());
                    n.setContent("开始时间 " + published.startAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
                    n.setType("EXAM");
                    n.setLink("/student/tasks/" + published.taskId() + "/quiz");
                    notifications.save(n);
                }
            });
        } catch (RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("考试 {} 已发布，通知未发送",published.taskId());
        }
    }
}

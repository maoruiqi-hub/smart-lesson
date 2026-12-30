package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.Notification;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByUserIdAndDeletedFalseOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndIsReadFalseAndDeletedFalse(Long userId);
}

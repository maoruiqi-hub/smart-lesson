package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.Message;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findBySenderIdAndDeletedFalseOrderByCreatedAtDesc(Long senderId);

    List<Message> findByReceiverIdAndDeletedFalseOrderByCreatedAtDesc(Long receiverId);

    List<Message> findBySenderIdAndReceiverIdAndDeletedFalseOrderByCreatedAtAsc(Long senderId, Long receiverId);

    long countByReceiverIdAndIsReadFalseAndDeletedFalse(Long receiverId);
}

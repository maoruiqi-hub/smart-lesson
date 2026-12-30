package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QaMessage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaMessageRepository extends JpaRepository<QaMessage, Long> {
    List<QaMessage> findByQuestionIdAndDeletedFalseOrderByCreatedAtAsc(Long questionId);

    List<QaMessage> findByQuestionIdInAndSenderTypeAndDeletedFalse(List<Long> questionIds, String senderType);
}

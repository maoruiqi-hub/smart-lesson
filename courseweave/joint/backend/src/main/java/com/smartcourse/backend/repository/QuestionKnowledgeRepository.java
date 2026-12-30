package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.QuestionKnowledge;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface QuestionKnowledgeRepository extends JpaRepository<QuestionKnowledge, Long> {
    List<QuestionKnowledge> findByQuestionIdIn(java.util.Collection<Long> questionIds);

    List<QuestionKnowledge> findByNodeId(Long nodeId);

    List<QuestionKnowledge> findByQuestionId(Long questionId);

    @Modifying
    @Transactional
    @Query("DELETE FROM QuestionKnowledge qk WHERE qk.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}

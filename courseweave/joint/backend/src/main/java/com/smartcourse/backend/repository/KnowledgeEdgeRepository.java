package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.KnowledgeEdge;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeEdgeRepository extends JpaRepository<KnowledgeEdge, Long> {
    List<KnowledgeEdge> findByDeletedFalse();

    List<KnowledgeEdge> findBySourceNodeIdInAndDeletedFalse(java.util.Collection<Long> nodeIds);
}

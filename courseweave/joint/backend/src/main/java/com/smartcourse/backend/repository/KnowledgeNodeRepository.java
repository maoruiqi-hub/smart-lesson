package com.smartcourse.backend.repository;

import com.smartcourse.backend.entity.KnowledgeNode;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface KnowledgeNodeRepository extends JpaRepository<KnowledgeNode, Long> {
    List<KnowledgeNode> findByDeletedFalse();

    List<KnowledgeNode> findByCourseIdAndDeletedFalse(Long courseId);

    @Query("select n from KnowledgeNode n where n.courseId=?1 and n.deleted=false and exists " +
            "(select c.id from CourseChapter c where c.id=n.catalogNodeId and c.deleted=false and c.courseId=?1)")
    List<KnowledgeNode> findWithValidChapter(Long courseId);

    List<KnowledgeNode> findByParentIdAndDeletedFalse(Long parentId);
}

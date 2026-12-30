SELECT course_code,knowledge_version FROM course WHERE deleted=0;
SELECT COUNT(*) nodes,COUNT(DISTINCT node_code) codes,COUNT(DISTINCT catalog_node_id) sections,COUNT(NULLIF(description,'')) described FROM knowledge_node WHERE deleted=0 AND status='CONFIRMED';
SELECT e.relation_type,COUNT(*) FROM knowledge_edge e JOIN knowledge_node s ON s.id=e.source_node_id AND s.deleted=0 JOIN knowledge_node t ON t.id=e.target_node_id AND t.deleted=0 WHERE e.deleted=0 GROUP BY e.relation_type;
SELECT kind,decision,COUNT(*) FROM knowledge_migration_review GROUP BY kind,decision;
SELECT COUNT(*) mismatches FROM knowledge_node n LEFT JOIN knowledge_edge e ON e.target_node_id=n.id AND e.deleted=0 AND e.relation_type='CONTAINS' WHERE n.deleted=0 AND NOT(e.source_node_id<=>n.parent_id);
SELECT COUNT(DISTINCT question_id) tagged,COUNT(*) bindings FROM question_knowledge;
SELECT COUNT(DISTINCT paper_id) papers,COUNT(knowledge_node_ids_json) frozen,COUNT(*) items FROM exam_paper_question;

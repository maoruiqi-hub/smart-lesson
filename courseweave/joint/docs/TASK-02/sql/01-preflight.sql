-- MySQL 8 / TASK-01 后。先确认连接和目标库，保存以下汇总，不输出业务文本。
SELECT database(),@@port,version();
SELECT id,course_code,status FROM course WHERE deleted=0;
SELECT formal_course_id,status,difficulty,COUNT(*) FROM knowledge_node WHERE deleted=0 GROUP BY formal_course_id,status,difficulty;
SELECT formal_course_id,node_code,COUNT(*) FROM knowledge_node WHERE deleted=0 GROUP BY formal_course_id,node_code HAVING COUNT(*)>1 OR node_code IS NULL;
SELECT n.id FROM knowledge_node n LEFT JOIN course_chapter c ON c.id=n.catalog_node_id AND c.deleted=0 AND c.course_id=n.formal_course_id WHERE n.deleted=0 AND c.id IS NULL;
SELECT relation_type,COUNT(*) FROM knowledge_edge WHERE deleted=0 GROUP BY relation_type;
SELECT question_id,node_id,COUNT(*) FROM question_knowledge GROUP BY question_id,node_id HAVING COUNT(*)>1;
SELECT COUNT(DISTINCT q.id) total,COUNT(DISTINCT CASE WHEN k.id IS NULL THEN q.id END) unlinked,
 COUNT(DISTINCT CASE WHEN k.id IS NOT NULL AND (n.id IS NULL OR n.deleted=1 OR n.status<>'CONFIRMED' OR NOT(n.formal_course_id<=>COALESCE(q.course_id,tc.course_id)) OR (q.class_id IS NOT NULL AND NOT(tc.course_id<=>n.formal_course_id)) OR ch.id IS NULL) THEN q.id END) invalid
 FROM question q LEFT JOIN teaching_class tc ON tc.id=q.class_id
 LEFT JOIN question_knowledge k ON q.id=k.question_id LEFT JOIN knowledge_node n ON n.id=k.node_id
 LEFT JOIN course_chapter ch ON ch.id=n.catalog_node_id AND ch.course_id=n.formal_course_id AND ch.deleted=0
 WHERE q.deleted=0;
SELECT COUNT(*) orphan_links FROM question_knowledge k LEFT JOIN question q ON q.id=k.question_id WHERE q.id IS NULL;
SELECT 'course_resource',COUNT(*),COUNT(CASE WHEN JSON_LENGTH(knowledge_node_ids_json)>0 THEN 1 END) tagged FROM course_resource WHERE deleted=0;
SELECT 'course_video',COUNT(*),COUNT(CASE WHEN JSON_LENGTH(knowledge_node_ids_json)>0 THEN 1 END) tagged FROM course_video WHERE deleted=0;
SELECT 'learning_task',COUNT(*),COUNT(CASE WHEN JSON_LENGTH(knowledge_node_ids_json)>0 THEN 1 END) tagged FROM learning_task WHERE deleted=0;
SELECT (SELECT COUNT(*) FROM exam_paper WHERE deleted=0) papers,(SELECT COUNT(*) FROM exam_attempt) attempts,(SELECT COUNT(*) FROM task_submission) submissions,(SELECT COUNT(*) FROM grade_item) grades,(SELECT COUNT(*) FROM video_learning_log) logs;

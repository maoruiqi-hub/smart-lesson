SELECT DATABASE(),@@port,VERSION();
SELECT id,course_code,knowledge_version,status FROM course WHERE deleted=0;
SELECT COUNT(*) AS active_nodes,COUNT(DISTINCT node_code) AS codes FROM knowledge_node WHERE deleted=0 AND status='CONFIRMED';
SELECT question_type,difficulty,status,COUNT(*) FROM question WHERE deleted=0 GROUP BY question_type,difficulty,status;
SELECT COUNT(*) unlinked FROM question q WHERE q.deleted=0 AND NOT EXISTS
 (SELECT 1 FROM question_knowledge k JOIN knowledge_node n ON n.id=k.node_id AND n.deleted=0 AND n.status='CONFIRMED'
  WHERE k.question_id=q.id AND n.formal_course_id=q.course_id);
SELECT COUNT(*) legacy_unknown_owner FROM question WHERE created_by IS NULL;
SELECT COUNT(*) papers FROM exam_paper;
SELECT COUNT(*) paper_items FROM exam_paper_question;
SELECT COUNT(*) tasks FROM learning_task;
SELECT COUNT(*) attempts FROM exam_attempt;
SELECT COUNT(*) grades FROM grade_item;
SELECT COUNT(*) submissions FROM task_submission;
SELECT COUNT(*) duplicate_groups FROM (SELECT 1 FROM exam_attempt GROUP BY task_id,student_id HAVING COUNT(*)>1) t;

SELECT (SELECT COUNT(*) FROM user WHERE user_type='STUDENT') AS students,
       (SELECT COUNT(*) FROM user WHERE user_type='TEACHER') AS teachers,
       (SELECT COUNT(*) FROM teaching_class) AS classes,
       (SELECT COUNT(*) FROM class_student) AS memberships,
       (SELECT COUNT(*) FROM foundation_class) AS admin_classes,
       (SELECT COUNT(*) FROM foundation_student) AS registered_students,
       (SELECT COUNT(*) FROM foundation_teacher) AS registered_teachers,
       (SELECT COUNT(*) FROM knowledge_node) AS nodes,
       (SELECT COUNT(*) FROM knowledge_edge) AS edges,
       (SELECT COUNT(*) FROM learning_task) AS tasks,
       (SELECT COUNT(*) FROM question) AS questions,
       (SELECT COUNT(*) FROM question_knowledge) AS links,
       (SELECT COUNT(*) FROM exam_paper) AS papers,
       (SELECT COUNT(*) FROM exam_paper_question) AS paper_items,
       (SELECT COUNT(*) FROM task_submission) AS submissions,
       (SELECT COUNT(submit_file_url) FROM task_submission) AS attachments,
       (SELECT COUNT(*) FROM exam_attempt) AS answers,
       (SELECT COUNT(*) FROM grade_item) AS scores,
       (SELECT SUM(score) FROM grade_item) AS points,
       (SELECT SUM(total_score) FROM grade_item) AS possible,
       (SELECT COUNT(*) FROM course_resource) AS resources,
       (SELECT COUNT(file_url) FROM course_resource) AS files,
       (SELECT COUNT(*) FROM course_video) AS videos,
       (SELECT COUNT(file_url) FROM course_video) AS video_files;

SELECT course_code,status,deleted+0 AS soft_deleted,COUNT(*) AS courses FROM course GROUP BY course_code,status,deleted;
SELECT course_id,COUNT(*) AS linked_classes FROM teaching_class GROUP BY course_id;
SELECT course_id,COUNT(*) AS chapters FROM course_chapter WHERE deleted=0 GROUP BY course_id;
SELECT entity,COUNT(*) AS applied FROM task01_changes GROUP BY entity;
SELECT entity,row_id,reason FROM task01_review ORDER BY entity,row_id;
SELECT m.* FROM task01_chapter_map m JOIN teaching_class t ON t.id=m.class_id
LEFT JOIN course_chapter c ON c.id=m.new_id WHERE c.id IS NULL OR c.course_id<>t.course_id;
SELECT g.id FROM grade_item g LEFT JOIN learning_task t ON g.task_id=t.id
WHERE g.task_id IS NOT NULL AND (t.id IS NULL OR g.class_id<>t.class_id);
SELECT a.id FROM exam_attempt a LEFT JOIN learning_task t ON a.task_id=t.id
WHERE t.id IS NULL OR a.paper_id<>t.paper_id;
SELECT l.id FROM question_knowledge l LEFT JOIN question q ON q.id=l.question_id
LEFT JOIN knowledge_node n ON n.id=l.node_id WHERE q.id IS NULL OR n.id IS NULL;
SELECT e.id FROM exam_paper_question e LEFT JOIN exam_paper p ON p.id=e.paper_id
LEFT JOIN question q ON q.id=e.question_id WHERE p.id IS NULL OR q.id IS NULL;
SELECT s.id FROM task_submission s LEFT JOIN learning_task t ON t.id=s.task_id WHERE t.id IS NULL;

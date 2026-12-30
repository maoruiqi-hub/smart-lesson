-- Re-run safely after copying and inspecting the target tables in MySQL 8.
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='grade_item' GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index) LIKE 'class_id,student_id%'), 'SELECT 1','ALTER TABLE grade_item ADD INDEX ix_book_grade_item (class_id,student_id)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='class_student' GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index) LIKE 'class_id,deleted,status%'), 'SELECT 1','ALTER TABLE class_student ADD INDEX ix_book_class_student (class_id,deleted,status)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='task_submission' GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index) LIKE 'task_id,deleted,student_id%'), 'SELECT 1','ALTER TABLE task_submission ADD INDEX ix_book_task_submission (task_id,deleted,student_id)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='exam_attempt' GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index) LIKE 'task_id,student_id%'), 'SELECT 1','ALTER TABLE exam_attempt ADD INDEX ix_book_exam_attempt (task_id,student_id)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='student_profile' GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index) LIKE 'user_id,deleted%'), 'SELECT 1','ALTER TABLE student_profile ADD INDEX ix_book_student_profile (user_id,deleted)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

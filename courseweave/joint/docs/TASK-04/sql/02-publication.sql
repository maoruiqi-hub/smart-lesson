-- MySQL 8. Apply to an isolated copy after backup. Resolve any reported duplicate groups separately.
SELECT task_id,student_id,COUNT(*) AS duplicate_count
FROM grade_item WHERE task_id IS NOT NULL
GROUP BY task_id,student_id HAVING COUNT(*)>1;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns
 WHERE table_schema=DATABASE() AND table_name='grade_item' AND column_name='outcome'),
 'SELECT 1','ALTER TABLE grade_item ADD COLUMN outcome VARCHAR(16) NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns
 WHERE table_schema=DATABASE() AND table_name='grade_item' AND column_name='published_at'),
 'SELECT 1','ALTER TABLE grade_item ADD COLUMN published_at DATETIME(6) NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns
 WHERE table_schema=DATABASE() AND table_name='grade_item' AND column_name='corrected_at'),
 'SELECT 1','ALTER TABLE grade_item ADD COLUMN corrected_at DATETIME(6) NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns
 WHERE table_schema=DATABASE() AND table_name='grade_item' AND column_name='audit_version'),
 'SELECT 1','ALTER TABLE grade_item ADD COLUMN audit_version INT NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

-- Never delete or merge past grades automatically. Report a conflict and omit the unique key if rows conflict.
SET @ddl = IF(EXISTS(SELECT 1 FROM grade_item WHERE task_id IS NOT NULL
 GROUP BY task_id,student_id HAVING COUNT(*)>1),
 'SELECT ''duplicate grades, unique index deferred'' AS migration_warning',
 IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='grade_item'
 AND non_unique=0 GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index)='task_id,student_id'),
 'SELECT 1','ALTER TABLE grade_item ADD UNIQUE INDEX uk_grade_task_student(task_id,student_id)'));
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

CREATE TABLE IF NOT EXISTS grade_correction (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 task_id BIGINT NOT NULL,
 student_id BIGINT NOT NULL,
 grade_id BIGINT NULL,
 teacher_id BIGINT NOT NULL,
 question_id BIGINT NULL,
 old_score DECIMAL(6,2) NOT NULL,
 new_score DECIMAL(6,2) NOT NULL,
 old_total DECIMAL(6,2) NOT NULL,
 new_total DECIMAL(6,2) NOT NULL,
 old_comment TEXT NULL,
 comment_text TEXT NULL,
 reason VARCHAR(500) NOT NULL,
 changed_at DATETIME(6) NOT NULL,
 KEY ix_correction_task_student (task_id,student_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

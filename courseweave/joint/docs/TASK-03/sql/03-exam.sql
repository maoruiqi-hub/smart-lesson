-- MySQL 8. Run the preflight and back up the database before applying.
CREATE TABLE IF NOT EXISTS exam_publication (
    task_id BIGINT NOT NULL PRIMARY KEY,
    teacher_id BIGINT NOT NULL,
    class_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    request_id VARCHAR(80) NOT NULL,
    revision INT NOT NULL,
    duration_minutes INT NOT NULL,
    question_count INT NOT NULL,
    snapshot_json JSON NOT NULL,
    UNIQUE KEY uk_exam_publish_request (teacher_id, request_id, class_id),
    KEY ix_exam_publication_paper (paper_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns
 WHERE table_schema=DATABASE() AND table_name='exam_attempt' AND column_name='save_revision'),
 'SELECT 1', 'ALTER TABLE exam_attempt ADD COLUMN save_revision INT NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.statistics
 WHERE table_schema=DATABASE() AND table_name='exam_attempt' AND index_name='ix_attempt_progress'),
 'SELECT 1', 'ALTER TABLE exam_attempt ADD INDEX ix_attempt_progress(status,task_id,student_id)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

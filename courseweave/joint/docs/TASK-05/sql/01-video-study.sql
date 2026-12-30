-- MySQL 8. Verify DATABASE() and back up the target before running. No backfill from old sums.
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='learning_task' AND column_name='video_threshold'),'SELECT 1',
 'ALTER TABLE learning_task ADD COLUMN video_threshold INT NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

CREATE TABLE IF NOT EXISTS video_study_session (
 id VARCHAR(36) PRIMARY KEY, class_id BIGINT NOT NULL, student_id BIGINT NOT NULL, task_id BIGINT,
 asset VARCHAR(48) NOT NULL, revision VARCHAR(36) NOT NULL,
 opened_at BIGINT NOT NULL, last_at BIGINT NOT NULL, position_ms BIGINT NOT NULL, closed BIT NOT NULL,
 INDEX ix_study_resume(class_id,student_id,asset,revision,last_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS video_span (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, class_id BIGINT NOT NULL, student_id BIGINT NOT NULL,
 asset VARCHAR(48) NOT NULL, revision VARCHAR(36) NOT NULL, session_id VARCHAR(36) NOT NULL,
 event_key VARCHAR(80) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, from_ms BIGINT NOT NULL,
 to_ms BIGINT NOT NULL, began BIGINT NOT NULL, ended BIGINT NOT NULL, speed DOUBLE NOT NULL,
 CONSTRAINT uq_study_event UNIQUE(session_id,event_key),
 INDEX ix_span_scope(class_id,asset,revision,student_id,began), INDEX ix_span_time(student_id,ended)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS video_marker (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, class_id BIGINT NOT NULL, node_id BIGINT NOT NULL,
 asset VARCHAR(48) NOT NULL, revision VARCHAR(36) NOT NULL, from_ms BIGINT NOT NULL, to_ms BIGINT NOT NULL,
 CONSTRAINT uq_study_marker UNIQUE(class_id,asset,revision,node_id,from_ms,to_ms)
) ENGINE=InnoDB;

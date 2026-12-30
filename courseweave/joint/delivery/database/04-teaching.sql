CREATE TABLE IF NOT EXISTS teaching_record (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 teacher_id BIGINT NOT NULL,
 course_id BIGINT NOT NULL,
 kind VARCHAR(32) NOT NULL,
 record_key VARCHAR(128) NOT NULL,
 payload LONGTEXT NOT NULL,
 expires_at DATETIME(6),
 created_at DATETIME(6),
 updated_at DATETIME(6),
 deleted BIT NOT NULL DEFAULT 0,
 UNIQUE KEY uq_teaching_record (teacher_id, course_id, kind, record_key),
 KEY ix_teaching_lookup (kind, record_key)
);

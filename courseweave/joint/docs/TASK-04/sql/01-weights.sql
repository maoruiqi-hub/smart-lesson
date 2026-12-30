-- MySQL 8. Preserve the existing per-class JSON, log only explicit changes.
CREATE TABLE IF NOT EXISTS grade_weight_change (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 class_id BIGINT NOT NULL,
 teacher_id BIGINT NOT NULL,
 revision INT NOT NULL,
 before_weights TEXT,
 after_weights TEXT,
 changed_at DATETIME(6) NOT NULL,
 UNIQUE KEY uk_grade_weight_version (class_id, revision)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- MySQL 8. Confirm database and backup first. DDL auto-commits.
CREATE TABLE IF NOT EXISTS course (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, course_code VARCHAR(40) NOT NULL UNIQUE,
  course_name VARCHAR(255) NOT NULL, status VARCHAR(20) NOT NULL, details_json TEXT,
  revision BIGINT NOT NULL, created_at DATETIME(6), updated_at DATETIME(6), deleted BIT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS course_chapter (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, course_id BIGINT NOT NULL, parent_id BIGINT,
  code VARCHAR(80), title VARCHAR(255) NOT NULL, node_type VARCHAR(8) NOT NULL,
  sort_order INT NOT NULL, published BIT NOT NULL,
  created_at DATETIME(6), updated_at DATETIME(6), deleted BIT NOT NULL,
  INDEX ix_chapter_order(course_id,deleted,sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS task01_chapter_map (
  class_id BIGINT NOT NULL, old_id BIGINT NOT NULL, new_id BIGINT NOT NULL,
  PRIMARY KEY(class_id,old_id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS task01_changes (
  entity VARCHAR(40) NOT NULL, row_id BIGINT NOT NULL, class_id BIGINT,
  old_chapter BIGINT, new_chapter BIGINT, note VARCHAR(255) NOT NULL,
  PRIMARY KEY(entity,row_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS task01_review (
  entity VARCHAR(40) NOT NULL, row_id BIGINT NOT NULL, reason VARCHAR(255) NOT NULL,
  PRIMARY KEY(entity,row_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='teaching_class' AND column_name='course_id'), 'SELECT 1',
    'ALTER TABLE teaching_class ADD COLUMN course_id BIGINT NULL, ADD INDEX ix_teaching_class_course_id (course_id)');
PREPARE task01_stmt FROM @ddl;
EXECUTE task01_stmt;
DEALLOCATE PREPARE task01_stmt;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='question' AND column_name='course_id'), 'SELECT 1',
    'ALTER TABLE question ADD COLUMN course_id BIGINT NULL, ADD INDEX ix_question_course_id (course_id)');
PREPARE task01_stmt FROM @ddl;
EXECUTE task01_stmt;
DEALLOCATE PREPARE task01_stmt;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='exam_paper' AND column_name='course_id'), 'SELECT 1',
    'ALTER TABLE exam_paper ADD COLUMN course_id BIGINT NULL, ADD INDEX ix_exam_paper_course_id (course_id)');
PREPARE task01_stmt FROM @ddl;
EXECUTE task01_stmt;
DEALLOCATE PREPARE task01_stmt;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='knowledge_node' AND column_name='formal_course_id'), 'SELECT 1',
    'ALTER TABLE knowledge_node ADD COLUMN formal_course_id BIGINT NULL, ADD INDEX ix_knowledge_node_formal_course_id (formal_course_id)');
PREPARE task01_stmt FROM @ddl;
EXECUTE task01_stmt;
DEALLOCATE PREPARE task01_stmt;

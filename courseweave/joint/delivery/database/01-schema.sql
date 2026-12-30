-- MySQL 8.0+ / empty database only
SET NAMES utf8mb4;
CREATE TABLE `ai_result` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_id` bigint DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `result_json` json DEFAULT NULL,
  `result_type` varchar(32) NOT NULL,
  `reviewed_at` datetime(6) DEFAULT NULL,
  `reviewed_by` bigint DEFAULT NULL,
  `status` varchar(32) NOT NULL,
  `student_id` bigint DEFAULT NULL,
  `target_id` bigint NOT NULL,
  `target_type` varchar(32) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `class_student` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `class_id` bigint NOT NULL,
  `joined_at` datetime(6) NOT NULL,
  `status` varchar(32) NOT NULL,
  `student_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_book_class_student` (`class_id`,`deleted`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `course` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `course_code` varchar(40) NOT NULL,
  `course_name` varchar(255) NOT NULL,
  `details_json` text,
  `revision` bigint NOT NULL,
  `status` varchar(20) NOT NULL,
  `knowledge_version` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKpbtxfti950chth4yw1wafaf9f` (`course_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `course_chapter` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `code` varchar(80) DEFAULT NULL,
  `course_id` bigint NOT NULL,
  `node_type` varchar(8) NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  `published` bit(1) NOT NULL,
  `sort_order` int NOT NULL,
  `title` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `course_resource` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `catalog_node_id` bigint DEFAULT NULL,
  `class_id` bigint DEFAULT NULL,
  `download_enabled` bit(1) NOT NULL,
  `duration_seconds` int DEFAULT NULL,
  `file_name` varchar(255) DEFAULT NULL,
  `file_size` bigint DEFAULT NULL,
  `file_url` varchar(500) DEFAULT NULL,
  `knowledge_node_ids_json` json DEFAULT NULL,
  `mime_type` varchar(128) DEFAULT NULL,
  `preview_status` varchar(32) NOT NULL,
  `resource_title` varchar(160) NOT NULL,
  `resource_type` varchar(32) NOT NULL,
  `sort_order` int NOT NULL,
  `uploader_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `course_video` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `chapter_title` varchar(160) DEFAULT NULL,
  `class_id` bigint NOT NULL,
  `description` text,
  `duration_seconds` int DEFAULT NULL,
  `file_name` varchar(255) DEFAULT NULL,
  `file_size` bigint DEFAULT NULL,
  `file_url` varchar(500) DEFAULT NULL,
  `knowledge_node_ids_json` json DEFAULT NULL,
  `mime_type` varchar(128) DEFAULT NULL,
  `sort_order` int NOT NULL,
  `title` varchar(160) NOT NULL,
  `uploader_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `exam_attempt` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `answer_json` json DEFAULT NULL,
  `objective_score` decimal(6,2) DEFAULT NULL,
  `paper_id` bigint NOT NULL,
  `started_at` datetime(6) DEFAULT NULL,
  `status` varchar(32) NOT NULL,
  `student_id` bigint NOT NULL,
  `subjective_score` decimal(6,2) DEFAULT NULL,
  `submitted_at` datetime(6) DEFAULT NULL,
  `task_id` bigint NOT NULL,
  `total_score` decimal(6,2) DEFAULT NULL,
  `save_revision` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_attempt_progress` (`status`,`task_id`,`student_id`),
  KEY `ix_book_exam_attempt` (`task_id`,`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `exam_paper` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `class_id` bigint DEFAULT NULL,
  `course_id` bigint DEFAULT NULL,
  `created_by` bigint NOT NULL,
  `duration_minutes` int DEFAULT NULL,
  `generate_type` varchar(32) NOT NULL,
  `paper_title` varchar(160) NOT NULL,
  `rule_json` json DEFAULT NULL,
  `total_score` decimal(6,2) NOT NULL,
  `paper_status` varchar(16) DEFAULT NULL,
  `paper_revision` int DEFAULT NULL,
  `instructions` text,
  `summary_json` json DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `exam_paper_question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `paper_id` bigint NOT NULL,
  `question_id` bigint NOT NULL,
  `question_score` decimal(6,2) NOT NULL,
  `sort_order` int NOT NULL,
  `knowledge_node_ids_json` json DEFAULT NULL,
  `question_snapshot_json` json DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `exam_publication` (
  `task_id` bigint NOT NULL,
  `teacher_id` bigint NOT NULL,
  `class_id` bigint NOT NULL,
  `paper_id` bigint NOT NULL,
  `request_id` varchar(80) NOT NULL,
  `revision` int NOT NULL,
  `duration_minutes` int NOT NULL,
  `question_count` int NOT NULL,
  `snapshot_json` json NOT NULL,
  PRIMARY KEY (`task_id`),
  UNIQUE KEY `uk_exam_publish_request` (`teacher_id`,`request_id`,`class_id`),
  KEY `ix_exam_publication_paper` (`paper_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `foundation_class` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `class_name` varchar(128) NOT NULL,
  `college` varchar(128) DEFAULT NULL,
  `grade` varchar(64) DEFAULT NULL,
  `major` varchar(128) DEFAULT NULL,
  `school` varchar(128) NOT NULL,
  `status` varchar(32) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKgy5ooqqdf0ppts85rdgjtskdv` (`class_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `foundation_student` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `admin_class_name` varchar(128) DEFAULT NULL,
  `bound_user_id` bigint DEFAULT NULL,
  `college` varchar(128) DEFAULT NULL,
  `email` varchar(128) DEFAULT NULL,
  `grade` varchar(64) DEFAULT NULL,
  `major` varchar(128) DEFAULT NULL,
  `real_name` varchar(64) NOT NULL,
  `school` varchar(128) NOT NULL,
  `status` varchar(32) NOT NULL,
  `student_no` varchar(64) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK6lh3xwh9ejlnveb073v5fkjwm` (`student_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `foundation_teacher` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `bound_user_id` bigint DEFAULT NULL,
  `department` varchar(128) DEFAULT NULL,
  `email` varchar(128) DEFAULT NULL,
  `real_name` varchar(64) NOT NULL,
  `school` varchar(128) NOT NULL,
  `status` varchar(32) NOT NULL,
  `teacher_no` varchar(64) NOT NULL,
  `title` varchar(64) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKqoa8i23knlo660x9q6sxxw7iy` (`teacher_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `grade_correction` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `task_id` bigint NOT NULL,
  `student_id` bigint NOT NULL,
  `grade_id` bigint DEFAULT NULL,
  `teacher_id` bigint NOT NULL,
  `question_id` bigint DEFAULT NULL,
  `old_score` decimal(6,2) NOT NULL,
  `new_score` decimal(6,2) NOT NULL,
  `old_total` decimal(6,2) NOT NULL,
  `new_total` decimal(6,2) NOT NULL,
  `old_comment` text,
  `comment_text` text,
  `reason` varchar(500) NOT NULL,
  `changed_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_correction_task_student` (`task_id`,`student_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `grade_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_id` bigint NOT NULL,
  `graded_at` datetime(6) NOT NULL,
  `score` decimal(6,2) NOT NULL,
  `source_id` bigint DEFAULT NULL,
  `source_type` varchar(32) NOT NULL,
  `student_id` bigint NOT NULL,
  `task_id` bigint DEFAULT NULL,
  `total_score` decimal(6,2) NOT NULL,
  `weight` decimal(5,2) NOT NULL,
  `outcome` varchar(16) DEFAULT NULL,
  `published_at` datetime(6) DEFAULT NULL,
  `corrected_at` datetime(6) DEFAULT NULL,
  `audit_version` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_grade_task_student` (`task_id`,`student_id`),
  KEY `ix_book_grade_item` (`class_id`,`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `grade_weight_change` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_id` bigint NOT NULL,
  `teacher_id` bigint NOT NULL,
  `revision` int NOT NULL,
  `before_weights` text,
  `after_weights` text,
  `changed_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_grade_weight_version` (`class_id`,`revision`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `knowledge_edge` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `relation_type` varchar(32) NOT NULL,
  `source_node_id` bigint NOT NULL,
  `source_type` varchar(32) NOT NULL,
  `target_node_id` bigint NOT NULL,
  `weight` decimal(5,2) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_edge_from` (`source_node_id`,`deleted`,`relation_type`,`target_node_id`),
  KEY `ix_edge_to` (`target_node_id`,`deleted`,`relation_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `knowledge_node` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `catalog_node_id` bigint DEFAULT NULL,
  `formal_course_id` bigint DEFAULT NULL,
  `description` text,
  `difficulty` varchar(32) DEFAULT NULL,
  `level` int NOT NULL,
  `node_code` varchar(64) DEFAULT NULL,
  `node_name` varchar(128) NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  `source_type` varchar(32) NOT NULL,
  `status` varchar(32) NOT NULL,
  `active_code` varchar(64) GENERATED ALWAYS AS (if((`deleted` = 0),`node_code`,NULL)) STORED,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_active_code` (`formal_course_id`,`active_code`),
  KEY `ix_knowledge_chapter` (`formal_course_id`,`deleted`,`catalog_node_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `learning_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `allow_late_submit` bit(1) NOT NULL,
  `catalog_node_id` bigint DEFAULT NULL,
  `class_id` bigint NOT NULL,
  `creator_id` bigint NOT NULL,
  `deadline_at` datetime(6) DEFAULT NULL,
  `description` text,
  `knowledge_node_ids_json` json DEFAULT NULL,
  `paper_id` bigint DEFAULT NULL,
  `resource_ids_json` json DEFAULT NULL,
  `score_component` varchar(80) DEFAULT NULL,
  `start_at` datetime(6) DEFAULT NULL,
  `status` varchar(32) NOT NULL,
  `submit_method` varchar(32) NOT NULL,
  `task_title` varchar(160) NOT NULL,
  `task_type` varchar(32) NOT NULL,
  `total_score` decimal(6,2) NOT NULL,
  `video_threshold` int DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `content` text NOT NULL,
  `is_read` bit(1) NOT NULL,
  `receiver_id` bigint NOT NULL,
  `sender_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `notification` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `content` text,
  `is_read` bit(1) NOT NULL,
  `link` varchar(500) DEFAULT NULL,
  `title` varchar(200) NOT NULL,
  `type` varchar(50) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qa_meeting` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `class_id` bigint NOT NULL,
  `description` varchar(1000) DEFAULT NULL,
  `question_id` bigint NOT NULL,
  `scheduled_at` datetime(6) NOT NULL,
  `status` varchar(32) NOT NULL,
  `student_deleted` bit(1) NOT NULL,
  `student_id` bigint NOT NULL,
  `teacher_deleted` bit(1) NOT NULL,
  `teacher_id` bigint NOT NULL,
  `topic` varchar(160) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qa_message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `content` varchar(2000) NOT NULL,
  `question_id` bigint NOT NULL,
  `sender_id` bigint NOT NULL,
  `sender_type` varchar(32) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qa_question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `class_id` bigint NOT NULL,
  `content` varchar(2000) NOT NULL,
  `status` varchar(32) NOT NULL,
  `student_id` bigint NOT NULL,
  `teacher_id` bigint NOT NULL,
  `title` varchar(160) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `question` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `analysis` text,
  `answer_json` json DEFAULT NULL,
  `catalog_node_id` bigint DEFAULT NULL,
  `class_id` bigint DEFAULT NULL,
  `coding_language` varchar(32) DEFAULT NULL,
  `course_id` bigint DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `difficulty` varchar(32) NOT NULL,
  `judge_config_json` json DEFAULT NULL,
  `options_json` json DEFAULT NULL,
  `question_type` varchar(32) NOT NULL,
  `score` decimal(6,2) NOT NULL,
  `status` varchar(32) NOT NULL,
  `stem` text NOT NULL,
  `bank_code` varchar(48) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_question_bank` (`course_id`,`bank_code`),
  KEY `ix_question_author` (`created_by`,`deleted`,`status`,`question_type`,`difficulty`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `question_knowledge` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `node_id` bigint NOT NULL,
  `question_id` bigint NOT NULL,
  `relevance` decimal(5,2) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_question_knowledge` (`question_id`,`node_id`),
  KEY `ix_qk_node_question` (`node_id`,`question_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `student_profile` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `department` varchar(128) DEFAULT NULL,
  `grade` varchar(64) DEFAULT NULL,
  `major` varchar(128) DEFAULT NULL,
  `school` varchar(128) NOT NULL,
  `student_no` varchar(64) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK6nbm9kfv6tfssgt3salckmus1` (`student_no`),
  UNIQUE KEY `UK99mm2qc8gq78mojsjmdhqqrtd` (`user_id`),
  KEY `ix_book_student_profile` (`user_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `task_submission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `ai_result_id` bigint DEFAULT NULL,
  `graded_at` datetime(6) DEFAULT NULL,
  `graded_by` bigint DEFAULT NULL,
  `score` decimal(6,2) DEFAULT NULL,
  `status` varchar(32) NOT NULL,
  `student_id` bigint NOT NULL,
  `submit_at` datetime(6) DEFAULT NULL,
  `submit_extra_json` json DEFAULT NULL,
  `submit_file_name` varchar(255) DEFAULT NULL,
  `submit_file_url` varchar(500) DEFAULT NULL,
  `submit_text` longtext,
  `task_id` bigint NOT NULL,
  `teacher_comment` text,
  PRIMARY KEY (`id`),
  KEY `ix_book_task_submission` (`task_id`,`deleted`,`student_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `teacher_profile` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `department` varchar(128) DEFAULT NULL,
  `school` varchar(128) NOT NULL,
  `teacher_no` varchar(64) DEFAULT NULL,
  `title` varchar(64) DEFAULT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKb9a4ejs1gihop3frqkrwe991p` (`user_id`),
  UNIQUE KEY `UK7ib30f4rikmxkfoo3d8ddln97` (`teacher_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `teaching_class` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `class_name` varchar(128) NOT NULL,
  `class_type` varchar(20) DEFAULT NULL,
  `course_id` bigint DEFAULT NULL,
  `course_info_json` json DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `invite_code` varchar(32) DEFAULT NULL,
  `semester` varchar(32) NOT NULL,
  `start_date` date DEFAULT NULL,
  `status` varchar(32) NOT NULL,
  `teacher_id` bigint NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `avatar_url` varchar(255) DEFAULT NULL,
  `email` varchar(128) DEFAULT NULL,
  `last_login_at` datetime(6) DEFAULT NULL,
  `password_hash` varchar(255) NOT NULL,
  `real_name` varchar(64) NOT NULL,
  `status` varchar(32) NOT NULL,
  `user_type` varchar(16) NOT NULL,
  `username` varchar(64) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK5c856itaihtmi69ni04cmpc4m` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `video_learning_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `deleted` bit(1) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `action_type` varchar(32) NOT NULL,
  `client_session_id` varchar(128) DEFAULT NULL,
  `event_at` datetime(6) NOT NULL,
  `play_end_second` int NOT NULL,
  `play_start_second` int NOT NULL,
  `resource_id` bigint DEFAULT NULL,
  `student_id` bigint NOT NULL,
  `video_id` bigint NOT NULL,
  `watched_seconds` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `video_marker` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_id` bigint NOT NULL,
  `node_id` bigint NOT NULL,
  `asset` varchar(48) NOT NULL,
  `revision` varchar(36) NOT NULL,
  `from_ms` bigint NOT NULL,
  `to_ms` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_study_marker` (`class_id`,`asset`,`revision`,`node_id`,`from_ms`,`to_ms`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `video_span` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `class_id` bigint NOT NULL,
  `student_id` bigint NOT NULL,
  `asset` varchar(48) NOT NULL,
  `revision` varchar(36) NOT NULL,
  `session_id` varchar(36) NOT NULL,
  `event_key` varchar(80) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `from_ms` bigint NOT NULL,
  `to_ms` bigint NOT NULL,
  `began` bigint NOT NULL,
  `ended` bigint NOT NULL,
  `speed` double NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_study_event` (`session_id`,`event_key`),
  KEY `ix_span_scope` (`class_id`,`asset`,`revision`,`student_id`,`began`),
  KEY `ix_span_time` (`student_id`,`ended`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `video_study_session` (
  `id` varchar(36) NOT NULL,
  `class_id` bigint NOT NULL,
  `student_id` bigint NOT NULL,
  `task_id` bigint DEFAULT NULL,
  `asset` varchar(48) NOT NULL,
  `revision` varchar(36) NOT NULL,
  `opened_at` bigint NOT NULL,
  `last_at` bigint NOT NULL,
  `position_ms` bigint NOT NULL,
  `closed` bit(1) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_study_resume` (`class_id`,`student_id`,`asset`,`revision`,`last_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

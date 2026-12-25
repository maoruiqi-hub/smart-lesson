-- Run once per schema after the course tables. Re-running preserves existing records.
CREATE TABLE IF NOT EXISTS t62_study_material (
  course_code VARCHAR(128) NOT NULL, kind VARCHAR(12) NOT NULL, resource_id VARCHAR(128) NOT NULL,
  duration_sec DOUBLE PRECISION, segments TEXT, PRIMARY KEY(course_code,kind,resource_id)
);
-- Optional shared media identity. Progress and task bindings still belong to each source.
ALTER TABLE t62_study_material ADD COLUMN IF NOT EXISTS content_key VARCHAR(128);
CREATE TABLE IF NOT EXISTS t62_study_binding (
  course_code VARCHAR(128) NOT NULL, task_no VARCHAR(128) NOT NULL,
  kind VARCHAR(12) NOT NULL, resource_id VARCHAR(128) NOT NULL,
  PRIMARY KEY(course_code, task_no)
);
CREATE TABLE IF NOT EXISTS t62_study_policy (
  course_code VARCHAR(128) PRIMARY KEY, video_ratio DOUBLE PRECISION NOT NULL DEFAULT 0.9 CHECK(video_ratio > 0 AND video_ratio <= 1)
);
CREATE TABLE IF NOT EXISTS t62_study_event (
  student_no VARCHAR(128) NOT NULL, course_code VARCHAR(128) NOT NULL,
  event_id VARCHAR(128) NOT NULL, session_id VARCHAR(128) NOT NULL, rec_id VARCHAR(128),
  kind VARCHAR(12) NOT NULL, resource_id VARCHAR(128) NOT NULL, event_type VARCHAR(24) NOT NULL,
  from_sec DOUBLE PRECISION, to_sec DOUBLE PRECISION, rate DOUBLE PRECISION,
  active_ms BIGINT NOT NULL, happened_at BIGINT NOT NULL, digest VARCHAR(64) NOT NULL,
  PRIMARY KEY(student_no,event_id)
);
CREATE INDEX IF NOT EXISTS idx_t62_events ON t62_study_event(student_no,course_code,kind,resource_id,happened_at);
CREATE TABLE IF NOT EXISTS t62_study_completion (
  student_no VARCHAR(128) NOT NULL, course_code VARCHAR(128) NOT NULL,
  task_no VARCHAR(128) NOT NULL, finished_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(student_no,course_code,task_no)
);
-- Only questions explicitly released for practice may be served by the drill endpoint.
CREATE TABLE IF NOT EXISTS t62_practice_question (
  course_code VARCHAR(128) NOT NULL, question_id VARCHAR(128) NOT NULL,
  PRIMARY KEY(course_code,question_id)
);
CREATE TABLE IF NOT EXISTS t62_drill (
  drill_id VARCHAR(64) PRIMARY KEY, student_no VARCHAR(128) NOT NULL, course_code VARCHAR(128) NOT NULL,
  kp_id VARCHAR(128) NOT NULL, run_id VARCHAR(128), node_id VARCHAR(128), rec_id VARCHAR(128),
  action_id VARCHAR(128) NOT NULL, digest VARCHAR(64) NOT NULL, question_ids TEXT NOT NULL, version_hash VARCHAR(64) NOT NULL,
  expires_at BIGINT NOT NULL, submit_key VARCHAR(128), submit_hash VARCHAR(64),
  attempt_id VARCHAR(64) UNIQUE, receipt TEXT, finished_at BIGINT,
  UNIQUE(student_no,action_id), UNIQUE(student_no,submit_key)
);
CREATE INDEX IF NOT EXISTS idx_t62_drill_history ON t62_drill(student_no,course_code,finished_at);
CREATE TABLE IF NOT EXISTS t62_submission_key (
  student_no VARCHAR(128) NOT NULL, submission_key VARCHAR(128) NOT NULL,
  task_no VARCHAR(128) NOT NULL, digest VARCHAR(64) NOT NULL, submission_id VARCHAR(128) NOT NULL,
  PRIMARY KEY(student_no,submission_key)
);

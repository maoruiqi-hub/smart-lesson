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

-- Daily, course-scoped bounties. One row is both the claim and its immutable reward ledger.
CREATE TABLE IF NOT EXISTS t62_bounty (
  student_no VARCHAR(128) NOT NULL, course_code VARCHAR(128) NOT NULL,
  event_day VARCHAR(10) NOT NULL, kp_id VARCHAR(128) NOT NULL, kp_name TEXT NOT NULL,
  medal VARCHAR(16) NOT NULL, drill_id VARCHAR(64) NOT NULL UNIQUE REFERENCES t62_drill(drill_id),
  accepted_at BIGINT NOT NULL, expires_at BIGINT NOT NULL, finished_at BIGINT,
  correct_count INTEGER CHECK (correct_count BETWEEN 0 AND 3),
  points INTEGER NOT NULL CHECK (points >= 0),
  PRIMARY KEY(student_no,course_code,event_day,kp_id)
);

-- A registration is also the permanent award record for one course contest.
CREATE TABLE IF NOT EXISTS t62_contest (
  course_code VARCHAR(128) NOT NULL, contest_id VARCHAR(128) NOT NULL,
  title VARCHAR(180) NOT NULL, description TEXT NOT NULL, venue VARCHAR(180) NOT NULL,
  opens_at TIMESTAMP WITH TIME ZONE NOT NULL, closes_at TIMESTAMP WITH TIME ZONE NOT NULL,
  starts_at TIMESTAMP WITH TIME ZONE NOT NULL, medal VARCHAR(24) NOT NULL,
  medal_title VARCHAR(100) NOT NULL, is_demo BOOLEAN NOT NULL DEFAULT FALSE,
  PRIMARY KEY (course_code, contest_id),
  CHECK (opens_at < closes_at AND closes_at <= starts_at),
  CHECK (medal IN ('cup','quill'))
);
CREATE TABLE IF NOT EXISTS t62_contest_registration (
  student_no VARCHAR(128) NOT NULL, course_code VARCHAR(128) NOT NULL, contest_id VARCHAR(128) NOT NULL,
  registered_at BIGINT NOT NULL, title VARCHAR(180) NOT NULL, medal VARCHAR(24) NOT NULL,
  medal_title VARCHAR(100) NOT NULL,
  PRIMARY KEY (student_no, course_code, contest_id),
  FOREIGN KEY (course_code, contest_id) REFERENCES t62_contest(course_code, contest_id)
);

CREATE TABLE IF NOT EXISTS t62_student_goal (
  student_no VARCHAR(128) NOT NULL, course_code VARCHAR(128) NOT NULL,
  preset VARCHAR(24) NOT NULL, goal_text TEXT NOT NULL, recommended_json TEXT NOT NULL,
  source VARCHAR(16) NOT NULL, graph_version TEXT NOT NULL, goal_version BIGINT NOT NULL,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(student_no, course_code)
);

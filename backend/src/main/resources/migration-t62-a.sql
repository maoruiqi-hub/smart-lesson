-- Apply before deploying the D4 server. One committed action per revision.
CREATE TABLE IF NOT EXISTS tower_v2_action (
  run_id VARCHAR(64) NOT NULL,
  revision BIGINT NOT NULL,
  action_id VARCHAR(80) NOT NULL,
  evaluation_id VARCHAR(64),
  turn_index INTEGER,
  receipt_id VARCHAR(128),
  request_json TEXT NOT NULL,
  snapshot_json TEXT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (run_id, revision),
  UNIQUE (run_id, action_id),
  UNIQUE (run_id, evaluation_id, turn_index),
  UNIQUE (run_id, receipt_id)
);

-- D7. Reapply this idempotent migration when upgrading an existing D4 database.
CREATE TABLE IF NOT EXISTS tower_v2_report (
  evaluation_id VARCHAR(64) PRIMARY KEY,
  report_json TEXT NOT NULL
);

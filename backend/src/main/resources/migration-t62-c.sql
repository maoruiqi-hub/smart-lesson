-- T6-2 C 模块迁移：学习驾驶舱推荐与反馈。
-- 兼容 PostgreSQL / Kingbase；不建跨模块外键，避免与 A/B 表结构迁移互相阻塞。

CREATE TABLE IF NOT EXISTS t62_recommendation (
    rec_id              VARCHAR(64) PRIMARY KEY,
    student_no          VARCHAR(64) NOT NULL,
    course_code         VARCHAR(64) NOT NULL,
    kp_id               VARCHAR(64),
    source              VARCHAR(16) NOT NULL DEFAULT 'rule',
    status              VARCHAR(16) NOT NULL DEFAULT 'ready',
    model_status        VARCHAR(16),
    priority            NUMERIC(5, 1),
    evidence_version    VARCHAR(128),
    grade_version       VARCHAR(128),
    rule_version        VARCHAR(32) NOT NULL DEFAULT 'g1',
    feedback_version    VARCHAR(128),
    composite_version   VARCHAR(320),
    reason              VARCHAR(512),
    check_text          VARCHAR(512),
    evidence_ids_json   TEXT,
    steps_json          TEXT,
    alternative_json    TEXT,
    model_hypothesis    VARCHAR(512),
    failure_category    VARCHAR(64),
    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    generated_at        TIMESTAMP,
    replaced_by         VARCHAR(64)
);

CREATE INDEX IF NOT EXISTS idx_t62_rec_student_course
    ON t62_recommendation (student_no, course_code, updated_at);
CREATE INDEX IF NOT EXISTS idx_t62_rec_composite
    ON t62_recommendation (student_no, course_code, composite_version);

CREATE TABLE IF NOT EXISTS t62_recommendation_feedback (
    id              VARCHAR(64) PRIMARY KEY,
    rec_id          VARCHAR(64) NOT NULL,
    student_no      VARCHAR(64) NOT NULL,
    course_code     VARCHAR(64) NOT NULL,
    action_id       VARCHAR(32) NOT NULL,
    step_id         VARCHAR(32),
    event           VARCHAR(16) NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_t62_rec_feedback_rec_action UNIQUE (rec_id, action_id)
);

CREATE INDEX IF NOT EXISTS idx_t62_feedback_student_course
    ON t62_recommendation_feedback (student_no, course_code, updated_at);

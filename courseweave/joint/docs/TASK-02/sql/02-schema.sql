SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database() AND table_name='course' AND column_name='knowledge_version'),'SELECT 1','ALTER TABLE course ADD COLUMN knowledge_version INT NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database() AND table_name='exam_paper_question' AND column_name='knowledge_node_ids_json'),'SELECT 1','ALTER TABLE exam_paper_question ADD COLUMN knowledge_node_ids_json JSON NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;
CREATE TABLE IF NOT EXISTS knowledge_migration_review (
  kind VARCHAR(32) NOT NULL, row_id BIGINT NOT NULL,
  original_json JSON NOT NULL, result_json JSON NULL,
  decision VARCHAR(32) NOT NULL, recorded_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (kind,row_id)
) ENGINE=InnoDB;

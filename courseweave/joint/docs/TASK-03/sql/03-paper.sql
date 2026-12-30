-- MySQL 8. 先执行基线核对及备份。保留旧卷 NULL，避免推断历史版本。
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
    AND table_name='exam_paper' AND column_name='paper_status'),
    'SELECT 1', 'ALTER TABLE exam_paper ADD COLUMN paper_status VARCHAR(16) NULL');
PREPARE paper_patch FROM @ddl;
EXECUTE paper_patch;
DEALLOCATE PREPARE paper_patch;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
    AND table_name='exam_paper' AND column_name='paper_revision'),
    'SELECT 1', 'ALTER TABLE exam_paper ADD COLUMN paper_revision INT NULL');
PREPARE paper_patch FROM @ddl;
EXECUTE paper_patch;
DEALLOCATE PREPARE paper_patch;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
    AND table_name='exam_paper' AND column_name='instructions'),
    'SELECT 1', 'ALTER TABLE exam_paper ADD COLUMN instructions TEXT NULL');
PREPARE paper_patch FROM @ddl;
EXECUTE paper_patch;
DEALLOCATE PREPARE paper_patch;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
    AND table_name='exam_paper' AND column_name='summary_json'),
    'SELECT 1', 'ALTER TABLE exam_paper ADD COLUMN summary_json JSON NULL');
PREPARE paper_patch FROM @ddl;
EXECUTE paper_patch;
DEALLOCATE PREPARE paper_patch;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
    AND table_name='exam_paper_question' AND column_name='question_snapshot_json'),
    'SELECT 1', 'ALTER TABLE exam_paper_question ADD COLUMN question_snapshot_json JSON NULL');
PREPARE paper_patch FROM @ddl;
EXECUTE paper_patch;
DEALLOCATE PREPARE paper_patch;

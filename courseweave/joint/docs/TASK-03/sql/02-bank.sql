-- Only bank_code identifies public rows. NULL created_by by itself never grants access.
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
  AND table_name='question' AND column_name='bank_code'),'SELECT 1','ALTER TABLE question ADD COLUMN bank_code VARCHAR(48) NULL');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=database()
  AND table_name='question' AND column_name='created_by' AND is_nullable='NO'),
  'ALTER TABLE question MODIFY COLUMN created_by BIGINT NULL','SELECT 1');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=database()
  AND table_name='question' AND index_name='uk_question_bank'),
  'SELECT 1','ALTER TABLE question ADD UNIQUE INDEX uk_question_bank(course_id, bank_code)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=database()
  AND table_name='question' AND index_name='ix_question_author'),
  'SELECT 1','ALTER TABLE question ADD INDEX ix_question_author(created_by,deleted,status,question_type,difficulty)');
PREPARE patch FROM @ddl;
EXECUTE patch;
DEALLOCATE PREPARE patch;

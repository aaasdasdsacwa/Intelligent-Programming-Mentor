-- 学习设置和按语言查看测评结果。可重复执行。
USE smart_tutor;

SET @has_targets := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_profile' AND COLUMN_NAME = 'learning_targets_json');
SET @sql := IF(@has_targets = 0,
    'ALTER TABLE user_profile ADD COLUMN learning_targets_json JSON NULL COMMENT ''学习目标组合''',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_summary := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_record' AND COLUMN_NAME = 'summary');
SET @sql := IF(@has_summary = 0,
    'ALTER TABLE assessment_record ADD COLUMN summary TEXT NULL COMMENT ''本次测评评价摘要''',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

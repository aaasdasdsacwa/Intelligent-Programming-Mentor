-- ==========================================
-- 第四阶段：个性化推荐与动态学习路径（3 建表 + 2 幂等 ALTER）
-- 说明：
--   1. 幂等设计：CREATE TABLE IF NOT EXISTS + information_schema 检查动态 ALTER，可重复执行
--   2. 编码注意：文件为 UTF-8 无 BOM；Windows 下必须用 Git Bash 执行：
--      /d/mysql-8.0.24-winx64/bin/mysql.exe --default-character-set=utf8mb4 -uroot -p123456 smart_tutor < db/phase4_tables.sql
--      禁用 cmd/PowerShell 原生重定向（GBK 会损坏中文）
--   3. 字符串内单引号用 '' 双写（SQL 标准转义，mysql 客户端兼容）
--   4. learning_path/path_node 的 ALTER 列带 DEFAULT，老数据自动回填无需 UPDATE
--   5. 本文件无种子数据（行为/会话/调整记录均为运行时产生）
-- ==========================================

SET NAMES utf8mb4;
USE smart_tutor;

-- ==========================================
-- 1. 学习行为明细（掌握度重算与学习分析的数据源，阶段5消费）
-- ==========================================
CREATE TABLE IF NOT EXISTS `learning_record` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`            BIGINT       NOT NULL COMMENT '用户 -> user.id',
  `record_type`        VARCHAR(20)  NOT NULL COMMENT 'learn 学习/practice 练习/code 编程/assess 测评',
  `knowledge_point_id` BIGINT       DEFAULT NULL COMMENT '关联知识点 -> knowledge_point.id',
  `resource_id`        BIGINT       DEFAULT NULL COMMENT '关联资源 -> learning_resource.id',
  `problem_id`         BIGINT       DEFAULT NULL COMMENT '关联题目 -> problem.id',
  `duration`           INT          DEFAULT NULL COMMENT '时长（秒）',
  `content`            VARCHAR(255) DEFAULT NULL COMMENT '备注',
  `record_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '行为发生时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `record_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习行为明细';

-- ==========================================
-- 2. 学习会话（进入模块到离开的连续学习段）
-- ==========================================
CREATE TABLE IF NOT EXISTS `study_session` (
  `id`           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`      BIGINT      NOT NULL COMMENT '用户 -> user.id',
  `session_type` VARCHAR(20) NOT NULL COMMENT 'roadmap/knowledge/practice/coding/assistant',
  `start_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
  `end_time`     DATETIME    DEFAULT NULL COMMENT '结束时间',
  `duration`     INT         DEFAULT NULL COMMENT '时长（秒）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习会话';

-- ==========================================
-- 3. 路线调整记录（动态路径的核心凭证）
-- ==========================================
CREATE TABLE IF NOT EXISTS `path_adjustment_record` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `path_id`         BIGINT      NOT NULL COMMENT '关联路线 -> learning_path.id',
  `reason_type`     VARCHAR(20) NOT NULL COMMENT 'mastery_change 掌握度变化/user_feedback 用户反馈/manual 手动/ai_suggest AI建议',
  `trigger_by`      VARCHAR(20) NOT NULL COMMENT 'ai/system/admin/user',
  `reason`          TEXT        DEFAULT NULL COMMENT '调整原因描述',
  `before_snapshot` JSON        DEFAULT NULL COMMENT '调整前节点快照',
  `after_snapshot`  JSON        DEFAULT NULL COMMENT '调整后节点快照',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_path_id` (`path_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='路线调整记录';

-- ==========================================
-- 4. 现有表加列（幂等：information_schema 检查 + PREPARE 动态 ALTER）
-- ==========================================

-- learning_path +status（active 进行中 / archived 已归档）
SET @col_p_status := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'learning_path' AND COLUMN_NAME = 'status');
SET @sql_p_status := IF(@col_p_status = 0,
  'ALTER TABLE `learning_path` ADD COLUMN `status` VARCHAR(20) NOT NULL DEFAULT ''active'' COMMENT ''状态 active 进行中/archived 已归档'' AFTER `target`',
  'SELECT 1');
PREPARE stmt_p_status FROM @sql_p_status; EXECUTE stmt_p_status; DEALLOCATE PREPARE stmt_p_status;

-- learning_path +progress（0-100）
SET @col_p_progress := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'learning_path' AND COLUMN_NAME = 'progress');
SET @sql_p_progress := IF(@col_p_progress = 0,
  'ALTER TABLE `learning_path` ADD COLUMN `progress` TINYINT NOT NULL DEFAULT 0 COMMENT ''进度 0-100'' AFTER `status`',
  'SELECT 1');
PREPARE stmt_p_progress FROM @sql_p_progress; EXECUTE stmt_p_progress; DEALLOCATE PREPARE stmt_p_progress;

-- path_node +knowledge_point_id（正式挂知识点，matched_tag 保留过渡）
SET @col_n_point := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'path_node' AND COLUMN_NAME = 'knowledge_point_id');
SET @sql_n_point := IF(@col_n_point = 0,
  'ALTER TABLE `path_node` ADD COLUMN `knowledge_point_id` BIGINT DEFAULT NULL COMMENT ''关联知识点 -> knowledge_point.id'' AFTER `matched_tag`',
  'SELECT 1');
PREPARE stmt_n_point FROM @sql_n_point; EXECUTE stmt_n_point; DEALLOCATE PREPARE stmt_n_point;

-- ==========================================
-- 验证查询（执行后应显示 3 张新表可查 + 3 个新列存在）
-- ==========================================
SELECT COUNT(*) AS learning_record_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'learning_record';
SELECT COUNT(*) AS study_session_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'study_session';
SELECT COUNT(*) AS adjustment_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'path_adjustment_record';
SELECT COUNT(*) AS path_status_col FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'learning_path' AND COLUMN_NAME = 'status';
SELECT COUNT(*) AS path_progress_col FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'learning_path' AND COLUMN_NAME = 'progress';
SELECT COUNT(*) AS node_point_col FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'path_node' AND COLUMN_NAME = 'knowledge_point_id';

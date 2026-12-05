-- ==========================================
-- 第七阶段：学习分析与可视化 + 个人中心（3 建表 + 1 更名 + 1 幂等 ALTER，无种子数据）
-- 说明：
--   1. 幂等设计：CREATE TABLE IF NOT EXISTS + information_schema 检查后动态 RENAME/ALTER，可重复执行
--   2. 编码注意：文件为 UTF-8 无 BOM；Windows 下必须用 Git Bash 执行：
--      /d/mysql-8.0.24-winx64/bin/mysql.exe --default-character-set=utf8mb4 -uroot -p123456 smart_tutor < db/phase7_tables.sql
--      禁用 cmd/PowerShell 原生重定向（GBK 会损坏中文）
--   3. question_submit -> code_submission 更名：列完全不变，仅语义收敛为"提交汇总快照"，
--      逐测试点明细拆到 judge_record。数据 100% 保留；回滚只需反向 RENAME。
--      更名后的判定条件写成"源表在且目标表不在"，重复执行不会报错。
--   4. 设计稿修订（已同步 docs/03）：
--      - judge_record 加 testcase_total/error_msg（当前题库单测试点，保留总数列为阶段 8 多测试点留位）
--      - user_favorite 加 remark（收藏备注）
--      - notification 加 link（点击跳转路由，通知才有可操作性）
--      - ai_analysis_record.target_type 增加取值 report（学习报告的 AI 建议存档，target_id = user_id）
-- ==========================================

SET NAMES utf8mb4;
USE smart_tutor;

-- ==========================================
-- 1. question_submit -> code_submission（更名，列不变）
-- ==========================================
SET @has_old := (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'question_submit');
SET @has_new := (SELECT COUNT(*) FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'code_submission');
SET @sql_rename := IF(@has_old = 1 AND @has_new = 0,
  'RENAME TABLE `question_submit` TO `code_submission`',
  'SELECT 1');
PREPARE stmt_rename FROM @sql_rename; EXECUTE stmt_rename; DEALLOCATE PREPARE stmt_rename;

-- 新装环境没有 question_submit 时，直接建出 code_submission（与 init_db.sql 中的列定义保持一致）
CREATE TABLE IF NOT EXISTS `code_submission` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `language`    VARCHAR(20)  NOT NULL COMMENT '编程语言',
  `code`        TEXT         NOT NULL COMMENT '提交的源码',
  `status`      INT          NOT NULL DEFAULT 0 COMMENT '0 AC/1 WA/2 CE/3 RE/4 TLE',
  `error_msg`   TEXT         NULL COMMENT '报错信息',
  `run_time`    BIGINT       NULL COMMENT '运行耗时 ms',
  `problem_id`  BIGINT       NOT NULL COMMENT '题目 -> problem.id',
  `user_id`     BIGINT       NOT NULL COMMENT '用户 -> user.id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_problem_id` (`problem_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='代码提交汇总快照';

-- ==========================================
-- 2. problem 加判题参数列（幂等）
-- ==========================================
SET @col_time := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem' AND COLUMN_NAME = 'time_limit_ms');
SET @sql_time := IF(@col_time = 0,
  'ALTER TABLE `problem` ADD COLUMN `time_limit_ms` INT NOT NULL DEFAULT 5000 COMMENT ''时间限制 ms'' AFTER `submit_count`',
  'SELECT 1');
PREPARE stmt_time FROM @sql_time; EXECUTE stmt_time; DEALLOCATE PREPARE stmt_time;

SET @col_mem := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem' AND COLUMN_NAME = 'memory_limit_mb');
SET @sql_mem := IF(@col_mem = 0,
  'ALTER TABLE `problem` ADD COLUMN `memory_limit_mb` INT NOT NULL DEFAULT 128 COMMENT ''内存限制 MB'' AFTER `time_limit_ms`',
  'SELECT 1');
PREPARE stmt_mem FROM @sql_mem; EXECUTE stmt_mem; DEALLOCATE PREPARE stmt_mem;

-- 编译型语言启动更慢，给 C++/Go/Java 之外不做区分，仅把默认值抬到与原沙箱硬编码一致的 5000ms
UPDATE `problem` SET `time_limit_ms` = 5000 WHERE `time_limit_ms` IS NULL OR `time_limit_ms` <= 0;
UPDATE `problem` SET `memory_limit_mb` = 128 WHERE `memory_limit_mb` IS NULL OR `memory_limit_mb` <= 0;

-- ==========================================
-- 3. judge_record 判题明细（逐测试点）
-- ==========================================
CREATE TABLE IF NOT EXISTS `judge_record` (
  `id`             BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `submission_id`  BIGINT NOT NULL COMMENT '关联提交 -> code_submission.id',
  `testcase_no`    INT    NOT NULL DEFAULT 1 COMMENT '测试点序号，从 1 开始',
  `testcase_total` INT    NOT NULL DEFAULT 1 COMMENT '本次判题的测试点总数（当前题库单测试点，阶段 8 多测试点留位）',
  `input`          TEXT   NULL COMMENT '该测试点输入',
  `expected`       TEXT   NULL COMMENT '期望输出',
  `actual`         TEXT   NULL COMMENT '实际输出',
  `status`         INT    NOT NULL DEFAULT 0 COMMENT '该点状态 0 AC/1 WA/2 CE/3 RE/4 TLE',
  `error_msg`      TEXT   NULL COMMENT '该点报错信息',
  `time_ms`        BIGINT NULL COMMENT '该点耗时 ms',
  `memory_kb`      BIGINT NULL COMMENT '该点内存 KB',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_submission_id` (`submission_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='判题明细（逐测试点）';

-- ==========================================
-- 4. user_favorite 收藏
-- ==========================================
CREATE TABLE IF NOT EXISTS `user_favorite` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT      NOT NULL COMMENT '用户 -> user.id',
  `target_type` VARCHAR(20) NOT NULL COMMENT 'problem 编程题/course 课程/resource 资源/knowledge_point 知识点',
  `target_id`   BIGINT      NOT NULL COMMENT '目标 id',
  `remark`      VARCHAR(255) NULL COMMENT '收藏备注',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_favorite` (`user_id`, `target_type`, `target_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户收藏';

-- ==========================================
-- 5. notification 站内通知
-- ==========================================
CREATE TABLE IF NOT EXISTS `notification` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT       NOT NULL COMMENT '接收用户 -> user.id',
  `type`        VARCHAR(20)  NOT NULL DEFAULT 'system' COMMENT 'system 系统/learning 学习/achievement 成就',
  `title`       VARCHAR(100) NOT NULL COMMENT '标题',
  `content`     TEXT         NULL COMMENT '内容',
  `link`        VARCHAR(255) NULL COMMENT '点击跳转的前端路由',
  `is_read`     TINYINT      NOT NULL DEFAULT 0 COMMENT '0 未读/1 已读',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_read` (`user_id`, `is_read`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站内通知';

-- ==========================================
-- 验证查询
-- ==========================================
SELECT CONCAT('code_submission=', COUNT(*)) AS t FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'code_submission';
SELECT CONCAT('question_submit_gone=', 1 - COUNT(*)) AS t FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'question_submit';
SELECT CONCAT('judge_record=', COUNT(*)) AS t FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'judge_record';
SELECT CONCAT('user_favorite=', COUNT(*)) AS t FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'user_favorite';
SELECT CONCAT('notification=', COUNT(*)) AS t FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'notification';
SELECT CONCAT('problem_limit_cols=', COUNT(*)) AS t FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem'
    AND COLUMN_NAME IN ('time_limit_ms', 'memory_limit_mb');
SELECT CONCAT('submissions_kept=', COUNT(*)) AS t FROM `code_submission`;

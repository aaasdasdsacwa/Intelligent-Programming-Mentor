-- ==========================================
-- 第六阶段：AI 学习助手升级（3 建表，无种子数据，全部运行时产生）
-- 说明：
--   1. 幂等设计：CREATE TABLE IF NOT EXISTS，可重复执行
--   2. 编码注意：文件为 UTF-8 无 BOM；Windows 下必须用 Git Bash 执行：
--      /d/mysql-8.0.24-winx64/bin/mysql.exe --default-character-set=utf8mb4 -uroot -p123456 smart_tutor < db/phase6_tables.sql
--      禁用 cmd/PowerShell 原生重定向（GBK 会损坏中文）
--   3. ai_chat_session 替代 Redis `tutor:chat_history:{userId}`：历史对话改为落库，
--      Redis 不再承担上下文存储职责（QaServiceImpl 同步改造）
--   4. 设计稿修订（已同步 docs/03）：
--      - ai_chat_session 加 tutor_mode/problem_id/knowledge_point_id/last_active_time
--        （导师三模式与渐进式提示需要会话级上下文；避开 MySQL 关键字故用 tutor_mode 而非 mode）
--      - ai_chat_message 加 hint_level（渐进式提示层级，普通对话为 NULL）
--      - ai_analysis_record 加 problem_id 冗余列（分析历史列表直接显示题名，免回查 question_submit）
-- ==========================================

SET NAMES utf8mb4;
USE smart_tutor;

-- ==========================================
-- 1. AI 会话（通用问答 / 导师模式 / 代码诊断）
-- ==========================================
CREATE TABLE IF NOT EXISTS `ai_chat_session` (
  `id`                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`            BIGINT      NOT NULL COMMENT '用户 -> user.id',
  `session_type`       VARCHAR(20) NOT NULL DEFAULT 'general' COMMENT 'general 通用问答/tutor 导师模式/code_review 代码诊断',
  `tutor_mode`         VARCHAR(20) NULL COMMENT '导师子模式 guide 引导/explain 讲解/challenge 挑战（session_type=tutor 时有效）',
  `title`              VARCHAR(100) NOT NULL DEFAULT '新的对话' COMMENT '会话标题（取首条提问摘要）',
  `problem_id`         BIGINT      NULL COMMENT '关联编程题 -> problem.id（渐进式提示会话）',
  `knowledge_point_id` BIGINT      NULL COMMENT '关联知识点 -> knowledge_point.id',
  `last_active_time`   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近活跃时间（会话列表排序）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_user_type` (`user_id`, `session_type`, `is_deleted`),
  KEY `idx_user_problem` (`user_id`, `problem_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 会话';

-- ==========================================
-- 2. AI 会话消息（多轮上下文的持久化载体）
-- ==========================================
CREATE TABLE IF NOT EXISTS `ai_chat_message` (
  `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `session_id`  BIGINT      NOT NULL COMMENT '所属会话 -> ai_chat_session.id',
  `role`        VARCHAR(20) NOT NULL COMMENT 'user 用户/assistant AI',
  `content`     MEDIUMTEXT  NOT NULL COMMENT '消息内容（Markdown）',
  `token_usage` INT         NULL COMMENT '本条消耗 token（大模型未返回时为 NULL）',
  `hint_level`  TINYINT     NULL COMMENT '渐进式提示层级 1 方向/2 思路/3 关键实现（普通对话为 NULL）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_session_id` (`session_id`),
  KEY `idx_session_time` (`session_id`, `is_deleted`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 会话消息';

-- ==========================================
-- 3. AI 分析产出沉淀（代码诊断报告归档，供代码分析页回看）
-- ==========================================
CREATE TABLE IF NOT EXISTS `ai_analysis_record` (
  `id`               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`          BIGINT      NOT NULL COMMENT '用户 -> user.id',
  `target_type`      VARCHAR(20) NOT NULL DEFAULT 'submission' COMMENT 'submission 提交记录/problem 题目',
  `target_id`        BIGINT      NOT NULL COMMENT '目标 id（按 target_type 指向 question_submit.id 或 problem.id）',
  `problem_id`       BIGINT      NULL COMMENT '冗余题目 id（分析历史列表直接显示题名）',
  `analysis_content` MEDIUMTEXT  NULL COMMENT '分析内容（Markdown 报告全文）',
  `model`            VARCHAR(50) NULL COMMENT '使用的模型名',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_user_target` (`user_id`, `target_type`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 分析记录';

-- ==========================================
-- 验证查询（执行后 3 个表计数应均为 1）
-- ==========================================
SELECT COUNT(*) AS session_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'ai_chat_session';
SELECT COUNT(*) AS message_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'ai_chat_message';
SELECT COUNT(*) AS analysis_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'ai_analysis_record';

-- ==========================================
-- 第五阶段：智能练习与错题强化（2 建表 + 1 幂等 ALTER + 种子 + 统计回填）
-- 说明：
--   1. 幂等设计：CREATE TABLE IF NOT EXISTS + information_schema 检查动态 ALTER + 固定 id INSERT IGNORE，可重复执行
--   2. 编码注意：文件为 UTF-8 无 BOM；Windows 下必须用 Git Bash 执行：
--      /d/mysql-8.0.24-winx64/bin/mysql.exe --default-character-set=utf8mb4 -uroot -p123456 smart_tutor < db/phase5_tables.sql
--      禁用 cmd/PowerShell 原生重定向（GBK 会损坏中文）
--   3. 字符串内单引号用 '' 双写（SQL 标准转义，mysql 客户端兼容）
--   4. wrong_question.question_type：docs/03 设计稿仅有 problem_id，但错题来源有两张题表
--      （problem 编程题 / assessment_question 客观题），故加该列区分 code/objective（已同步修订 docs/03）
--   5. problem_knowledge 种子按题目 tags 与知识点 tag 就近映射（固定 id，重复执行不叠加）；
--      知识树无 Java-OOP/DP 主题，P7 学生类创建、P13 爬楼梯不硬凑映射，留空
--   6. 统计列回填为全量重算（以 question_submit 为准），可重复执行
-- ==========================================

SET NAMES utf8mb4;
USE smart_tutor;

-- ==========================================
-- 1. 题目-知识点关联（多对多，推荐/行为归因的数据源）
-- ==========================================
CREATE TABLE IF NOT EXISTS `problem_knowledge` (
  `id`                 BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `problem_id`         BIGINT NOT NULL COMMENT '编程题 -> problem.id',
  `knowledge_point_id` BIGINT NOT NULL COMMENT '知识点 -> knowledge_point.id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_problem_point` (`problem_id`, `knowledge_point_id`),
  KEY `idx_point_id` (`knowledge_point_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='题目-知识点关联';

-- ==========================================
-- 2. 错题本（编程题 WA 与客观题答错统一沉淀）
-- ==========================================
CREATE TABLE IF NOT EXISTS `wrong_question` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`         BIGINT      NOT NULL COMMENT '用户 -> user.id',
  `question_type`   VARCHAR(20) NOT NULL DEFAULT 'objective' COMMENT 'code 编程题/objective 客观题（对应 problem 表或 assessment_question 表）',
  `problem_id`      BIGINT      NOT NULL COMMENT '题目 id（按 question_type 指向 problem.id 或 assessment_question.id）',
  `wrong_count`     INT         NOT NULL DEFAULT 1 COMMENT '错误次数',
  `last_wrong_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近错误时间',
  `mastery_status`  TINYINT     NOT NULL DEFAULT 0 COMMENT '0 未掌握/1 已掌握/2 已加强',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_q` (`user_id`, `question_type`, `problem_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='错题本';

-- ==========================================
-- 3. problem 加统计列（幂等：information_schema 检查 + PREPARE 动态 ALTER）
-- ==========================================
SET @col_p_accepted := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem' AND COLUMN_NAME = 'accepted_count');
SET @sql_p_accepted := IF(@col_p_accepted = 0,
  'ALTER TABLE `problem` ADD COLUMN `accepted_count` INT NOT NULL DEFAULT 0 COMMENT ''通过次数'' AFTER `tags`',
  'SELECT 1');
PREPARE stmt_p_accepted FROM @sql_p_accepted; EXECUTE stmt_p_accepted; DEALLOCATE PREPARE stmt_p_accepted;

SET @col_p_submit := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem' AND COLUMN_NAME = 'submit_count');
SET @sql_p_submit := IF(@col_p_submit = 0,
  'ALTER TABLE `problem` ADD COLUMN `submit_count` INT NOT NULL DEFAULT 0 COMMENT ''提交次数'' AFTER `accepted_count`',
  'SELECT 1');
PREPARE stmt_p_submit FROM @sql_p_submit; EXECUTE stmt_p_submit; DEALLOCATE PREPARE stmt_p_submit;

-- ==========================================
-- 4. problem_knowledge 种子（固定 id，INSERT IGNORE 幂等）
-- ==========================================
INSERT IGNORE INTO `problem_knowledge` (`id`, `problem_id`, `knowledge_point_id`) VALUES
  (1,  1,  20101), (2,  1,  20102), (3,  1,  21101),  -- A + B：基本类型/运算符/变量
  (4,  2,  20103), (5,  2,  21103),                   -- 回文字符串：字符串
  (6,  3,  20101), (7,  3,  21101),                   -- 斐波那契：基础语法计算
  (8,  4,  20101), (9,  4,  22104), (10, 4,  21201),  -- 数组反转：类型/数组
  (11, 5,  21201), (12, 5,  22302), (13, 5,  20101),  -- 最大元素：数组遍历
  (14, 6,  20103), (15, 6,  23101), (16, 6,  21103),  -- 字符串长度：字符串/Go 基础
  (17, 8,  20203), (18, 8,  20201), (19, 8,  21203),  -- 两数之和：Map/List/字典
  (20, 9,  22302), (21, 9,  21201),                   -- 二分查找：vector/列表
  (22, 10, 20801), (23, 10, 20803),                   -- Spring 路由：IoC/配置装配
  (24, 11, 23401), (25, 11, 23402), (26, 11, 20502),  -- 并发计数器：Goroutine/Channel/同步
  (27, 12, 24301), (28, 12, 24404),                   -- JSON 解析：对象/ES6
  (29, 14, 22202), (30, 14, 22104),                   -- 字符指针求和：指针/类型
  (31, 15, 21201), (32, 15, 22302), (33, 15, 20201);  -- 冒泡排序：列表/vector/List

-- ==========================================
-- 5. problem 统计列回填（以 question_submit 为数据源全量重算，可重复执行）
-- ==========================================
UPDATE `problem` p
JOIN (SELECT problem_id, COUNT(*) AS cnt FROM `question_submit` WHERE is_deleted = 0 GROUP BY problem_id) t
  ON p.id = t.problem_id
SET p.submit_count = t.cnt;

UPDATE `problem` p
JOIN (SELECT problem_id, COUNT(*) AS cnt FROM `question_submit` WHERE is_deleted = 0 AND status = 0 GROUP BY problem_id) t
  ON p.id = t.problem_id
SET p.accepted_count = t.cnt;

-- ==========================================
-- 验证查询（执行后应显示 2 张新表 + 2 个新列 + 33 行种子）
-- ==========================================
SELECT COUNT(*) AS pk_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem_knowledge';
SELECT COUNT(*) AS wq_table FROM information_schema.TABLES
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'wrong_question';
SELECT COUNT(*) AS accepted_col FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem' AND COLUMN_NAME = 'accepted_count';
SELECT COUNT(*) AS submit_col FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'problem' AND COLUMN_NAME = 'submit_count';
SELECT COUNT(*) AS pk_seed_rows FROM `problem_knowledge`;

# 03 数据库完整设计

> 第一阶段设计定稿：28 张表（现有 5 张 + 新建 23 张）。
> **本轮只设计不建表**；各阶段按第 5 节计划执行 DDL，落盘到 `db/phaseN_*.sql`。

## 1. 设计约定

- 沿用现有 5 表风格：`id BIGINT AUTO_INCREMENT` 主键、`create_time`/`update_time DATETIME`、`is_deleted TINYINT` 逻辑删除、InnoDB、utf8mb4、命名下划线小写（MyBatis-Plus 驼峰映射）。
- 逻辑外键 + 普通索引，不建物理 FK（与现有表一致）。
- 关联用户/题目的列一律加索引；高频查询组合建联合索引。
- 需唯一约束的组合（用户-知识点、用户-题目、收藏三元组等）用 UNIQUE KEY。

## 2. 现有 5 表演进关系总览

| 现有表 | 演进方式 | 详情 |
|---|---|---|
| `user` | 保留 | 基本不加列（可选加 `email`）；画像拆至 `user_profile` |
| `problem` | 加列 | 阶段 5：`accepted_count`/`submit_count` 统计列；阶段 7：`time_limit_ms`/`memory_limit_mb` 判题参数列 |
| `learning_path` | 加列 | 阶段 4：`status`(active/archived)、`progress`(0-100) |
| `path_node` | 加列 | 阶段 4：`knowledge_point_id`（`matched_tag` 保留作过渡，阶段 5 后废弃） |
| `question_submit` | 更名 | 阶段 7：`RENAME TABLE question_submit TO code_submission`（列不变，汇总快照语义）；判题明细拆至 `judge_record` |

## 3. 分模块表设计（28 张）

### 3.1 【用户】2 张

**user（现有，保留）**

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| username | VARCHAR(50) UNIQUE | 账号 |
| password | VARCHAR(100) | 密码（阶段 2 建议改 BCrypt 存储） |
| nickname | VARCHAR(50) | 昵称 |
| avatar | VARCHAR(255) | 头像 URL |
| role | VARCHAR(20) | student / admin |
| + 公共列 | | create_time / update_time / is_deleted |

**user_profile（新建，阶段 2）** — 用户学习画像，与 user 1:1

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT UNIQUE | 关联 user |
| target_direction | VARCHAR(50) | 目标方向（如 Java后端） |
| current_level | VARCHAR(20) | 当前水平 beginner/intermediate/advanced |
| preferred_language | VARCHAR(50) | 偏好语言 |
| learning_goal | VARCHAR(255) | 学习目标描述 |
| weekly_study_hours | INT | 每周可学习时长（小时） |
| bio | VARCHAR(500) | 个人简介 |
| + 公共列 | | |

### 3.2 【知识体系】3 张（阶段 3）

**knowledge_category** — 知识分类，树形

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| name | VARCHAR(50) | 分类名（如 Java/数据结构） |
| parent_id | BIGINT | 父分类，0 为根 |
| sort | INT | 排序权重 |
| icon | VARCHAR(50) | 图标名 |
| description | VARCHAR(255) | 描述 |
| + 公共列 | | |

**knowledge_point** — 知识点（全系统掌握度计算的最小单位，字段一次设计到位）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| category_id | BIGINT | 所属分类 |
| name | VARCHAR(100) | 知识点名（如 CAS） |
| description | TEXT | 详细说明 |
| difficulty | VARCHAR(20) | easy/medium/hard |
| sort | INT | 排序 |
| status | TINYINT | 0 草稿 / 1 启用 |
| + 公共列 | | KEY `idx_category_id` |

**knowledge_relation** — 知识点依赖关系（前置/包含/相关）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| parent_point_id | BIGINT | 前置/父知识点 |
| child_point_id | BIGINT | 后继/子知识点 |
| relation_type | VARCHAR(20) | prerequisite 前置 / contain 包含 / related 相关 |
| + 公共列 | | UNIQUE `uk_relation`(parent_point_id, child_point_id, relation_type) |

### 3.3 【课程资源】3 张（阶段 3）

**course** — 课程

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| title | VARCHAR(100) | 课程名 |
| knowledge_point_id | BIGINT NULL | 关联知识点（可空，面向综合课程） |
| cover | VARCHAR(255) | 封面 URL |
| description | TEXT | 简介 |
| difficulty | VARCHAR(20) | 难度 |
| status | TINYINT | 0 未发布 / 1 已发布 |
| + 公共列 | | KEY `idx_point_id` |

**course_chapter** — 课程章节

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| course_id | BIGINT | 所属课程 |
| title | VARCHAR(100) | 章节名 |
| content | MEDIUMTEXT | 章节内容（Markdown） |
| sequence | INT | 章节顺序 |
| resource_id | BIGINT NULL | 关联学习资源（可空） |
| + 公共列 | | KEY `idx_course_id` |

**learning_resource** — 学习资源（视频/文章/PDF/外链）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| type | VARCHAR(20) | video / article / pdf / link |
| title | VARCHAR(100) | 资源标题 |
| url | VARCHAR(255) | 资源地址 |
| knowledge_point_id | BIGINT | 关联知识点 |
| description | VARCHAR(255) | 摘要 |
| + 公共列 | | KEY `idx_point_id` |

### 3.4 【能力评估】3 张（阶段 2）

**assessment** — 评估试卷（初始测评 / 阶段测评）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| title | VARCHAR(100) | 试卷名 |
| type | VARCHAR(20) | initial 初始 / phase 阶段 |
| total_score | INT | 总分 |
| duration | INT | 限时（分钟） |
| status | TINYINT | 0 未发布 / 1 已发布 / 2 已下线 |
| + 公共列 | | |

**assessment_question** — 试卷题目（复用 problem 表题目）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| assessment_id | BIGINT | 所属试卷 |
| problem_id | BIGINT | 关联题目 |
| sequence | INT | 题序 |
| score | INT | 分值 |
| knowledge_point_id | BIGINT NULL | 考察知识点（用于能力画像归因） |
| + 公共列 | | KEY `idx_assessment_id` |

**assessment_record** — 测评作答记录（可多次作答）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| assessment_id | BIGINT | 试卷 |
| user_id | BIGINT | 作答用户 |
| score | INT | 总分 |
| answer_json | TEXT | 作答明细 JSON |
| result_json | TEXT | 各知识点得分明细 JSON（画像归因依据） |
| duration | INT NULL | 用时（秒） |
| + 公共列 | | KEY `idx_user_id`、`idx_assessment_id` |

### 3.5 【能力模型】2 张（阶段 2/3）

**user_knowledge_mastery** — 用户知识点掌握度（阶段 3，系统核心表）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| knowledge_point_id | BIGINT | 知识点 |
| mastery_level | TINYINT | 掌握度 0-100（算法综合：正确率/难度/错误次数/近期表现/编程结果） |
| correct_count | INT | 累计答对次数 |
| wrong_count | INT | 累计答错次数 |
| last_learn_time | DATETIME NULL | 最近学习时间 |
| last_practice_time | DATETIME NULL | 最近练习时间 |
| + 公共列 | | UNIQUE `uk_user_point`(user_id, knowledge_point_id) |

**user_skill_profile** — 用户能力画像（阶段 2）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT UNIQUE | 1:1 用户 |
| skills_json | JSON | 技能标签与等级数组 |
| radar_json | JSON | 雷达图维度分值（如 Java基础/集合/并发/MySQL/Spring） |
| summary | TEXT | AI 生成的能力评价摘要 |
| + 公共列 | | |

### 3.6 【学习行为】2 张（阶段 4）

**learning_record** — 学习行为明细（掌握度重算与学习分析的数据源）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| record_type | VARCHAR(20) | learn 学习 / practice 练习 / code 编程 / assess 测评 |
| knowledge_point_id | BIGINT NULL | 关联知识点 |
| resource_id | BIGINT NULL | 关联资源 |
| problem_id | BIGINT NULL | 关联题目 |
| duration | INT NULL | 时长（秒） |
| content | VARCHAR(255) NULL | 备注 |
| record_time | DATETIME | 行为发生时间 |
| + 公共列 | | KEY `idx_user_time`(user_id, record_time) |

**study_session** — 学习会话（登录到退出的连续学习段）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| session_type | VARCHAR(20) | roadmap/knowledge/practice/coding/assistant |
| start_time | DATETIME | 开始 |
| end_time | DATETIME NULL | 结束 |
| duration | INT NULL | 时长（秒） |
| + 公共列 | | KEY `idx_user_id` |

### 3.7 【题库】3 张（阶段 5）

**problem（现有，加列）**

| 阶段 | 加列 | 类型 | 说明 |
|---|---|---|---|
| 5 | accepted_count | INT | 通过次数 |
| 5 | submit_count | INT | 提交次数 |
| 7 | time_limit_ms | INT | 时间限制（ms），替代硬编码 5000ms |
| 7 | memory_limit_mb | INT | 内存限制（MB），替代硬编码 128MB |

**problem_knowledge** — 题目-知识点关联（多对多）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| problem_id | BIGINT | 题目 |
| knowledge_point_id | BIGINT | 知识点 |
| + 公共列 | | UNIQUE `uk_problem_point`(problem_id, knowledge_point_id) |

**wrong_question** — 错题本（阶段 5）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| problem_id | BIGINT | 错题 |
| wrong_count | INT | 错误次数 |
| last_wrong_time | DATETIME | 最近错误时间 |
| mastery_status | TINYINT | 0 未掌握 / 1 已掌握 / 2 已加强 |
| + 公共列 | | UNIQUE `uk_user_problem`(user_id, problem_id) |

### 3.8 【编程】2 张（阶段 7）

**code_submission** — 即现有 `question_submit` 更名，列不变（language/code/status/error_msg/run_time/problem_id/user_id），保留为提交汇总快照。

**judge_record** — 判题明细（逐测试点）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| submission_id | BIGINT | 关联 code_submission |
| testcase_no | INT | 测试点序号 |
| input | TEXT | 该测试点输入 |
| expected | TEXT | 期望输出 |
| actual | TEXT | 实际输出 |
| status | INT | 该点评测状态（同提交状态枚举） |
| time_ms | BIGINT | 该点耗时 |
| memory_kb | BIGINT | 该点内存 |
| + 公共列 | | KEY `idx_submission_id` |

### 3.9 【学习路径】3 张（阶段 4）

**learning_path（现有，加列）**：阶段 4 加 `status VARCHAR(20) DEFAULT 'active'`（active/archived）、`progress TINYINT DEFAULT 0`（0-100）。

**path_node（现有，加列）**：阶段 4 加 `knowledge_point_id BIGINT NULL`（正式挂知识点；`matched_tag` 保留过渡）。

**path_adjustment_record** — 路线调整记录（动态路径的核心凭证，论文素材）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| path_id | BIGINT | 关联路径 |
| reason_type | VARCHAR(20) | mastery_change 掌握度变化 / user_feedback 用户反馈 / manual 手动 / ai_suggest AI 建议 |
| trigger_by | VARCHAR(20) | ai / system / admin / user |
| reason | TEXT | 调整原因描述 |
| before_snapshot | JSON | 调整前节点快照 |
| after_snapshot | JSON | 调整后节点快照 |
| + 公共列 | | KEY `idx_path_id` |

### 3.10 【AI】3 张（阶段 6）

**ai_chat_session** — AI 会话（替代 Redis `tutor:chat_history:{userId}` 的落库方案）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| session_type | VARCHAR(20) | general 通用问答 / tutor 导师模式 / code_review 代码诊断 |
| title | VARCHAR(100) | 会话标题（取首条提问摘要） |
| + 公共列 | | KEY `idx_user_id` |

**ai_chat_message** — 会话消息

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| session_id | BIGINT | 所属会话 |
| role | VARCHAR(20) | user / assistant |
| content | TEXT | 消息内容 |
| token_usage | INT NULL | 消耗 token（用于统计） |
| + 公共列 | | KEY `idx_session_id` |

**ai_analysis_record** — AI 分析产出沉淀（代码诊断等）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| target_type | VARCHAR(20) | submission / problem |
| target_id | BIGINT | 目标 ID |
| analysis_content | TEXT | 分析内容 |
| model | VARCHAR(50) | 使用的模型 |
| + 公共列 | | KEY `idx_user_id` |

### 3.11 【系统】2 张（阶段 7）

**user_favorite** — 收藏（题目/课程/资源/知识点）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| target_type | VARCHAR(20) | problem / course / resource / knowledge_point |
| target_id | BIGINT | 目标 ID |
| + 公共列 | | UNIQUE `uk_favorite`(user_id, target_type, target_id) |

**notification** — 站内通知

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 接收用户 |
| type | VARCHAR(20) | system / learning / achievement |
| title | VARCHAR(100) | 标题 |
| content | TEXT | 内容 |
| is_read | TINYINT | 0 未读 / 1 已读 |
| + 公共列 | | KEY `idx_user_read`(user_id, is_read) |

## 4. 各阶段建表清单汇总

| 阶段 | 建表（张数） | 改表 |
|---|---|---|
| 2 能力评估与画像 | user_profile、assessment、assessment_question、assessment_record、user_skill_profile（5） | — |
| 3 知识体系与掌握度 | knowledge_category、knowledge_point、knowledge_relation、course、course_chapter、learning_resource、user_knowledge_mastery（7） | — |
| 4 动态学习路径 | learning_record、study_session、path_adjustment_record（3） | ALTER learning_path(+status,+progress)、ALTER path_node(+knowledge_point_id) |
| 5 智能练习 | problem_knowledge、wrong_question（2） | ALTER problem(+accepted_count,+submit_count) |
| 6 AI 助手升级 | ai_chat_session、ai_chat_message、ai_analysis_record（3） | — |
| 7 学习分析与个人中心 | judge_record、user_favorite、notification（3） | RENAME question_submit→code_submission、ALTER problem(+time_limit_ms,+memory_limit_mb) |
| 8 后台管理 | 无（管理端复用现有表）；可选 operator_log 待定 | — |

> 依赖顺序提示：`knowledge_point` 是阶段 4/5/6/7 多方依赖，阶段 3 建表时字段一次到位；`mastery_level` 的初始值由阶段 2 测评结果写入、阶段 3 起随行为持续重算。

## 5. DDL 落盘约定

- 每阶段实际执行的 DDL 追加到 `db/phase{N}_tables.sql`（含建表 + ALTER + 种子数据）。
- `db/init_db.sql` 保持为初始安装脚本（新建环境一键安装）；后续种子数据脚本需幂等，替换现有 `TRUNCATE TABLE problem` 写法。
- 每张表落库后，在本文件对应表标注 ✅ 并记录执行时间。

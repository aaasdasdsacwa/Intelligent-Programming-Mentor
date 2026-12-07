# 03 数据库完整设计

> 第一阶段设计定稿：28 张表（现有 5 张 + 新建 23 张）。
> 各阶段按第 5 节计划执行 DDL，落盘到 `db/phaseN_*.sql`；已落库的表标注 ✅。
> 进度：阶段 2（能力评估与画像）5 张表 ✅ 已建（2026-09-18，`db/phase2_tables.sql`，含 216 道种子题：Java 72 + Python/C++/Go/JavaScript 各 36）。
> 进度：阶段 3（知识体系与掌握度）7 张表 ✅ 已建（2026-09-18，`db/phase3_tables.sql`，含 30 分类 + 108 知识点 + 96 依赖关系 + 5 课 20 章 22 资源种子，并回填 assessment_question.knowledge_point_id）。
> 进度：阶段 4（动态学习路径）3 张表 ✅ 已建 + 2 张加列 ✅（2026-09-19，`db/phase4_tables.sql`，无种子数据，行为/会话/调整记录均为运行时产生）。
> 进度：阶段 6（AI 学习助手）3 张表 ✅ 已建（2026-09-19，`db/phase6_tables.sql`，无种子数据，会话/消息/分析报告均为运行时产生）。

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

**user_profile（新建，阶段 2）** — 用户学习画像，与 user 1:1 ✅（2026-09-18 已落库）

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

**knowledge_category** — 知识分类，树形 ✅（2026-09-18 已落库，30 条种子：虚拟根 → 5 语言 → 24 主题）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| name | VARCHAR(50) | 分类名（如 Java/数据结构） |
| parent_id | BIGINT | 父分类，0 为根 |
| sort | INT | 排序权重 |
| icon | VARCHAR(50) | 图标名 |
| description | VARCHAR(255) | 描述 |
| + 公共列 | | KEY `idx_parent_id` |

**knowledge_point** — 知识点（全系统掌握度计算的最小单位，字段一次设计到位）✅（2026-09-18 已落库，108 条种子对齐测评题库 knowledge_tag）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| category_id | BIGINT | 所属分类 |
| tag | VARCHAR(100) UNIQUE | 知识点 tag（题库 knowledge_tag 原文，阶段 4/5 映射键） |
| name | VARCHAR(100) | 知识点名（如 CAS） |
| description | TEXT | 详细说明 |
| difficulty | VARCHAR(20) | easy/medium/hard |
| sort | INT | 主题内学习顺序 |
| status | TINYINT | 0 草稿 / 1 启用 |
| + 公共列 | | UNIQUE `uk_tag`(tag)、KEY `idx_category_id` |

> 修订说明：原设计无 `tag` 列。阶段 4 path_node.matched_tag ↔ 知识点、阶段 5 problem.tags ↔ 知识点均以 tag 为映射键，且回填 `assessment_question.knowledge_point_id` 依赖 JOIN，故建表时一次到位补上（UNIQUE 防种子重复）。

**knowledge_relation** — 知识点依赖关系（前置/包含/相关）✅（2026-09-18 已落库，96 条种子：主题内前置链 84 + 跨主题 4 + 相关 8）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| parent_point_id | BIGINT | 前置/父知识点 |
| child_point_id | BIGINT | 后继/子知识点 |
| relation_type | VARCHAR(20) | prerequisite 前置 / contain 包含 / related 相关 |
| + 公共列 | | UNIQUE `uk_relation`(parent_point_id, child_point_id, relation_type) |

### 3.3 【课程资源】3 张（阶段 3）

**course** — 课程 ✅（2026-09-18 已落库，5 门综合课种子覆盖 5 语言：Java 核心基础 / Python 基础入门 / C++ 基础入门 / Go 基础入门 / JavaScript 基础入门）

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

**course_chapter** — 课程章节 ✅（2026-09-18 已落库，20 章 Markdown 讲义种子：每门课 4 章）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| course_id | BIGINT | 所属课程 |
| title | VARCHAR(100) | 章节名 |
| content | MEDIUMTEXT | 章节内容（Markdown） |
| sequence | INT | 章节顺序 |
| resource_id | BIGINT NULL | 关联学习资源（可空） |
| + 公共列 | | KEY `idx_course_id` |

**learning_resource** — 学习资源（视频/文章/PDF/外链）✅（2026-09-18 已落库，22 条外链资源种子；点详情关联章节经 chapter.resource_id → resource.knowledge_point_id 链条推导）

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

**assessment** — 评估试卷（初始测评 / 阶段测评）✅（2026-09-18 已落库，种子 1 条 initial 卷）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| title | VARCHAR(100) | 试卷名 |
| type | VARCHAR(20) | initial 初始 / phase 阶段 |
| total_score | INT | 总分 |
| duration | INT | 限时（分钟） |
| status | TINYINT | 0 未发布 / 1 已发布 / 2 已下线 |
| + 公共列 | | |

**assessment_question** — 测评题库表（阶段 2 修订设计：自带题目内容，不复用 problem 表）✅（2026-09-18 已落库，种子 216 题）

> 修订说明：原设计复用 problem 表题目，但 problem 是编程题、且知识点体系阶段 3 才建，无法支撑"选择/判断/简答"客观题快速自适应测评。故改为内置题库：Java 8 主题×9 题=72，Python/C++/Go/JavaScript 各 4 主题×9 题=36。
> 二次扩展：题库覆盖 5 种语言（java/python/cpp/go/javascript），测评按画像偏好语言出题（Java 32 题/次，其余 16 题/次），目标方向仅存档不影响出题。

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| assessment_id | BIGINT | 所属试卷（阶段 2 固定=1 初始测评卷） |
| type | VARCHAR(20) | choice 选择 / judge 判断 / short_answer 简答 |
| theme | VARCHAR(50) | 主题 tag（java-basics/…/python-basics/…/cpp-basics/…/go-basics/…/js-basics/…） |
| theme_name | VARCHAR(50) | 主题展示名 |
| language | VARCHAR(20) | 题目所属语言：java/python/cpp/go/javascript（默认 java） |
| difficulty | VARCHAR(20) | easy/medium/hard（判断与简答固定 medium） |
| stem | TEXT | 题干 |
| option_a~d | VARCHAR(500) | 选项 A-D（判断/简答为 NULL） |
| correct_answer | VARCHAR(500) | 选择 A-D / 判断 T-F / 简答参考答案要点 |
| reference_keywords | VARCHAR(500) | 简答降级判分关键词（分号分隔，与答案要点一一对应） |
| analysis | TEXT | 答案解析 |
| knowledge_tag | VARCHAR(50) | 知识点 tag（阶段 3 建 knowledge_point 前的过渡字段） |
| knowledge_point_id | BIGINT NULL | 知识点 ID（阶段 3 追加） |
| + 公共列 | | KEY `idx_assessment_id`、KEY `idx_theme_diff`(theme, difficulty, is_deleted) |

**assessment_record** — 测评作答记录（可多次作答，answer_json 渐进追加支持中断恢复）✅（2026-09-18 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| assessment_id | BIGINT | 试卷 |
| user_id | BIGINT | 作答用户 |
| score | INT | 总分（0-100，完成时写入） |
| answer_json | TEXT | 作答明细 JSON（渐进追加，含逐题判分） |
| result_json | TEXT | 各主题得分明细 JSON（阶段 3 掌握度初始值数据源） |
| duration | INT NULL | 用时（秒） |
| status | TINYINT | 0 进行中 / 1 已完成 / 2 已放弃 |
| version | INT | 乐观锁版本号（@Version 防并发提交冲突） |
| start_level | VARCHAR(20) | 起始难度快照 easy/medium/hard |
| language | VARCHAR(20) | 测评语言快照（start 时从画像偏好语言写入，防中途改画像影响已开测评） |
| + 公共列 | | KEY `idx_user_status`(user_id, status)、`idx_assessment_id` |

### 3.5 【能力模型】2 张（阶段 2/3）

**user_knowledge_mastery** — 用户知识点掌握度（阶段 3，系统核心表）✅（2026-09-18 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| knowledge_point_id | BIGINT | 知识点 |
| mastery_level | TINYINT | 掌握度 0-100（测评逐题加权折算，覆盖语义；阶段 5 起行为增量重算：消费 learning_record 对错行为，EMA 渐进式调整并联动路线调整）✅ |
| correct_count | INT | 累计答对次数（测评折算值） |
| wrong_count | INT | 累计答错次数（测评折算值） |
| last_learn_time | DATETIME NULL | 最近学习时间 |
| last_practice_time | DATETIME NULL | 最近练习时间 |
| + 公共列 | | UNIQUE `uk_user_point`(user_id, knowledge_point_id) |

> 初始化链路（已实现）：测评收尾 `finishAssessment` 按 answer_json 逐题 → 题 → knowledge_point_id 折算写入；阶段 3 上线前的老用户由 `GET /mastery/overview` 懒迁移（查最近一次已完成记录推导并持久化）。

**user_skill_profile** — 用户能力画像（阶段 2）✅（2026-09-18 已落库；skills_json/radar_json 定稿 JSON 列，summary 为 TEXT）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT UNIQUE | 1:1 用户 |
| skills_json | JSON | 技能标签与等级数组 |
| radar_json | JSON | 雷达图维度分值（如 Java基础/集合/并发/MySQL/Spring） |
| summary | TEXT | AI 生成的能力评价摘要（失败降级模板文案） |
| + 公共列 | | |

### 3.6 【学习行为】2 张（阶段 4）

**learning_record** — 学习行为明细（掌握度重算与学习分析的数据源）✅（2026-09-19 已落库）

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

> 采集落点（已实现）：节点精讲/课程详情 → learn；判题提交 → code（AC 命中路线节点带知识点）；测评收尾 → assess。采集失败只 log 不阻断业务；阶段 5 增量重算时按时间窗聚合消费。

**study_session** — 学习会话（进入模块到离开的连续学习段）✅（2026-09-19 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| session_type | VARCHAR(20) | roadmap/knowledge/practice/coding/assistant |
| start_time | DATETIME | 开始 |
| end_time | DATETIME NULL | 结束 |
| duration | INT NULL | 时长（秒） |
| + 公共列 | | KEY `idx_user_id` |

> 埋点方式（已实现）：前端进模块页 POST /session/start（新会话自动结算上一未结束会话），退出登录 POST /session/end；同用户同时仅一条 open 会话。

### 3.7 【题库】3 张（阶段 5）

**problem（现有，加列）** ✅（2026-09-19 已落库）：阶段 5 加 `accepted_count`（通过次数）、`submit_count`（提交次数），判题钩子自动增量，落库时从 question_submit 回填历史统计。

**problem_knowledge** — 题目-知识点关联（多对多）✅（2026-09-19 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| problem_id | BIGINT | 题目 |
| knowledge_point_id | BIGINT | 知识点 |
| + 公共列 | | UNIQUE `uk_problem_point`(problem_id, knowledge_point_id) |

> 45 道编程题通过 `problem_knowledge` 关联知识点。用于判题归因、路线节点匹配、知识点详情和路线专项练习中的关联编程题列表。

**wrong_question** — 错题本（阶段 5）✅（2026-09-19 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| question_type | VARCHAR(20) | code 编程题 / objective 客观题（设计稿修订：错题来源有 problem 与 assessment_question 两张题表，problem_id 需跨表引用） |
| problem_id | BIGINT | 错题 id（按 question_type 指向 problem.id 或 assessment_question.id） |
| wrong_count | INT | 错误次数 |
| last_wrong_time | DATETIME | 最近错误时间 |
| mastery_status | TINYINT | 0 未掌握 / 1 已掌握 / 2 已加强 |
| + 公共列 | | UNIQUE `uk_user_q`(user_id, question_type, problem_id) |

> 沉淀链路（已实现）：判题 WA/CE/RE/TLE → 记 code 错（次数+1、置 0），AC → 置 1 已掌握；强化训练答错 → 记 objective 错，答对 → 置 2 已加强；错题再练单题更新状态并触发掌握度重算。

### 3.8 【编程】2 张（阶段 7）✅（2026-09-19 已落库）

**code_submission** — 即现有 `question_submit` 更名，列不变（language/code/status/error_msg/run_time/problem_id/user_id），保留为提交汇总快照。
更名通过 `RENAME TABLE` 完成，数据 100% 保留（落库时 9 条历史提交全部带过来）；脚本按"源表在且目标表不在"判定，可重复执行；回滚只需反向 RENAME。
后端同步更名 `QuestionSubmit`→`CodeSubmission`、`QuestionSubmitMapper`→`CodeSubmissionMapper`。

**problem（现有，加列）** ✅：阶段 7 加 `time_limit_ms INT DEFAULT 5000`、`memory_limit_mb INT DEFAULT 128`。
判题时随 `ExecuteCodeRequest` 下发到沙箱，`DockerSandboxImpl` 不再硬编码 5s/128MB；
内存有 64MB 下限保护——低于此值 C++/Go 的编译器会被 OOM Kill，判题结果会误报成 RE。

**judge_record** — 判题明细（逐测试点）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| submission_id | BIGINT | 关联 code_submission |
| testcase_no | INT | 测试点序号，从 1 开始 |
| testcase_total | INT | 本次判题的测试点总数（设计稿外追加，阶段 8 多测试点留位） |
| input | TEXT | 该测试点输入 |
| expected | TEXT | 期望输出 |
| actual | TEXT | 实际输出 |
| status | INT | 该点评测状态（同提交状态枚举） |
| error_msg | TEXT | 该点报错信息（设计稿外追加，CE/RE 的现场就在这里） |
| time_ms | BIGINT | 该点耗时 |
| memory_kb | BIGINT | 该点内存 |
| + 公共列 | | KEY `idx_submission_id` |

> 阶段 7 的历史记录通常只有公开样例。应用验收修复脚本后，新提交按实际执行的测试点逐条写入明细。
> 表结构已按多测试点设计，阶段 8 扩题库时把 `JudgeServiceImpl` 里那处写入改成循环即可。
> 阶段 7 之前的历史提交没有明细行，前端查不到时静默留空，不视为错误。

### 3.9 【学习路径】3 张（阶段 4）

**learning_path（现有，加列）** ✅（2026-09-19 已落库）：阶段 4 加 `status VARCHAR(20) DEFAULT 'active'`（active/archived）、`progress TINYINT DEFAULT 0`（0-100，节点状态变化后重算）。

**path_node（现有，加列）** ✅（2026-09-19 已落库）：阶段 4 加 `knowledge_point_id BIGINT NULL`（正式挂知识点；`matched_tag` 保留过渡）。绑定方式：AI 生成时从该语言受控知识点清单中选取 pointTag 输出，后端精确匹配 + 五级降级兜底（失败置 NULL 不阻断）。

**path_adjustment_record** — 路线调整记录（动态路径的核心凭证，论文素材）✅（2026-09-19 已落库）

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

> 触发场景（已实现）：① 测评收尾 mastery_change——active 路线中对应知识点掌握度 ≥70 的未完成节点自动标记完成（system 触发，before/after 快照存证）；② 重新生成路线 manual——旧路线归档（user 触发，after 为 []）。快照结构：`{"nodes":[{nodeId,name,sequence,status,pointId}]}`。

### 3.10 【AI】3 张（阶段 6）

**ai_chat_session** — AI 会话（替代 Redis `tutor:chat_history:{userId}` 的落库方案）✅（2026-09-19 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| session_type | VARCHAR(20) | general 通用问答 / tutor 导师模式 / code_review 代码诊断 |
| tutor_mode | VARCHAR(20) NULL | 导师子模式 guide 引导 / explain 讲解 / challenge 挑战 / hint 渐进式提示（阶段 6 追加） |
| title | VARCHAR(100) | 会话标题（取首条提问摘要） |
| problem_id | BIGINT NULL | 关联编程题（渐进式提示会话，阶段 6 追加） |
| knowledge_point_id | BIGINT NULL | 关联知识点（阶段 6 追加） |
| last_active_time | DATETIME | 最近活跃时间，会话列表排序用（阶段 6 追加） |
| + 公共列 | | KEY `idx_user_id`、`idx_user_type`(user_id, session_type, is_deleted)、`idx_user_problem`(user_id, problem_id) |

> 修订说明：原设计仅 4 列。阶段 6 的导师三模式需要会话级的教学策略记忆，渐进式提示需要按 (用户, 题目) 隔离层级，
> 故补 `tutor_mode`/`problem_id`/`knowledge_point_id`；`last_active_time` 用于会话列表排序（`update_time` 会被任何写操作带动，语义不准）。
> 列名用 `tutor_mode` 而非 `mode`，避开 MySQL 关键字歧义（MyBatis-Plus 生成的 SQL 不加反引号）。

**ai_chat_message** — 会话消息 ✅（2026-09-19 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| session_id | BIGINT | 所属会话 |
| role | VARCHAR(20) | user / assistant |
| content | MEDIUMTEXT | 消息内容（Markdown） |
| token_usage | INT NULL | 消耗 token（用于统计） |
| hint_level | TINYINT NULL | 渐进式提示层级 1 方向 / 2 思路 / 3 关键实现（普通对话为 NULL，阶段 6 追加） |
| + 公共列 | | KEY `idx_session_id`、`idx_session_time`(session_id, is_deleted, id) |

> 修订说明：`hint_level` 既是提示层级的持久化载体，也是"该生在这题上已用几级提示"的唯一计数依据
> （`countHints` 按非空条数推进层级），前端无法跳级索要答案。

**ai_analysis_record** — AI 分析产出沉淀（代码诊断等）✅（2026-09-19 已落库）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| target_type | VARCHAR(20) | submission 提交记录 / problem 题目（现场诊断） / report 学习报告（阶段 7 追加） |
| target_id | BIGINT | 目标 ID（按 target_type 指向 code_submission.id、problem.id；report 时复用为 user_id） |
| problem_id | BIGINT NULL | 冗余题目 id，分析历史列表直接显示题名（阶段 6 追加）；report 类型无对应题目，留空 |
| analysis_content | MEDIUMTEXT | 分析内容（Markdown 报告全文） |
| model | VARCHAR(50) | 使用的模型 |
| + 公共列 | | KEY `idx_user_id`、`idx_user_target`(user_id, target_type, target_id) |

> 阶段 7 起学习报告的 AI 总结也存在这张表（`target_type='report'`）。
> 代码分析页的历史列表因此加了 `ne("target_type", "report")` 过滤——否则报告存档会混进代码诊断历史里，且因为没有 problem_id 而显示成无题名的空条目。

### 3.11 【系统】2 张（阶段 7）✅（2026-09-19 已落库）

**user_favorite** — 收藏（题目/课程/资源/知识点）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 用户 |
| target_type | VARCHAR(20) | problem / course / resource / knowledge_point |
| target_id | BIGINT | 目标 ID |
| remark | VARCHAR(255) NULL | 收藏备注（设计稿外追加） |
| + 公共列 | | UNIQUE `uk_favorite`(user_id, target_type, target_id)、KEY `idx_user_id` |

> ⚠️ 唯一键与逻辑删除冲突：实体 `UserFavorite` **刻意不加 `@TableLogic`**。
> 若取消收藏走逻辑删除，软删行仍占着唯一键，用户再次收藏同一目标会撞 Duplicate entry。
> 收藏是可反复开关的轻量数据，取消即物理删除才是正确语义；`is_deleted` 列仅为与其它表结构保持一致而保留。

**notification** — 站内通知

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT | 主键 |
| user_id | BIGINT | 接收用户 |
| type | VARCHAR(20) | system / learning / achievement |
| title | VARCHAR(100) | 标题（入库前按 100 截断） |
| content | TEXT | 内容 |
| link | VARCHAR(255) NULL | 点击跳转的前端路由（设计稿外追加，没有它通知就只能看不能用） |
| is_read | TINYINT | 0 未读 / 1 已读 |
| + 公共列 | | KEY `idx_user_read`(user_id, is_read, is_deleted) |

> 通知生产者接在判题收尾：首次通过某题发 achievement（链接回题目），AC 推进路线节点发 learning（链接回路线图）。
> 两处都在 try/catch 内，推送失败不影响判题结果返回。

### 3.12 判题和强化训练验收修复

- `problem_test_case` 保存编程题的隐藏输入与期望输出，`problem_id + case_order` 唯一。公开样例继续保存在 `problem`，没有隐藏用例的既有题目仍可提交。
- `judge_record.is_hidden` 标记隐藏测试点。学生端仅可读取该点状态和耗时，历史判题使用原有公开明细。
- `strengthen_batch` 按用户存储组题快照、提交答案和首次判分结果。同一题组的提交串行处理，学习记录、掌握度更新与提交结果在同一个事务中保存。

## 4. 各阶段建表清单汇总

| 阶段 | 建表（张数） | 改表 |
|---|---|---|
| 2 能力评估与画像 ✅ | user_profile、assessment、assessment_question、assessment_record、user_skill_profile（5，已落盘 phase2_tables.sql） | — |
| 3 知识体系与掌握度 ✅ | knowledge_category、knowledge_point（+tag）、knowledge_relation、course、course_chapter、learning_resource、user_knowledge_mastery（7，已落盘 phase3_tables.sql） | — |
| 4 动态学习路径 ✅ | learning_record、study_session、path_adjustment_record（3，已落盘 phase4_tables.sql） | ALTER learning_path(+status,+progress)、ALTER path_node(+knowledge_point_id) ✅ |
| 5 智能练习 ✅ | problem_knowledge、wrong_question（2，已落盘 phase5_tables.sql） | ALTER problem(+accepted_count,+submit_count) ✅ |
| 6 AI 助手升级 ✅ | ai_chat_session、ai_chat_message、ai_analysis_record（3，已落盘 phase6_tables.sql） | — |
| 7 学习分析与个人中心 ✅ | judge_record、user_favorite、notification（3，已落盘 phase7_tables.sql） | RENAME question_submit→code_submission ✅、ALTER problem(+time_limit_ms,+memory_limit_mb) ✅ |
| 验收修复 | problem_test_case、strengthen_batch（2，`phase8_judge_and_strengthen.sql`） | judge_record（+is_hidden） |
| 8 后台管理 | 无（管理端复用现有表）；可选 operator_log 待定 | — |

> 依赖顺序提示：`knowledge_point` 是阶段 4/5/6/7 多方依赖，阶段 3 建表时字段一次到位；`mastery_level` 的初始值由阶段 2 测评结果写入、阶段 3 起随行为持续重算。

## 5. DDL 落盘约定

- 每阶段实际执行的 DDL 追加到 `db/phase{N}_tables.sql`（含建表 + ALTER + 种子数据）。
- `db/init_db.sql` 保持为初始安装脚本（新建环境一键安装）；后续种子数据脚本需幂等，替换现有 `TRUNCATE TABLE problem` 写法。
- 每张表落库后，在本文件对应表标注 ✅ 并记录执行时间。

**执行记录**：

| 脚本 | 内容 | 执行时间 |
|---|---|---|
| `db/phase2_tables.sql` | 5 建表 + assessment 种子 1 条 + 题目种子 216 条（Java 72 + 4 语言各 36；固定 id + INSERT IGNORE 幂等 + language 列幂等迁移） | 2026-09-18 ✅ |
| `db/phase3_tables.sql` | 7 建表 + 分类种子 30 + 知识点种子 108（tag 对齐题库）+ 依赖关系 96 + 课程 5/章节 20（Markdown 讲义，5 语言各 4 章）/资源 22 + 回填 assessment_question.knowledge_point_id（按 tag JOIN，幂等） | 2026-09-18 ✅ |
| `db/phase4_tables.sql` | 3 建表（learning_record/study_session/path_adjustment_record）+ 2 幂等 ALTER（learning_path +status/+progress、path_node +knowledge_point_id，DEFAULT 自动回填老数据） | 2026-09-19 ✅ |
| `db/phase5_tables.sql` | 2 建表（problem_knowledge/wrong_question）+ 1 幂等 ALTER（problem +accepted_count/+submit_count）+ problem_knowledge 种子 33 行 + question_submit 统计回填 | 2026-09-19 ✅ |
| `db/phase6_tables.sql` | 3 建表（ai_chat_session/ai_chat_message/ai_analysis_record），无种子数据；上线后 Redis `tutor:chat_history:{userId}` 不再写入，旧键到期自动消失，无需迁移 | 2026-09-19 ✅ |
| `db/phase7_tables.sql` | 1 更名（question_submit→code_submission，幂等判定 + 新装环境直接建表）+ 3 建表（judge_record/user_favorite/notification）+ 2 幂等 ALTER（problem +time_limit_ms/+memory_limit_mb），无种子数据 | 2026-09-19 ✅ |
| `db/expand_coding_problems.sql` | 已有 15 题 tags 对齐路线 matchedTag + 新增 30 道编程题（16-45，五语言）+ problem_knowledge 40 行，题库合计 45 道 | 2026-09-19 ✅ |

> 阶段 5 行为重算约定：learning_record.content 前缀作为对错解析键——practice「答对：/答错：」、code「AC：计对 / WA：/CE：/RE：/TLE：计错」；新增记录类型必须遵守该约定。重算为精确消费模式（调用方传入本次行为记录 id，同一记录只算一次），EMA 渐进调整后联动路线 mastery_change 调整。

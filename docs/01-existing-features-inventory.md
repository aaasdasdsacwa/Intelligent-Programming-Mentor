# 01 现有功能盘点

> 盘点时间：2026-09-18（第一阶段）。
> 目的：明确现有代码的 保留 / 修改 / 新建 / 删除 四分类，避免后续阶段返工。
> **第一阶段约定：不动后端 Java 代码、不动数据库结构**，本表是后续各阶段动工前的必查清单。

## 1. 项目概况

| 项 | 现状 |
|---|---|
| 技术栈 | 后端 Spring Boot 3.2.5 / Java 17 / MyBatis-Plus 3.5.6；前端 Vue 3.5 + Vite + Element Plus + Pinia(已装未启用) + Monaco；MySQL 8 + Redis + Docker 沙箱；DeepSeek（LangChain4j 0.30.0） |
| 部署形态 | 本机 MySQL/Redis/Docker Desktop，无 docker-compose 编排；前端 5173 代理 /api → 后端 8080 |
| 现有闭环 | AI 学习路线生成 → 题库刷题 → Monaco 在线编程 → Docker 判题（5 语言）→ SSE 代码诊断 → AI 多轮问答 |
| 现有表 | 5 张（user / problem / learning_path / path_node / question_submit），预置 3 题 |

> 截至阶段 7，数据库已增至 28 张表（5 + 阶段2 的 5 + 阶段3 的 7 + 阶段4 的 3 + 阶段5 的 2 + 阶段6 的 3 + 阶段7 的 3），
> 其中 `question_submit` 已于阶段 7 更名为 `code_submission`；后端 21 个 Controller，前端 28 页面**占位页清零**。

## 2. 前端页面盘点（tutor-frontend/src/views/）

| 文件 | 现状职责 | 第一阶段去向 | 后续阶段改造方向 |
|---|---|---|---|
| `login/Index.vue` | 登录/注册切换表单，Session 鉴权 | **修改 1 行**：33 行 `router.push('/roadmap')` → `/workspace/home`（隐性 bug，原靠通配 redirect 兜底） | 阶段 2 加"初始能力测评"引导入口 |
| `roadmap/Index.vue` | AI 学习路线大屏：生成路线/节点精讲抽屉/进度状态，localStorage 缓存 `cached_path`/`cached_nodes`/`cached_generate_form` | **保留**，路由 `/workspace/roadmap` 不变 | 阶段 4 升级为动态路线（挂知识点、调整记录） |
| `problems/ProblemList.vue` | 题库分页 + 标题/难度/标签筛选 + 做题入口 | **改挂载点**至 `/workspace/practice/problems`，改 78/86 行硬编码路径 | 阶段 5 加推荐理由/知识点筛选；阶段 6 挂错题数据 |
| `problems/ProblemDetail.vue` | 沉浸式做题台（无布局路由）：Monaco 多语言编辑、提交判题、自拟输入调试、AI 报告 Tab、localStorage 存代码 `code_problem_{id}_{lang}`/`solved_problem_{id}` | **保留**，路由 `/problems/:id` 不变；改 331 行返回路径 | ✅ 阶段 6 完成：新增「渐进式提示」Tab（三级递进、进度点、可重置）、AI 报告改 Markdown 渲染、SSE 改用 `utils/sse.js`；顺手修掉自动存盘里混入的引用标记 `[1]`（每次按键都会抛 TypeError）。✅ 阶段 7 完成：题面加判题参数（时间/内存限制）展示、顶部加收藏开关、评测结果栏显示"耗时 / 限制" |
| `problems/SubmissionHistory.vue` | 个人评测历史分页（学生/管理员数据隔离） | **改挂载点**至 `/workspace/coding/submissions` | ✅ 阶段 7 完成：详情弹窗内折叠展示 `judge_record` 逐测试点明细（输入/期望/实际三栏对照，WA 行标红）；阶段 7 之前的历史提交无明细，静默留空不报错 |
| `assistant/LearningReport.vue`（阶段 7 实现） | 学习报告：6 张统计卡 + 能力雷达（按知识主题）+ 近半年学习热力图 + 近 30 日提交趋势 + 行为分布 + 难度分布 + 知识点强弱项 + AI 学习总结（SSE 流式） | 由占位页转为实现页 | — |
| `profile/Index.vue`（阶段 7 实现） | 个人中心：账号资料内联编辑（昵称/头像）、改密、学习概览（复用报告统计口径）、我的收藏（按类型筛选/跳转/取消）、消息通知（已读/全部已读/删除） | 由占位页转为实现页 | — |
| `home/Index.vue` 等 18 个占位页 | — | **新建**，统一用 `PagePlaceholder` 组件，零后端请求 | ✅ 阶段 7 后全部落地，`PagePlaceholder` 仅留作后续新页脚手架 |

## 3. 前端组件与配置

| 文件 | 现状 | 第一阶段去向 |
|---|---|---|
| `components/MainLayout.vue` | 3 项侧边栏 + header + 改密弹窗 + 退出 + 全局挂载 AiAssistant | **修改**：8 模块分组菜单、activeMenu 改 computed、header 标题改 meta 驱动。✅ 阶段 7：个人中心菜单项加未读通知角标（进页刷新 + 60s 轮询） |
| `components/EChart.vue`（阶段 7 新增） | ECharts 通用壳：按需注册 radar/line/pie/bar/heatmap + calendar/visualMap，封装 init/setOption(notMerge)/resize/dispose | 报告页 5 张图共用一套生命周期，不再每页重写一遍 |
| `components/AiAssistant.vue` | AI 问答悬浮球（调 `/qa/chat`） | **保留**全局挂载。✅ 阶段 6 定案：悬浮球保持"随手一问"的轻量定位（general 会话、Markdown 渲染、可一键新对话），带学情与教学模式的深度辅导走 AI 导师页（tutor 会话），两者共用 `AiChatService` 落库但会话类型隔离 |
| `components/PagePlaceholder.vue` | — | **新建**：占位页统一组件（title/description/phase props） |
| `components/HelloWorld.vue`、`assets/vue.svg`、`assets/vite.svg` | 脚手架遗留，无引用 | **删除**（已 grep 确认仅 HelloWorld 自身引用两个 svg） |
| `router/index.js` | 3 项子路由 + 通配兜底 + 登录守卫 | **重写**为 8 模块路由树，守卫逻辑原样保留 |
| `main.js` / `App.vue` / `style.css` / `vite.config.js` | 正常；注意 **Pinia 已装未启用**（main.js 无 `app.use(pinia)`） | **保留**；Pinia 阶段 2 引入用户状态时再启用 |
| localStorage 现有键 | `cached_generate_form`、`cached_path`、`cached_nodes`、`solved_problem_{id}`、`code_problem_{id}_{lang}` | **全部保留**；新增键统一 `tutor_` 前缀 |

## 4. 后端模块盘点（tutor-backend，第一阶段零改动）

| 模块 | 现状职责 | 未来阶段改造方向 |
|---|---|---|
| `UserController` / `UserService(Impl)` | 注册/登录/注销/改密；Session(`user_login_state`) + 盐值 MD5；登录用户每次从库重查防封禁 | ✅ 阶段 7 加 `POST /user/update/info`（昵称/头像，头像允许置空）；`UserProfileController` 加 `/profile/center` 个人中心聚合；阶段 8 后台用户管理 |
| `PathController` / `LearningPathService(Impl)` | AI 生成路线（JSON 约束 Prompt）、节点详情懒加载落库缓存（`path_node.detail`）、节点状态流转、AC 后按 `matched_tag` 自动推进 | ✅ 阶段 4 完成：挂 `knowledge_point_id`（受控清单注入+降级匹配）、动态调整 + `path_adjustment_record`、`GET /path/my`（修复 pathId=latest 解析）、顺序校验、进度重算、旧路线归档 |
| `ProblemController` / `ProblemService(Impl)` | 分页多条件查询 + VO 脱敏（隐藏测试用例） | ✅ 阶段 5 完成：`problem_knowledge` 关联与统计列（accepted/submit_count） |
| `JudgeController` / `JudgeService(Impl)` / `sandbox/DockerSandboxImpl` | Docker 5 语言判题（128MB/单核/禁网/5s TLE）、输出归一化比对、自拟输入调试 `/judge/run`、AC 联动路线进度 | ✅ 阶段 5 完成：统计列增量、WA/CE/RE/TLE 进错题本（AC 标记已掌握）、problem_knowledge 知识点归因（AC/WA 记带点行为）、掌握度行为重算、路线节点按知识点优先匹配。✅ 阶段 7 完成：判题参数化（时间/内存限制随 `problem` 下发到沙箱，不再硬编码 5s/128MB）、判题明细落 `judge_record`、`GET /judge/detail/{submissionId}` 查明细（本人或管理员）、判题收尾产出站内通知 |
| `WrongBookController` / `WrongBookService(Impl)`（阶段 5 新增） | 错题本：分页筛选（类型/状态）、单题再练（权威判分+状态更新+重算）、标记已掌握、批量移除；recordWrong/markStrengthened 供判题钩子与强化训练复用 | — |
| `StrengthenController` / `StrengthenService(Impl)`（阶段 5 新增） | 强化训练：计划（薄弱点+错题统计）、组卷（薄弱点∪错题知识点，含答案自学反馈）、整组提交（服务端权威判分→行为记录→错题本→掌握度重算→路线联动） | — |
| `QaController` / `QaService(Impl)` | 多轮问答（AI 助手悬浮球入口） | ✅ 阶段 6 完成：上下文由 Redis List 迁至 `ai_chat_session`/`ai_chat_message` 落库，返回体带回 `sessionId` 续接多轮；Redis 不再承担对话存储 |
| `ReviewController` / `ReviewService(Impl)` | SSE 流式代码诊断（`/review/stream`） | ✅ 阶段 6 完成：退化为薄适配层，委托 `AnalysisService` 统一诊断内核，报告同样归档 `ai_analysis_record` |
| `TutorController` / `TutorService(Impl)`（阶段 6 新增） | AI 导师：学情快照（`/tutor/context`，画像+薄弱点+错题）、三模式流式对话（`/tutor/chat/stream`，guide/explain/challenge）、渐进式提示（`/tutor/hint`，层级服务端推进、`hint_level` 落库计数、按 (用户,题目) 隔离）、会话列表与回放 | 阶段 7 学习报告可复用学情快照 |
| `AnalysisController` / `AnalysisService(Impl)`（阶段 6 新增） | 代码分析：流式诊断（`/analysis/stream`，支持按 submissionId 分析历史提交或现场诊断）、分析历史列表与详情。Prompt 注入题面 + 代码 + 判题结果 + 本题历史提交分布 + 错题本记录 + 知识点掌握度 | 阶段 7 判题明细 `judge_record` 上线后可细化到测试点 |
| `AiChatService(Impl)`（阶段 6 新增） | 会话与消息持久化通用层：会话取用/归属校验、上下文装载（最近 20 条入 Prompt）、消息追加（失败只 log 不阻断对话）、会话列表/回放/删除 | — |
| `common/SseUtils`（阶段 6 新增） | SSE token 的 JSON 编码工具，修复 `data:` 行被模型输出换行截断导致 Markdown 塌陷的问题 | 新增流式接口一律复用 |
| `ReportController` / `ReportService(Impl)`（阶段 7 新增） | 学习报告：`/report/overview` 一次返回统计卡/雷达/热力图/趋势/行为分布/难度分布/强弱项；`/report/ai-summary/stream` 基于这份快照流式生成总结，存档 `ai_analysis_record(target_type=report)`。纯读侧聚合，不写业务数据 | 雷达维度取"该用户已测知识点所属的主题分类"，样本量降序取前 8 维 |
| `FavoriteController` / `FavoriteService(Impl)`（阶段 7 新增） | 收藏：toggle/status/list/remove，支持 problem/course/resource/knowledge_point 四类；列表由后端回填 title/subTitle/link，目标已删除时降级为「已失效」且不给跳转 | — |
| `NotificationController` / `NotificationService(Impl)`（阶段 7 新增） | 站内通知：列表/未读数/单条已读/全部已读/删除。生产者接在判题收尾：首次通过某题发 achievement，AC 推进路线节点发 learning，全部 try/catch 不阻断判题 | 阶段 8 后台可作为系统公告下发通道 |
| `UserProfileController` / `AssessmentController`（阶段 2 新增） | 画像读写、自适应测评状态机（按语言出题/中断恢复/乐观锁防护）、简答 AI 判分降级链、能力画像生成 | 阶段 4 起作为个性化推荐与路线调整的数据源 |
| `KnowledgeController` / `KnowledgeService(Impl)`（阶段 3 新增） | 知识树（`/knowledge/tree`，5 语言→24 主题→108 知识点）、知识点详情（依赖关系/资源/关联章节/当前用户掌握度）、`GET /knowledge/point/{id}/problems` 关联编程题（阶段 5） | ✅ 阶段 6 完成：渐进式提示与代码分析经 `problem_knowledge` 定位知识点，并带上该生掌握度进 Prompt |
| `MasteryController` / `MasteryService(Impl)`（阶段 3 新增） | 掌握度总览（`/mastery/overview`，含老用户懒迁移）；测评收尾按题→知识点加权折算 upsert（覆盖语义）；阶段 5 行为增量重算 `recalcByBehavior`（learning_record 精确消费、EMA 渐进、联动路线调整） | ✅ 阶段 7：`user_knowledge_mastery` 成为报告页雷达与强弱项数据源，`learning_record` 成为热力图与行为分布数据源 |
| `CourseController` / `CourseService(Impl)`（阶段 3 新增） | 课程列表/详情（章节 Markdown 原文内嵌，前端 marked 渲染） | 阶段 4 按掌握度推荐课程；阶段 7 学习记录联动 |
| `common/*` | BaseResponse/ResultUtils/ErrorCode/BusinessException/GlobalExceptionHandler | 通用层保留 |
| `config/*` | AiConfig（双模型 Bean）、DockerClientConfig、MybatisPlusConfig | 保留；`config.java` 空壳类阶段 2 顺手删除/重命名 |
| `model/entity|dto|vo`、`mapper/*` | 5 实体 + 5 空 Mapper（MyBatis-Plus） | 随 03 文档表演进同步扩展 |

## 5. 数据库现状（5 表快照，完整演进见 03 文档）

| 表 | 关键字段 | 去向 |
|---|---|---|
| `user` | username/password/nickname/avatar/role(student,admin) | 保留；画像拆至 `user_profile` |
| `problem` | title/description(支持Markdown)/difficulty/tags(逗号串)/input_case/output_case | ✅ 阶段 5 加统计列（accepted_count/submit_count）；✅ 阶段 7 加判题参数列（time_limit_ms 默认 5000 / memory_limit_mb 默认 128） |
| `learning_path` | user_id/name/language/target | 保留；阶段 4 加 status/progress |
| `path_node` | path_id/node_name/node_desc/matched_tag/sequence/status/detail(AI精讲缓存) | 保留；阶段 4 加 knowledge_point_id（matched_tag 过渡） |
| `question_submit` | language/code/status(0-AC/1-WA/2-CE/3-RE/4-TLE)/error_msg/run_time/problem_id/user_id | ✅ 阶段 7 已 RENAME 为 `code_submission`（列不变，语义收敛为"提交汇总快照"，逐测试点明细拆至 `judge_record`）；后端 `QuestionSubmit`/`QuestionSubmitMapper` 同步更名为 `CodeSubmission`/`CodeSubmissionMapper` |

> ⚠️ 注意：`db/init_db.sql` 中 `TRUNCATE TABLE problem` 会在重放脚本时清空题库数据，后续阶段做种子数据时需改为幂等 INSERT。

## 6. 技术债清单（按优先级）

1. **明文 API Key 遗留**：`tutor-frontend/dist/.env` 含明文 DeepSeek Key（已被 gitignore，未入库），建议立即轮换 Key。
2. **login 跳转隐性 bug**：`router.push('/roadmap')` 依赖通配 redirect 兜底 —— 第一阶段已修复。
3. 密码存储为盐值 + MD5（非 BCrypt），建议阶段 2 升级。
4. 零测试代码（`src/test` 为空，starter 已引入未使用）。
5. 无 CORS 配置（依赖前端 dev 代理），独立部署时需补。
6. 无 docker-compose，部署依赖本机环境，可选阶段 8 补齐。
7. 代码卫生：`config.java` 空壳类名不合规、GlobalExceptionHandler 物理路径与包声明不一致、重复 import、中英混排注释/emoji —— 各阶段顺手清理。
8. **Redis 已无业务代码依赖（阶段 6 新增观察）**：`tutor:chat_history` 迁库后，全工程再无 `RedisTemplate` 调用。
   `spring-boot-starter-data-redis` 依赖与 `spring.data.redis` 配置仍在，但 Lettuce 是懒连接，Redis 未启动也不影响应用启动。
   阶段 8 需二选一：要么按 README 承诺补上 AI 调用限流（真正用起来），要么移除依赖与配置并同步改 README 的技术选型与部署说明。
9. **SSE 错误静默（阶段 7 修复）**：后端任何异常都会被 `GlobalExceptionHandler` 转成 HTTP 200 的 JSON `BaseResponse`，
   而前端 `utils/sse.js` 原先只看 `response.ok`，于是解析器一个 token 都取不到却又正常结束，页面永远停在"思考中"且不给任何线索。
   已改为先校验 `content-type` 是否为 `text/event-stream`，非流式响应直接读出 `message` 抛错，三个调用方（AI 导师 / 代码分析 / 做题台诊断）统一展示。
10. **`user_favorite` 刻意不加 `@TableLogic`（阶段 7 新增说明）**：该表有 `(user_id, target_type, target_id)` 唯一键，
    若取消收藏走逻辑删除，软删行会占着唯一键导致再次收藏撞 Duplicate entry。收藏是可反复开关的轻量数据，取消即物理删除才是正确语义，
    `is_deleted` 列仅为与其它表结构保持一致而保留。
11. **单测试点题库（阶段 7 遗留）**：`judge_record` 已按多测试点建表（含 `testcase_no`/`testcase_total`），
    但当前 `problem` 仍是单组 `input_case`/`output_case`，判题时固定写入 1 条明细。阶段 8 扩题库时改 `JudgeServiceImpl` 里那处循环即可。

## 7. 使用约定

- 每个阶段动工前，先查本表确认涉及模块的现状与去向。
- 阶段完成后，将对应行"后续阶段改造方向"勾掉并更新状态。
- 新增文件/表/接口不在本表内的，补录进本表。

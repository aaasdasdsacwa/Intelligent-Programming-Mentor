# 02 最终页面目录与路由定稿

> 第一阶段定稿。8 模块 28 页面（含登录、沉浸式做题台）。后续阶段的页面替换以此为准。

## 1. 页面树总览

| 模块 | 页面 | 路由 | 组件文件（src/views/） | 类型 | 上线阶段 |
|---|---|---|---|---|---|
| — | 登录/注册 | `/login` | `login/Index.vue` | 保留 | 已上线 |
| 学习首页 | 学习首页 | `/workspace/home` | `home/Index.vue` | 已实现 | 阶段 2 ✅ |
| 学习路线 | 学习路线 | `/workspace/roadmap` | `roadmap/Index.vue` | 已实现 | 模板覆盖所选语言的各主题，先修节点排在前。路线卡片直达知识点详情及专项练习。 |
| 能力中心 | 能力画像 | `/workspace/ability/profile` | `ability/AbilityProfile.vue` | 已实现 | 阶段 2 ✅ |
| 能力中心 | 知识点掌握度 | `/workspace/ability/mastery` | `ability/KnowledgeMastery.vue` | 已实现 | 阶段 3 ✅ |
| 能力中心 | 能力评估 | `/workspace/ability/assessment` | `ability/Assessment.vue` | 已实现 | 阶段 2 ✅ |
| 学习中心 | 知识体系 | `/workspace/study/knowledge` | `study/KnowledgeSystem.vue` | 已实现 | 阶段 3 ✅ |
| 学习中心 | 课程中心 | `/workspace/study/courses` | `study/CourseList.vue` | 已实现 | 阶段 3 ✅ |
| 学习中心 | 知识点详情 | `/workspace/study/point/:id` | `study/KnowledgePointDetail.vue` | 已实现·隐藏路由 | 阶段 3 ✅（阶段 5 加关联编程题区块） |
| 智能练习 | 推荐练习 | `/workspace/practice/recommend` | `practice/RecommendPractice.vue` | 已实现 | 阶段 4 ✅ |
| 智能练习 | 题库中心 | `/workspace/practice/problems` | `problems/ProblemList.vue` | 已实现 | 阶段 4 ✅（客观题库：选择/判断/简答 216 题按语言/主题/题型/难度浏览） |
| 智能练习 | 错题本 | `/workspace/practice/wrong` | `practice/WrongBook.vue` | 已实现 | 阶段 5 ✅（编程/客观错题统一沉淀：筛选、再练判分、标记掌握、移除） |
| 智能练习 | 强化训练 | `/workspace/practice/strengthen` | `practice/Strengthen.vue` | 已实现 | 阶段 5 ✅（薄弱点+错题驱动组卷、逐题即时反馈、整组权威判分、掌握度变化展示） |
| 编程实践 | 编程题 | `/workspace/coding/problems` | `coding/CodingProblems.vue` | 已实现 | 阶段 4 ✅（编程题列表，原题库中心内容迁入，支持路线图挑战模式） |
| 编程实践 | 提交记录 | `/workspace/coding/submissions` | `problems/SubmissionHistory.vue` | 保留·改挂载 | 已上线 |
| AI 助手 | AI 导师 | `/workspace/assistant/tutor` | `assistant/AiTutor.vue` | 已实现 | 阶段 6 ✅（学情侧栏 + 引导/讲解/挑战三模式流式对话 + 会话历史） |
| AI 助手 | 代码分析 | `/workspace/assistant/analysis` | `assistant/CodeAnalysis.vue` | 已实现 | 阶段 6 ✅（选提交记录做诊断，报告结合判题结果与历史错误并归档） |
| AI 助手 | 学习报告 | `/workspace/assistant/report` | `assistant/LearningReport.vue` | 已实现 | 阶段 7 ✅（6 张统计卡 + 雷达/热力图/趋势/行为分布/难度分布 + 强弱项 + AI 总结流式） |
| 个人中心 | 个人中心 | `/workspace/profile` | `profile/Index.vue` | 已实现 | 阶段 7 ✅（资料内联编辑 + 改密 + 学习概览 + 我的收藏 + 消息通知，三个 tab 懒加载） |
| —（无布局） | 沉浸式做题台 | `/problems/:id` | `problems/ProblemDetail.vue` | 保留 | 已上线（阶段 6 ✅：新增「渐进式提示」Tab，AI 报告改 Markdown 渲染；阶段 7 ✅：判题参数展示 + 收藏开关） |

## 2. 路由表代码快照（router/index.js 定稿）

```js
import { createRouter, createWebHistory } from 'vue-router'
import axios from 'axios'

const routes = [
    { path: '/login', name: 'Login', component: () => import('../views/login/Index.vue') },

    {
        path: '/workspace',
        component: () => import('../components/MainLayout.vue'),
        redirect: '/workspace/home',
        children: [
            // ── 1. 学习首页 ──
            { path: 'home', name: 'Home', component: () => import('../views/home/Index.vue'),
              meta: { title: '学习首页', activeMenu: '/workspace/home' } },

            // ── 2. 学习路线（保留现有页面，path 不变）──
            { path: 'roadmap', name: 'Roadmap', component: () => import('../views/roadmap/Index.vue'),
              meta: { title: '学习路线', activeMenu: '/workspace/roadmap' } },

            // ── 3. 能力中心 ──
            { path: 'ability/profile', name: 'AbilityProfile', component: () => import('../views/ability/AbilityProfile.vue'),
              meta: { title: '能力画像', activeMenu: '/workspace/ability/profile' } },
            { path: 'ability/mastery', name: 'KnowledgeMastery', component: () => import('../views/ability/KnowledgeMastery.vue'),
              meta: { title: '知识点掌握度', activeMenu: '/workspace/ability/mastery' } },
            { path: 'ability/assessment', name: 'Assessment', component: () => import('../views/ability/Assessment.vue'),
              meta: { title: '能力评估', activeMenu: '/workspace/ability/assessment' } },

            // ── 4. 学习中心 ──
            { path: 'study/knowledge', name: 'KnowledgeSystem', component: () => import('../views/study/KnowledgeSystem.vue'),
              meta: { title: '知识体系', activeMenu: '/workspace/study/knowledge' } },
            { path: 'study/courses', name: 'CourseList', component: () => import('../views/study/CourseList.vue'),
              meta: { title: '课程中心', activeMenu: '/workspace/study/courses' } },
            // 隐藏路由：知识点详情（从知识体系点入，不出现在菜单）
            { path: 'study/point/:id', name: 'KnowledgePointDetail', component: () => import('../views/study/KnowledgePointDetail.vue'),
              meta: { title: '知识点详情', activeMenu: '/workspace/study/knowledge' } },

            // ── 5. 智能练习 ──
            { path: 'practice/recommend', name: 'RecommendPractice', component: () => import('../views/practice/RecommendPractice.vue'),
              meta: { title: '推荐练习', activeMenu: '/workspace/practice/recommend' } },
            { path: 'practice/problems', name: 'ProblemList', component: () => import('../views/problems/ProblemList.vue'),
              meta: { title: '题库中心', activeMenu: '/workspace/practice/problems' } },
            { path: 'practice/wrong', name: 'WrongBook', component: () => import('../views/practice/WrongBook.vue'),
              meta: { title: '错题本', activeMenu: '/workspace/practice/wrong' } },
            { path: 'practice/strengthen', name: 'Strengthen', component: () => import('../views/practice/Strengthen.vue'),
              meta: { title: '强化训练', activeMenu: '/workspace/practice/strengthen' } },

            // ── 6. 编程实践 ──
            { path: 'coding/problems', name: 'CodingProblems', component: () => import('../views/coding/CodingProblems.vue'),
              meta: { title: '编程题', activeMenu: '/workspace/coding/problems' } },
            { path: 'coding/submissions', name: 'SubmissionHistory', component: () => import('../views/problems/SubmissionHistory.vue'),
              meta: { title: '提交记录', activeMenu: '/workspace/coding/submissions' } },

            // ── 7. AI 助手 ──
            { path: 'assistant/tutor', name: 'AiTutor', component: () => import('../views/assistant/AiTutor.vue'),
              meta: { title: 'AI 导师', activeMenu: '/workspace/assistant/tutor' } },
            { path: 'assistant/analysis', name: 'CodeAnalysis', component: () => import('../views/assistant/CodeAnalysis.vue'),
              meta: { title: '代码分析', activeMenu: '/workspace/assistant/analysis' } },
            { path: 'assistant/report', name: 'LearningReport', component: () => import('../views/assistant/LearningReport.vue'),
              meta: { title: '学习报告', activeMenu: '/workspace/assistant/report' } },

            // ── 8. 个人中心 ──
            { path: 'profile', name: 'Profile', component: () => import('../views/profile/Index.vue'),
              meta: { title: '个人中心', activeMenu: '/workspace/profile' } }
        ]
    },

    // 沉浸式做题台：无布局，保持不变
    { path: '/problems/:id', name: 'ProblemDetail', component: () => import('../views/problems/ProblemDetail.vue'),
      meta: { title: '在线评测' } },

    // ── 旧路径兼容 redirect ──
    { path: '/workspace/problems', redirect: '/workspace/practice/problems' },
    { path: '/workspace/submissions', redirect: '/workspace/coding/submissions' },
    // /workspace/roadmap 路径不变，无需 redirect
    { path: '/:pathMatch(.*)*', redirect: '/workspace/home' }
]

const router = createRouter({ history: createWebHistory(), routes })

// 路由守卫：校验登录状态（原样保留）
router.beforeEach(async (to, from, next) => {
    if (to.path === '/login') { next(); return }
    try {
        const res = await axios.get('/api/user/get/login')
        if (res.data.code === 0) { next() } else { next('/login') }
    } catch (err) {
        next('/login')
    }
})

export default router
```

## 3. 旧路径 redirect 映射

| 旧路径 | 新路径 | 原因 |
|---|---|---|
| `/workspace/problems` | `/workspace/practice/problems` | 题库归入智能练习 |
| `/workspace/submissions` | `/workspace/coding/submissions` | 提交记录归入编程实践 |
| `/workspace`、`/`、任意未匹配路径 | `/workspace/home` | 默认落学习首页（原为 roadmap） |
| `/workspace/roadmap`、`/problems/:id` | 不变 | 路径稳定 |

## 4. MainLayout 侧边栏菜单结构（8 模块，含图标）

```text
学习首页      HomeFilled      /workspace/home            （单项）
学习路线      Compass         /workspace/roadmap         （单项）
能力中心      DataAnalysis    （el-sub-menu index="ability"）
  ├─ 能力画像      PieChart       /workspace/ability/profile
  ├─ 知识点掌握度  Histogram      /workspace/ability/mastery
  └─ 能力评估      EditPen        /workspace/ability/assessment
学习中心      Reading         （el-sub-menu index="study"）
  ├─ 知识体系      Files          /workspace/study/knowledge
  └─ 课程中心      Notebook       /workspace/study/courses
智能练习      EditPen         （el-sub-menu index="practice"）
  ├─ 推荐练习      MagicStick     /workspace/practice/recommend
  ├─ 题库中心      Document       /workspace/practice/problems
  ├─ 错题本        CircleClose    /workspace/practice/wrong
  └─ 强化训练      Aim            /workspace/practice/strengthen
编程实践      Monitor         （el-sub-menu index="coding"）
  ├─ 编程题        DocumentCopy   /workspace/coding/problems
  └─ 提交记录      Clock          /workspace/coding/submissions
  （已移除：在线编程 / 项目实战——用户确认不要，2026-09-19）
AI 助手       ChatDotRound    （el-sub-menu index="assistant"）
  ├─ AI 导师       ChatLineRound  /workspace/assistant/tutor
  ├─ 代码分析      DataLine       /workspace/assistant/analysis
  └─ 学习报告      TrendCharts    /workspace/assistant/report
个人中心      User            /workspace/profile          （单项）
```

> 图标全部来自 `@element-plus/icons-vue`（main.js 已整包全局注册，模板直接使用，无需 import）。
> **陷阱**：`el-menu` 开启 `router` 模式后，`el-sub-menu` 的 `index` 必须是非路由字符串（如 `'ability'`），否则点击分组头会触发对不存在路由的导航报错。

## 5. 前端约定

- 每个布局路由带 `meta: { title, activeMenu }`；header 标题取 `route.meta.title`；菜单高亮取 `route.meta.activeMenu || route.path`。
- **SSE 流式接口统一走 `src/utils/sse.js` 的 `streamSse`**（阶段 6 新增）：后端 `SseUtils` 把每个 token 编码成 JSON 字符串字面量，
  前端按行 `JSON.parse` 还原。此前直接取 `data:` 后原文的写法会被换行截断，Markdown 段落与代码块在前端塌陷成一行。
  新增流式接口请复用该模块，不要再各写一份解析器。
- **`streamSse` 会拦下非 SSE 响应**（阶段 7 修复）：后端异常被 `GlobalExceptionHandler` 转成 HTTP 200 的 JSON，
  因此仅判断 `response.ok` 不足以发现失败。现在先校验 `content-type` 含 `text/event-stream`，否则读出 `BaseResponse.message` 抛 `Error`，
  调用方在 `catch` 里把 `err.message` 直接展示给用户 —— 不要吞掉它换成固定文案，那正是当初排查困难的原因。
- **Markdown 渲染统一用 `marked`**：亮色面板用 `.markdown-body`，做题台暗色终端用 `.markdown-dark`。
- **ECharts 统一走 `components/EChart.vue`**（阶段 7 新增）：传 `option` 与 `height` 即可，
  组件内部按需注册 radar/line/pie/bar/heatmap + calendar/visualMap 并托管 init/resize/dispose；
  `setOption` 用 `notMerge`，维度数量变化时旧 series 不会残留。数据不足以成图时由页面侧给 `el-empty` 空态，不要画空轴。
- **占位页规范**：统一使用 `components/PagePlaceholder.vue`（props: title / description / phase）；零后端请求（避免 404 报错）；组件 name 与路由 name 一致（为后续 keep-alive 按名控制做准备）。
  阶段 7 起 28 个页面已全部落地，`PagePlaceholder` 仅作为后续新页的脚手架保留。
- **keep-alive 现状**：`<keep-alive><component :is="Component" :key="$route.fullPath" /></keep-alive>`，按路径缓存。参数路由（如 `study/point/:id`）每个 id 各存一份缓存，阶段 3 正式实现时评估 `include` 名单。
- 新增 localStorage 键统一 `tutor_` 前缀；现有键（`cached_path` 等）不动。

## 6. 后续阶段页面替换指引

占位页替换为正式页时的标准动作：
1. 删除 `PagePlaceholder` 引用，实现正式页面；
2. 若页面涉及菜单/路由变更，同步更新本文档第 1、2、4 节；
3. 新后端接口在 01 盘点文档对应模块行标注状态；
4. 完成验证后勾选 docs/README.md 路线图中对应阶段。

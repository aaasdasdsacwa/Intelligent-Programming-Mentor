import { createRouter, createWebHistory } from 'vue-router'
import axios from 'axios'

// 路由表定义（8 模块结构，定稿见 docs/02-page-tree-and-routes.md）
const routes = [
    {
        path: '/login',
        name: 'Login',
        component: () => import('../views/login/Index.vue')
    },
    {
        // 需要主导航栏的页面都放在 /workspace 这个父路由下
        path: '/workspace',
        component: () => import('../components/MainLayout.vue'),
        redirect: '/workspace/home',
        children: [
            // ── 1. 学习首页 ──
            {
                path: 'home',
                name: 'Home',
                component: () => import('../views/home/Index.vue'),
                meta: { title: '学习首页', activeMenu: '/workspace/home' }
            },
            // ── 2. 学习路线（保留现有页面，path 不变）──
            {
                path: 'roadmap',
                name: 'Roadmap',
                component: () => import('../views/roadmap/Index.vue'),
                meta: { title: '学习路线', activeMenu: '/workspace/roadmap' }
            },
            // ── 3. 能力中心 ──
            {
                path: 'ability/profile',
                name: 'AbilityProfile',
                component: () => import('../views/ability/AbilityProfile.vue'),
                meta: { title: '能力画像', activeMenu: '/workspace/ability/profile' }
            },
            {
                path: 'ability/mastery',
                name: 'KnowledgeMastery',
                component: () => import('../views/ability/KnowledgeMastery.vue'),
                meta: { title: '知识点掌握度', activeMenu: '/workspace/ability/mastery' }
            },
            {
                path: 'ability/assessment',
                name: 'Assessment',
                component: () => import('../views/ability/Assessment.vue'),
                meta: { title: '能力评估', activeMenu: '/workspace/ability/assessment' }
            },
            // ── 4. 学习中心 ──
            {
                path: 'study/knowledge',
                name: 'KnowledgeSystem',
                component: () => import('../views/study/KnowledgeSystem.vue'),
                meta: { title: '知识体系', activeMenu: '/workspace/study/knowledge' }
            },
            {
                path: 'study/courses',
                name: 'CourseList',
                component: () => import('../views/study/CourseList.vue'),
                meta: { title: '课程中心', activeMenu: '/workspace/study/courses' }
            },
            // 隐藏路由：知识点详情（从知识体系点入，不出现在菜单）
            {
                path: 'study/point/:id',
                name: 'KnowledgePointDetail',
                component: () => import('../views/study/KnowledgePointDetail.vue'),
                meta: { title: '知识点详情', activeMenu: '/workspace/study/knowledge' }
            },
            // ── 5. 智能练习 ──
            {
                path: 'practice/recommend',
                name: 'RecommendPractice',
                component: () => import('../views/practice/RecommendPractice.vue'),
                meta: { title: '推荐练习', activeMenu: '/workspace/practice/recommend' }
            },
            {
                path: 'practice/problems',
                name: 'ProblemList',
                component: () => import('../views/problems/ProblemList.vue'),
                meta: { title: '题库中心', activeMenu: '/workspace/practice/problems' }
            },
            {
                path: 'practice/wrong',
                name: 'WrongBook',
                component: () => import('../views/practice/WrongBook.vue'),
                meta: { title: '错题本', activeMenu: '/workspace/practice/wrong' }
            },
            {
                path: 'practice/strengthen',
                name: 'Strengthen',
                component: () => import('../views/practice/Strengthen.vue'),
                meta: { title: '强化训练', activeMenu: '/workspace/practice/strengthen' }
            },
            // ── 6. 编程实践 ──
            {
                path: 'coding/problems',
                name: 'CodingProblems',
                component: () => import('../views/coding/CodingProblems.vue'),
                meta: { title: '编程题', activeMenu: '/workspace/coding/problems' }
            },
            {
                path: 'coding/editor',
                name: 'OnlineEditor',
                component: () => import('../views/coding/OnlineEditor.vue'),
                meta: { title: '在线编程', activeMenu: '/workspace/coding/editor' }
            },
            {
                path: 'coding/submissions',
                name: 'SubmissionHistory',
                component: () => import('../views/problems/SubmissionHistory.vue'),
                meta: { title: '提交记录', activeMenu: '/workspace/coding/submissions' }
            },
            {
                path: 'coding/projects',
                name: 'Projects',
                component: () => import('../views/coding/Projects.vue'),
                meta: { title: '项目实战', activeMenu: '/workspace/coding/projects' }
            },
            // ── 7. AI 助手 ──
            {
                path: 'assistant/tutor',
                name: 'AiTutor',
                component: () => import('../views/assistant/AiTutor.vue'),
                meta: { title: 'AI 导师', activeMenu: '/workspace/assistant/tutor' }
            },
            {
                path: 'assistant/analysis',
                name: 'CodeAnalysis',
                component: () => import('../views/assistant/CodeAnalysis.vue'),
                meta: { title: '代码分析', activeMenu: '/workspace/assistant/analysis' }
            },
            {
                path: 'assistant/report',
                name: 'LearningReport',
                component: () => import('../views/assistant/LearningReport.vue'),
                meta: { title: '学习报告', activeMenu: '/workspace/assistant/report' }
            },
            // ── 8. 个人中心 ──
            {
                path: 'profile',
                name: 'Profile',
                component: () => import('../views/profile/Index.vue'),
                meta: { title: '个人中心', activeMenu: '/workspace/profile' }
            }
        ]
    },
    {
        // 做题工作台需要沉浸式满屏，因此独立出来，不使用 MainLayout
        path: '/problems/:id',
        name: 'ProblemDetail',
        component: () => import('../views/problems/ProblemDetail.vue'),
        meta: { title: '在线评测' }
    },
    // ── 旧路径兼容 redirect ──
    {
        path: '/workspace/problems',
        redirect: '/workspace/practice/problems'
    },
    {
        path: '/workspace/submissions',
        redirect: '/workspace/coding/submissions'
    },
    {
        // 默认重定向到学习首页
        path: '/:pathMatch(.*)*',
        redirect: '/workspace/home'
    }
]

const router = createRouter({
    history: createWebHistory(),
    routes
})

// 简易路由守卫：校验登录状态
router.beforeEach(async (to, from, next) => {
    if (to.path === '/login') {
        next()
        return
    }
    try {
        const res = await axios.get('/api/user/get/login')
        if (res.data.code === 0) {
            next()
        } else {
            next('/login')
        }
    } catch (err) {
        next('/login')
    }
})

export default router

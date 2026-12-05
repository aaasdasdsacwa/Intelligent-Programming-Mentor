<script setup>
import { ref, onMounted, onBeforeUnmount, computed, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { User, SwitchButton, Cpu } from '@element-plus/icons-vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import AiAssistant from './AiAssistant.vue' // 引入 AI 问答组件

const router = useRouter()
const route = useRoute()
const currentUser = ref(null)

// 动态绑定高亮：参数路由/隐藏路由通过 meta.activeMenu 正确高亮
const activeMenu = computed(() => route.meta.activeMenu || route.path)

const fetchUser = async () => {
  try {
    const res = await axios.get('/api/user/get/login')
    if (res.data.code === 0) {
      currentUser.value = res.data.data
    } else {
      router.push('/login')
    }
  } catch (err) {
    router.push('/login')
  }
}

// 退出登录
const handleLogout = async () => {
  // 结算学习会话（fire-and-forget，失败静默）
  axios.post('/api/session/end').catch(() => {})
  try {
    const res = await axios.post('/api/user/logout')
    if (res.data.code === 0) {
      ElMessage.success('已安全退出登录')
      localStorage.removeItem('cached_path')
      localStorage.removeItem('cached_nodes')
      router.push('/login')
    }
  } catch (err) {
    router.push('/login')
  }
}

// 阶段7：站内通知未读角标
const unreadCount = ref(0)
let unreadTimer = null

const fetchUnread = async () => {
  try {
    const res = await axios.get('/api/notification/unread/count')
    if (res.data.code === 0) unreadCount.value = res.data.data || 0
  } catch (err) {
    // 角标查询失败不打扰用户
  }
}

// 从个人中心离开时通常已经读过通知了，切页时顺手同步一次角标
watch(() => route.path, fetchUnread)

onMounted(() => {
  fetchUser()
  fetchUnread()
  unreadTimer = setInterval(fetchUnread, 60000)
})

onBeforeUnmount(() => {
  if (unreadTimer) clearInterval(unreadTimer)
})
</script>

<template>
  <el-container class="global-layout-container">
    <!-- 左侧高科技导航边栏 -->
    <el-aside width="240px" class="layout-sidebar">
      <div class="sidebar-brand-logo">
        <el-icon class="logo-icon"><Cpu /></el-icon>
        <span class="logo-text">智能编程导师</span>
      </div>

      <el-menu
          :default-active="activeMenu"
          class="sidebar-menu"
          background-color="#0f172a"
          text-color="#94a3b8"
          active-text-color="#3b82f6"
          unique-opened
          router
      >
        <el-menu-item index="/workspace/home">
          <el-icon><HomeFilled /></el-icon>
          <span>学习首页</span>
        </el-menu-item>

        <el-menu-item index="/workspace/roadmap">
          <el-icon><Compass /></el-icon>
          <span>学习路线</span>
        </el-menu-item>

        <!-- 注意：el-sub-menu 的 index 必须是非路由字符串，否则 router 模式点击分组头会触发导航 -->
        <el-sub-menu index="ability">
          <template #title>
            <el-icon><DataAnalysis /></el-icon>
            <span>能力中心</span>
          </template>
          <el-menu-item index="/workspace/ability/profile">
            <el-icon><PieChart /></el-icon>
            <span>能力画像</span>
          </el-menu-item>
          <el-menu-item index="/workspace/ability/mastery">
            <el-icon><Histogram /></el-icon>
            <span>知识点掌握度</span>
          </el-menu-item>
          <el-menu-item index="/workspace/ability/assessment">
            <el-icon><EditPen /></el-icon>
            <span>能力评估</span>
          </el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="study">
          <template #title>
            <el-icon><Reading /></el-icon>
            <span>学习中心</span>
          </template>
          <el-menu-item index="/workspace/study/knowledge">
            <el-icon><Files /></el-icon>
            <span>知识体系</span>
          </el-menu-item>
          <el-menu-item index="/workspace/study/courses">
            <el-icon><Notebook /></el-icon>
            <span>课程中心</span>
          </el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="practice">
          <template #title>
            <el-icon><EditPen /></el-icon>
            <span>智能练习</span>
          </template>
          <el-menu-item index="/workspace/practice/recommend">
            <el-icon><MagicStick /></el-icon>
            <span>推荐练习</span>
          </el-menu-item>
          <el-menu-item index="/workspace/practice/problems">
            <el-icon><Document /></el-icon>
            <span>题库中心</span>
          </el-menu-item>
          <el-menu-item index="/workspace/practice/wrong">
            <el-icon><CircleClose /></el-icon>
            <span>错题本</span>
          </el-menu-item>
          <el-menu-item index="/workspace/practice/strengthen">
            <el-icon><Aim /></el-icon>
            <span>强化训练</span>
          </el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="coding">
          <template #title>
            <el-icon><Monitor /></el-icon>
            <span>编程实践</span>
          </template>
          <el-menu-item index="/workspace/coding/problems">
            <el-icon><DocumentCopy /></el-icon>
            <span>编程题</span>
          </el-menu-item>
          <el-menu-item index="/workspace/coding/submissions">
            <el-icon><Clock /></el-icon>
            <span>提交记录</span>
          </el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="assistant">
          <template #title>
            <el-icon><ChatDotRound /></el-icon>
            <span>AI 助手</span>
          </template>
          <el-menu-item index="/workspace/assistant/tutor">
            <el-icon><ChatLineRound /></el-icon>
            <span>AI 导师</span>
          </el-menu-item>
          <el-menu-item index="/workspace/assistant/analysis">
            <el-icon><DataLine /></el-icon>
            <span>代码分析</span>
          </el-menu-item>
          <el-menu-item index="/workspace/assistant/report">
            <el-icon><TrendCharts /></el-icon>
            <span>学习报告</span>
          </el-menu-item>
        </el-sub-menu>

        <el-menu-item index="/workspace/profile">
          <el-icon><User /></el-icon>
          <span>个人中心</span>
          <el-badge
              v-if="unreadCount > 0"
              :value="unreadCount"
              :max="99"
              class="menu-badge" />
        </el-menu-item>
      </el-menu>
    </el-aside>

    <!-- 右侧内容与顶部信息栏 -->
    <el-container class="layout-main-section">
      <!-- 顶部 Header 用户状态栏 -->
      <el-header class="layout-header">
        <div class="header-left-title">
          <span>{{ route.meta.title || '智能编程导师' }}</span>
        </div>

        <div class="header-right-user" v-if="currentUser">
          <!-- 用户名 -->
          <div class="user-info-chip">
            <el-icon class="user-icon"><User /></el-icon>
            <span class="nickname">{{ currentUser.nickname || currentUser.username }}</span>
          </div>

          <el-divider direction="vertical" />

          <!-- 退出登录 -->
          <el-button
              type="danger"
              link
              :icon="SwitchButton"
              class="logout-link-btn"
              @click="handleLogout"
          >
            退出
          </el-button>
        </div>
      </el-header>

      <!-- 子路由渲染区（开启 keep-alive 页面状态驻存） -->
      <el-main class="layout-content-viewer">
        <router-view v-slot="{ Component }">
          <keep-alive>
            <component :is="Component" :key="$route.fullPath" />
          </keep-alive>
        </router-view>
      </el-main>
    </el-container>

    <!-- 全局挂载：AI 编程答疑助手悬浮窗 -->
    <AiAssistant />
  </el-container>
</template>

<style scoped>
.global-layout-container {
  height: 100vh;
  width: 100vw;
  overflow: hidden;
  background-color: #f8fafc;
}

/* 侧边栏样式 */
.layout-sidebar {
  background-color: #0f172a;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #1e293b;
}

.sidebar-brand-logo {
  height: 64px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 24px;
  border-bottom: 1px solid #1e293b;
}

.logo-icon {
  font-size: 22px;
  color: #3b82f6;
}

.logo-text {
  font-weight: bold;
  font-size: 16px;
  color: #fff;
  letter-spacing: 0.5px;
}

.sidebar-menu {
  border-right: none;
  padding-top: 10px;
  flex: 1;
  overflow-y: auto;
}

/* 未读角标：菜单项内靠右贴边，避免把文字挤开 */
.menu-badge {
  margin-left: auto;
  margin-right: 6px;
}

:deep(.el-menu-item.is-active) {
  background-color: #1e293b !important;
  border-left: 4px solid #3b82f6;
  font-weight: bold;
}

.layout-main-section {
  display: flex;
  flex-direction: column;
}

.layout-header {
  height: 64px;
  background-color: #fff;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 24px;
}

.header-left-title {
  font-size: 16px;
  font-weight: bold;
  color: #0f172a;
}

.header-right-user {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user-info-chip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  color: #475569;
}

.user-icon {
  color: #64748b;
}

.nickname {
  font-weight: 500;
}

.logout-link-btn {
  font-size: 13.5px;
}

.layout-content-viewer {
  flex: 1;
  overflow-y: auto;
  padding: 0;
}
</style>
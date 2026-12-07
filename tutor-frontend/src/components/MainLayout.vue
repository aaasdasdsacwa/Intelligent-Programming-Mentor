<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Aim, ChatDotRound, Compass, DataAnalysis, HomeFilled, Menu as MenuIcon,
  Monitor, Reading, SwitchButton, User
} from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import axios from 'axios'
import AiAssistant from './AiAssistant.vue'

const router = useRouter()
const route = useRoute()
const currentUser = ref(null)
const unreadCount = ref(0)
const navOpen = ref(false)
const menu = ref(null)
const content = ref(null)
let unreadTimer

const links = [
  { path: '/workspace/home', label: '学习首页', icon: HomeFilled },
  { path: '/workspace/roadmap', label: '学习路线', icon: Compass }
]

const groups = [
  { key: 'ability', label: '能力中心', icon: DataAnalysis, pages: [
    ['profile', '能力画像'], ['mastery', '知识点掌握度'], ['assessment', '能力评估'], ['settings', '学习设置']
  ] },
  { key: 'study', label: '学习中心', icon: Reading, pages: [
    ['knowledge', '知识体系'], ['courses', '课程中心']
  ] },
  { key: 'practice', label: '智能练习', icon: Aim, pages: [
    ['recommend', '推荐练习'], ['problems', '题库中心'], ['wrong', '错题本'], ['strengthen', '强化训练']
  ] },
  { key: 'coding', label: '编程实践', icon: Monitor, pages: [
    ['problems', '编程题'], ['submissions', '提交记录']
  ] },
  { key: 'assistant', label: 'AI 助手', icon: ChatDotRound, pages: [
    ['tutor', 'AI 导师'], ['analysis', '代码分析'], ['report', '学习报告']
  ] }
]

const activeMenu = computed(() => route.meta.activeMenu || route.path)
const activeGroup = computed(() => groups.find(group => activeMenu.value.startsWith('/workspace/' + group.key + '/'))?.key)
const userName = computed(() => currentUser.value?.nickname || currentUser.value?.username || '')
const pageTitle = computed(() => route.meta.title || '学习工作台')

async function fetchUser() {
  try {
    const res = await axios.get('/api/user/get/login')
    if (res.data.code === 0) currentUser.value = res.data.data
    else router.push('/login')
  } catch {
    router.push('/login')
  }
}

async function fetchUnread() {
  try {
    const res = await axios.get('/api/notification/unread/count')
    if (res.data.code === 0) unreadCount.value = res.data.data || 0
  } catch {
    // 通知刷新失败不阻断页面。
  }
}

async function handleLogout() {
  axios.post('/api/session/end').catch(() => {})
  try {
    const res = await axios.post('/api/user/logout')
    if (res.data.code === 0) {
      ElMessage.success('已退出登录')
      localStorage.removeItem('cached_path')
      localStorage.removeItem('cached_nodes')
      router.push('/login')
    }
  } catch {
    router.push('/login')
  }
}

watch(() => route.fullPath, async () => {
  navOpen.value = false
  fetchUnread()
  await nextTick()
  if (content.value) content.value.scrollTop = 0
  if (activeGroup.value) menu.value?.open(activeGroup.value)
})

onMounted(() => {
  fetchUser()
  fetchUnread()
  unreadTimer = setInterval(fetchUnread, 60_000)
})

onBeforeUnmount(() => clearInterval(unreadTimer))
</script>

<template>
  <div class="workspace-shell" @keydown.esc="navOpen = false">
    <button v-if="navOpen" class="nav-backdrop" type="button" aria-label="关闭导航" @click="navOpen = false"></button>
    <aside id="workspace-navigation" class="workspace-sidebar" :class="{ 'workspace-sidebar--open': navOpen }">
      <RouterLink to="/workspace/home" class="workspace-brand" @click="navOpen = false">
        <span class="brand-mark" aria-hidden="true">&lt;/&gt;</span>
        <span class="brand-copy">
          <strong>智能编程导师</strong>
          <small>学习工作台</small>
        </span>
      </RouterLink>

      <nav aria-label="工作台导航" class="sidebar-nav">
        <el-menu ref="menu" class="sidebar-menu" :default-active="activeMenu"
                 :default-openeds="activeGroup ? [activeGroup] : []" unique-opened router
                 @select="navOpen = false">
          <el-menu-item v-for="item in links" :key="item.path" :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <span>{{ item.label }}</span>
          </el-menu-item>

          <el-sub-menu v-for="group in groups" :key="group.key" :index="group.key">
            <template #title>
              <el-icon><component :is="group.icon" /></el-icon>
              <span>{{ group.label }}</span>
            </template>
            <el-menu-item v-for="[path, label] in group.pages" :key="path"
                          :index="'/workspace/' + group.key + '/' + path">
              {{ label }}
            </el-menu-item>
          </el-sub-menu>

          <el-menu-item index="/workspace/profile">
            <el-icon><User /></el-icon>
            <span>个人中心</span>
            <el-badge v-if="unreadCount > 0" :value="unreadCount" :max="99" class="menu-badge" />
          </el-menu-item>
        </el-menu>
      </nav>
    </aside>

    <div class="workspace-main">
      <header class="workspace-header">
        <div class="header-heading">
          <button type="button" class="nav-toggle" aria-label="打开导航"
                  :aria-expanded="navOpen" aria-controls="workspace-navigation" @click="navOpen = !navOpen">
            <el-icon><MenuIcon /></el-icon>
          </button>
          <h1>{{ pageTitle }}</h1>
        </div>

        <div v-if="currentUser" class="header-actions">
          <RouterLink to="/workspace/profile" class="account-link" aria-label="个人中心">
            <el-avatar :size="32" :src="currentUser.avatar || undefined" class="account-avatar">
              {{ userName.slice(0, 1) || '学' }}
            </el-avatar>
            <span class="account-name" :title="userName">{{ userName }}</span>
          </RouterLink>
          <button type="button" class="logout-button" @click="handleLogout">
            <el-icon><SwitchButton /></el-icon>
            <span>退出</span>
          </button>
        </div>
      </header>

      <main ref="content" class="layout-content-viewer">
        <div class="workspace-view">
          <router-view v-slot="{ Component }">
            <keep-alive>
              <component :is="Component" :key="route.fullPath" />
            </keep-alive>
          </router-view>
        </div>
      </main>
    </div>

    <AiAssistant />
  </div>
</template>

<style scoped>
.workspace-shell {
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
  background: var(--tutor-paper);
}

.workspace-sidebar {
  display: flex;
  flex-direction: column;
  min-height: 0;
  border-right: 1px solid var(--tutor-border);
  background: var(--tutor-surface);
}

.workspace-brand {
  display: flex;
  align-items: center;
  gap: 11px;
  margin: 0 12px;
  min-height: 76px;
  padding: 0 11px;
  color: var(--tutor-ink);
  text-decoration: none;
}

.brand-mark {
  display: grid;
  place-items: center;
  flex: 0 0 39px;
  height: 39px;
  border-radius: 11px;
  background: var(--tutor-navy);
  color: #ffffff;
  font: 700 13px var(--tutor-mono);
}

.brand-copy { display: grid; gap: 2px; }
.brand-copy strong { font-size: 15px; white-space: nowrap; }
.brand-copy small { color: var(--tutor-muted); font-size: 11px; }

.sidebar-nav {
  min-height: 0;
  overflow-y: auto;
  padding: 8px 12px 24px;
  scrollbar-width: thin;
}

.sidebar-menu {
  --el-menu-bg-color: transparent;
  --el-menu-hover-bg-color: #f1f5fb;
  --el-menu-text-color: var(--tutor-muted);
  --el-menu-active-color: var(--tutor-primary);
  --el-menu-item-height: 44px;
  --el-menu-sub-item-height: 38px;
  --el-menu-base-level-padding: 12px;
  --el-menu-level-padding: 19px;
  border-right: 0;
}

.sidebar-menu :deep(.el-menu-item),
.sidebar-menu :deep(.el-sub-menu__title) {
  gap: 4px;
  border-radius: 8px;
  margin-block: 2px;
}

.sidebar-menu :deep(.el-menu-item.is-active) {
  background: var(--tutor-primary-soft);
  font-weight: 700;
}

.sidebar-menu :deep(.el-sub-menu.is-active > .el-sub-menu__title) {
  color: var(--tutor-primary);
}

.menu-badge { margin-left: auto; }

.workspace-main {
  min-width: 0;
  min-height: 0;
  display: grid;
  grid-template-rows: var(--tutor-header-height) minmax(0, 1fr);
}

.workspace-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-inline: var(--tutor-page-pad);
  background: var(--tutor-surface);
  border-bottom: 1px solid var(--tutor-border);
}

.header-heading, .header-actions, .account-link, .logout-button {
  display: flex;
  align-items: center;
  min-width: 0;
}

.header-heading { gap: 12px; }
.header-heading h1 { margin: 0; font-size: 17px; font-weight: 700; white-space: nowrap; }
.header-actions { gap: 14px; }

.account-link {
  gap: 8px;
  color: var(--tutor-ink);
  text-decoration: none;
  font-size: 13px;
  border-radius: 6px;
}

.account-avatar {
  flex: 0 0 auto;
  background: var(--tutor-primary-soft);
  color: var(--tutor-primary);
  font-weight: 700;
}

.account-name { max-width: 15ch; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.logout-button, .nav-toggle {
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--tutor-muted);
  cursor: pointer;
}

.logout-button { gap: 6px; padding: 8px 9px; white-space: nowrap; font-size: 13px; }
.logout-button:hover, .nav-toggle:hover { background: var(--tutor-primary-soft); color: var(--tutor-primary); }
.logout-button .el-icon { font-size: 16px; }

.nav-toggle { display: none; width: 38px; height: 38px; place-items: center; font-size: 20px; }
.nav-backdrop { display: none; }
.layout-content-viewer { min-width: 0; overflow: auto; overscroll-behavior: contain; }
.workspace-view { max-width: 1600px; min-height: 100%; margin: 0 auto; }

@media (max-width: 820px) {
  .workspace-shell { grid-template-columns: minmax(0, 1fr); }
  .workspace-sidebar {
    display: none;
    position: fixed;
    inset: 0 auto 0 0;
    width: min(260px, calc(100vw - 56px));
    z-index: 1600;
  }
  .workspace-sidebar--open { display: flex; }
  .nav-toggle { display: grid; }
  .nav-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 1599;
    border: 0;
    background: rgb(16 38 64 / 46%);
  }
}

@media (max-width: 480px) {
  .header-heading h1 { font-size: 16px; }
  .header-actions { gap: 6px; }
  .account-name { display: none; }
  .workspace-header { gap: 4px; }
}
</style>

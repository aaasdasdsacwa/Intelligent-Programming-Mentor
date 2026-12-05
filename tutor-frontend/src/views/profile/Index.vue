<script setup>
import { ref, computed, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  User, Star, Bell, Edit, Delete, Check, Refresh, Lock, Link
} from '@element-plus/icons-vue'

defineOptions({ name: 'Profile' })

const router = useRouter()

const LEVEL_TEXT = { beginner: '入门', intermediate: '进阶', advanced: '熟练' }

const FAVORITE_TABS = [
  { key: '', label: '全部' },
  { key: 'problem', label: '编程题' },
  { key: 'course', label: '课程' },
  { key: 'knowledge_point', label: '知识点' },
  { key: 'resource', label: '资源' }
]

const NOTIFICATION_TYPE = {
  system: { text: '系统', type: 'info' },
  learning: { text: '学习', type: 'primary' },
  achievement: { text: '成就', type: 'warning' }
}

const loading = ref(true)
const center = ref(null)
const activeTab = ref('overview')

// 资料编辑
const editing = ref(false)
const infoForm = ref({ nickname: '', avatar: '' })
const infoSaving = ref(false)

// 收藏
const favoriteType = ref('')
const favorites = ref([])
const favoriteLoading = ref(false)

// 通知
const notifications = ref([])
const notificationLoading = ref(false)

// 修改密码
const passwordVisible = ref(false)
const passwordSaving = ref(false)
const passwordFormRef = ref(null)
const passwordForm = ref({ oldPassword: '', newPassword: '', confirmPassword: '' })
const passwordRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请设置新密码', trigger: 'blur' },
    { min: 6, message: '新密码不能少于 6 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码确认', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== passwordForm.value.newPassword) callback(new Error('两次输入的新密码不一致！'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

const user = computed(() => center.value?.user || {})
const profile = computed(() => center.value?.profile || null)
const stats = computed(() => center.value?.stats || {})

const overviewItems = computed(() => [
  { label: '学习天数', value: `${stats.value.studyDays || 0} 天` },
  { label: '当前连续', value: `${stats.value.currentStreak || 0} 天` },
  { label: '累计时长', value: `${stats.value.totalDurationMin || 0} 分钟` },
  { label: '代码提交', value: `${stats.value.submitCount || 0} 次` },
  { label: '通过率', value: `${stats.value.acceptRate || 0}%` },
  { label: '解出题目', value: `${stats.value.solvedProblemCount || 0} 道` },
  { label: '平均掌握度', value: `${stats.value.avgMastery || 0} 分` },
  { label: '错题待攻克', value: `${stats.value.wrongUnmasteredCount || 0} 题` }
])

const loadCenter = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/profile/center')
    if (res.data.code === 0) {
      center.value = res.data.data
      infoForm.value = {
        nickname: center.value.user?.nickname || '',
        avatar: center.value.user?.avatar || ''
      }
    } else {
      ElMessage.error(res.data.message || '个人中心加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接后端服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}

const loadFavorites = async () => {
  favoriteLoading.value = true
  try {
    const res = await axios.get('/api/favorite/list', {
      params: favoriteType.value ? { targetType: favoriteType.value } : {}
    })
    if (res.data.code === 0) favorites.value = res.data.data || []
  } catch (err) {
    ElMessage.error('收藏列表加载失败')
  } finally {
    favoriteLoading.value = false
  }
}

const loadNotifications = async () => {
  notificationLoading.value = true
  try {
    const res = await axios.get('/api/notification/list', { params: { limit: 50 } })
    if (res.data.code === 0) notifications.value = res.data.data || []
  } catch (err) {
    ElMessage.error('通知列表加载失败')
  } finally {
    notificationLoading.value = false
  }
}

const handleTabChange = (name) => {
  if (name === 'favorites' && !favorites.value.length) loadFavorites()
  if (name === 'notifications' && !notifications.value.length) loadNotifications()
}

// ──────────────── 资料 ────────────────

const saveInfo = async () => {
  if (!infoForm.value.nickname.trim()) {
    ElMessage.warning('昵称不能为空')
    return
  }
  infoSaving.value = true
  try {
    const res = await axios.post('/api/user/update/info', infoForm.value)
    if (res.data.code === 0) {
      center.value.user = res.data.data
      editing.value = false
      ElMessage.success('资料已更新')
    } else {
      ElMessage.error(res.data.message || '资料更新失败')
    }
  } catch (err) {
    ElMessage.error('资料更新失败')
  } finally {
    infoSaving.value = false
  }
}

const cancelEdit = () => {
  infoForm.value = { nickname: user.value.nickname || '', avatar: user.value.avatar || '' }
  editing.value = false
}

const handleUpdatePassword = () => {
  if (!passwordFormRef.value) return
  passwordFormRef.value.validate(async (valid) => {
    if (!valid) return
    passwordSaving.value = true
    try {
      const res = await axios.post('/api/user/update/password', {
        oldPassword: passwordForm.value.oldPassword,
        newPassword: passwordForm.value.newPassword
      })
      if (res.data.code === 0) {
        ElMessage.success('密码修改成功，请重新登录')
        passwordVisible.value = false
        await axios.post('/api/user/logout').catch(() => {})
        router.push('/login')
      } else {
        ElMessage.error(res.data.message || '密码修改失败')
      }
    } catch (err) {
      ElMessage.error('密码修改失败')
    } finally {
      passwordSaving.value = false
    }
  })
}

// ──────────────── 收藏 ────────────────

const openFavorite = (item) => {
  if (!item.link) {
    ElMessage.warning('该收藏目标已失效')
    return
  }
  if (item.link.startsWith('http')) {
    window.open(item.link, '_blank')
    return
  }
  // 做题台是独立满屏路由，不在 /workspace 下
  router.push(item.targetType === 'problem' ? `/problems/${item.targetId}` : item.link)
}

const removeFavorite = async (item) => {
  try {
    await ElMessageBox.confirm(`确定取消收藏「${item.title}」吗？`, '取消收藏', { type: 'warning' })
  } catch (err) {
    return
  }
  try {
    const res = await axios.delete(`/api/favorite/${item.id}`)
    if (res.data.code === 0) {
      favorites.value = favorites.value.filter(f => f.id !== item.id)
      if (center.value) center.value.favoriteCount = Math.max(0, (center.value.favoriteCount || 1) - 1)
      ElMessage.success('已取消收藏')
    }
  } catch (err) {
    ElMessage.error('取消收藏失败')
  }
}

// ──────────────── 通知 ────────────────

const readNotification = async (item) => {
  if (!item.isRead) {
    try {
      await axios.post(`/api/notification/read/${item.id}`)
      item.isRead = 1
      if (center.value) {
        center.value.unreadNotificationCount = Math.max(0, (center.value.unreadNotificationCount || 1) - 1)
      }
    } catch (err) {
      // 标记失败不影响跳转
    }
  }
  if (item.link) router.push(item.link)
}

const markAllRead = async () => {
  try {
    const res = await axios.post('/api/notification/read/all')
    if (res.data.code === 0) {
      notifications.value.forEach(n => { n.isRead = 1 })
      if (center.value) center.value.unreadNotificationCount = 0
      ElMessage.success('已全部标记为已读')
    }
  } catch (err) {
    ElMessage.error('操作失败')
  }
}

const removeNotification = async (item) => {
  try {
    const res = await axios.delete(`/api/notification/${item.id}`)
    if (res.data.code === 0) {
      notifications.value = notifications.value.filter(n => n.id !== item.id)
      if (!item.isRead && center.value) {
        center.value.unreadNotificationCount = Math.max(0, (center.value.unreadNotificationCount || 1) - 1)
      }
    }
  } catch (err) {
    ElMessage.error('删除失败')
  }
}

const notificationTag = (type) => NOTIFICATION_TYPE[type] || { text: '通知', type: 'info' }

onActivated(loadCenter)
</script>

<template>
  <div class="profile-page" v-loading="loading">
    <div class="profile-container">

      <!-- 账号卡片 -->
      <el-card class="account-card" shadow="never">
        <div class="account-body">
          <el-avatar :size="72" :src="user.avatar" class="account-avatar">
            <el-icon :size="34"><User /></el-icon>
          </el-avatar>

          <div class="account-info">
            <div class="account-name">
              {{ user.nickname || user.username }}
              <el-tag size="small" effect="plain" type="info">{{ user.role === 'admin' ? '管理员' : '学生' }}</el-tag>
            </div>
            <div class="account-meta">账号：{{ user.username }}</div>
            <div class="account-meta" v-if="profile">
              目标方向：{{ profile.targetDirection || '未填写' }} ·
              当前水平：{{ LEVEL_TEXT[profile.currentLevel] || profile.currentLevel || '未填写' }} ·
              每周投入：{{ profile.weeklyStudyHours || 0 }} 小时
            </div>
            <div class="account-meta" v-else>
              还没有填写学习画像，
              <el-link type="primary" :underline="false" @click="router.push('/workspace/ability/profile')">去完善</el-link>
            </div>
          </div>

          <div class="account-actions">
            <el-button :icon="Edit" @click="editing = true" v-if="!editing">编辑资料</el-button>
            <el-button :icon="Lock" @click="passwordVisible = true">修改密码</el-button>
            <el-button :icon="Refresh" @click="loadCenter" circle />
          </div>
        </div>

        <!-- 内联编辑表单 -->
        <div v-if="editing" class="edit-form">
          <el-form label-width="72px" label-position="left">
            <el-form-item label="昵称">
              <el-input v-model="infoForm.nickname" maxlength="30" show-word-limit placeholder="给自己起个名字" />
            </el-form-item>
            <el-form-item label="头像链接">
              <el-input v-model="infoForm.avatar" placeholder="粘贴一张图片 URL，留空则使用默认头像" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :icon="Check" :loading="infoSaving" @click="saveInfo">保存</el-button>
              <el-button @click="cancelEdit">取消</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-card>

      <!-- 功能分页 -->
      <el-card class="tab-card" shadow="never">
        <el-tabs v-model="activeTab" @tab-change="handleTabChange">

          <!-- 学习概览 -->
          <el-tab-pane name="overview">
            <template #label>
              <span class="tab-label">学习概览</span>
            </template>
            <div class="overview-grid">
              <div v-for="item in overviewItems" :key="item.label" class="overview-item">
                <div class="overview-value">{{ item.value }}</div>
                <div class="overview-label">{{ item.label }}</div>
              </div>
            </div>
            <div class="overview-footer">
              <span v-if="stats.activePathName">
                当前学习路线：<b>{{ stats.activePathName }}</b>（{{ stats.activePathProgress || 0 }}%）
              </span>
              <span v-else>暂无进行中的学习路线</span>
              <el-link type="primary" :underline="false" @click="router.push('/workspace/assistant/report')">
                查看完整学习报告 →
              </el-link>
            </div>
          </el-tab-pane>

          <!-- 收藏 -->
          <el-tab-pane name="favorites">
            <template #label>
              <span class="tab-label">
                <el-icon><Star /></el-icon>
                我的收藏
                <el-tag v-if="center?.favoriteCount" size="small" round type="info">{{ center.favoriteCount }}</el-tag>
              </span>
            </template>

            <div class="favorite-toolbar">
              <el-radio-group v-model="favoriteType" size="small" @change="loadFavorites">
                <el-radio-button v-for="t in FAVORITE_TABS" :key="t.key" :value="t.key">{{ t.label }}</el-radio-button>
              </el-radio-group>
              <el-button :icon="Refresh" size="small" @click="loadFavorites">刷新</el-button>
            </div>

            <div v-loading="favoriteLoading" class="list-wrapper">
              <el-empty v-if="!favoriteLoading && !favorites.length" :image-size="80"
                        description="还没有收藏，去题库或课程中心点个收藏吧" />
              <div v-for="item in favorites" :key="item.id" class="list-item">
                <div class="list-main" @click="openFavorite(item)">
                  <div class="list-title">
                    {{ item.title }}
                    <el-icon v-if="item.link && item.link.startsWith('http')" class="ext-icon"><Link /></el-icon>
                  </div>
                  <div class="list-meta">
                    <el-tag size="small" effect="plain">{{ item.subTitle || item.targetType }}</el-tag>
                    <span class="list-time">{{ item.createTime }}</span>
                    <span v-if="item.remark" class="list-remark">{{ item.remark }}</span>
                  </div>
                </div>
                <el-button type="danger" link :icon="Delete" @click.stop="removeFavorite(item)">取消收藏</el-button>
              </div>
            </div>
          </el-tab-pane>

          <!-- 通知 -->
          <el-tab-pane name="notifications">
            <template #label>
              <span class="tab-label">
                <el-icon><Bell /></el-icon>
                消息通知
                <el-tag v-if="center?.unreadNotificationCount" size="small" round type="danger">
                  {{ center.unreadNotificationCount }}
                </el-tag>
              </span>
            </template>

            <div class="favorite-toolbar">
              <el-button size="small" :icon="Check" @click="markAllRead"
                         :disabled="!center?.unreadNotificationCount">全部标为已读</el-button>
              <el-button :icon="Refresh" size="small" @click="loadNotifications">刷新</el-button>
            </div>

            <div v-loading="notificationLoading" class="list-wrapper">
              <el-empty v-if="!notificationLoading && !notifications.length" :image-size="80"
                        description="暂无通知，通过一道新题就会收到成就提醒" />
              <div
                  v-for="item in notifications"
                  :key="item.id"
                  class="list-item"
                  :class="{ unread: !item.isRead }">
                <div class="list-main" @click="readNotification(item)">
                  <div class="list-title">
                    <span v-if="!item.isRead" class="unread-dot"></span>
                    {{ item.title }}
                  </div>
                  <div class="list-content">{{ item.content }}</div>
                  <div class="list-meta">
                    <el-tag size="small" effect="plain" :type="notificationTag(item.type).type">
                      {{ notificationTag(item.type).text }}
                    </el-tag>
                    <span class="list-time">{{ item.createTime }}</span>
                  </div>
                </div>
                <el-button type="danger" link :icon="Delete" @click.stop="removeNotification(item)">删除</el-button>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </el-card>
    </div>

    <!-- 修改密码 -->
    <el-dialog v-model="passwordVisible" title="🔐 修改账户登录密码" width="450px" destroy-on-close>
      <el-form ref="passwordFormRef" :model="passwordForm" :rules="passwordRules" label-position="top">
        <el-form-item label="当前原密码" prop="oldPassword" required>
          <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入当前登录密码" />
        </el-form-item>
        <el-form-item label="设置新密码" prop="newPassword" required>
          <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="不低于 6 位" />
        </el-form-item>
        <el-form-item label="再次输入新密码" prop="confirmPassword" required>
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" :loading="passwordSaving" @click="handleUpdatePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.profile-page {
  padding: 24px;
  min-height: 100%;
}

.profile-container {
  max-width: 1080px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

/* 账号卡片 */
.account-card,
.tab-card {
  border-radius: 16px;
  border: 1px solid #e2e8f0;
}

.account-body {
  display: flex;
  align-items: center;
  gap: 20px;
}

.account-avatar {
  background: #eff6ff;
  color: #3b82f6;
  flex-shrink: 0;
}

.account-info {
  flex: 1;
  min-width: 0;
}

.account-name {
  font-size: 19px;
  font-weight: bold;
  color: #0f172a;
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.account-meta {
  font-size: 13px;
  color: #64748b;
  line-height: 1.8;
}

.account-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.edit-form {
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px dashed #e2e8f0;
  max-width: 520px;
}

/* 概览 */
.tab-label {
  display: flex;
  align-items: center;
  gap: 6px;
}

.overview-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  padding: 6px 0 16px;
}

.overview-item {
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 12px;
  padding: 16px;
  text-align: center;
}

.overview-value {
  font-size: 20px;
  font-weight: bold;
  color: #0f172a;
}

.overview-label {
  font-size: 12.5px;
  color: #64748b;
  margin-top: 4px;
}

.overview-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  color: #64748b;
  padding-top: 14px;
  border-top: 1px dashed #e2e8f0;
}

.overview-footer b {
  color: #1e293b;
}

/* 列表 */
.favorite-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}

.list-wrapper {
  min-height: 200px;
}

.list-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 12px;
  border-radius: 10px;
  border: 1px solid #f1f5f9;
  margin-bottom: 10px;
  transition: all 0.15s;
}

.list-item:hover {
  border-color: #bfdbfe;
  background: #f8fafc;
}

.list-item.unread {
  border-left: 3px solid #3b82f6;
}

.list-main {
  flex: 1;
  min-width: 0;
  cursor: pointer;
}

.list-title {
  font-size: 14.5px;
  font-weight: 500;
  color: #1e293b;
  display: flex;
  align-items: center;
  gap: 6px;
}

.unread-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #ef4444;
  flex-shrink: 0;
}

.ext-icon {
  color: #94a3b8;
  font-size: 13px;
}

.list-content {
  font-size: 13px;
  color: #64748b;
  margin: 5px 0;
  line-height: 1.6;
}

.list-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 6px;
}

.list-time {
  font-size: 12px;
  color: #94a3b8;
}

.list-remark {
  font-size: 12px;
  color: #64748b;
  font-style: italic;
}

@media (max-width: 900px) {
  .overview-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>

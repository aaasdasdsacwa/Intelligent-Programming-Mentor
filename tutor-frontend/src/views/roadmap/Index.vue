<script setup>
import { ref, onMounted, onActivated, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import axios from 'axios'

const router = useRouter()
const pageLoading = ref(false)
const regenLoading = ref(false)

// 知识点精讲抽屉相关状态
const drawerVisible = ref(false)
const detailLoading = ref(false)
const selectedNodeName = ref('')
const knowledgeDetail = ref('')

// 路线调整记录
const adjustments = ref([])

// 路线数据（PathVO：由能力测评后自动生成，pathId/progress/nodes）
const activePath = ref(null)
const pathNodes = computed(() => activePath.value?.nodes || [])

// 节点状态统计
const completedCount = computed(() => pathNodes.value.filter(n => n.status === 2).length)
const totalCount = computed(() => pathNodes.value.length)

// 初始化获取当前登录用户并刷新路线
const fetchUser = async () => {
  pageLoading.value = true
  try {
    const res = await axios.get('/api/user/get/login')
    if (res.data.code === 0) {
      await refreshPath()
    } else {
      router.push('/login')
    }
  } catch (err) {
    router.push('/login')
  } finally {
    pageLoading.value = false
  }
}

const refreshPath = async () => {
  try {
    const res = await axios.get('/api/path/my')
    if (res.data.code === 0) {
      activePath.value = res.data.data
      if (activePath.value) {
        // 同步写入本地缓存（防白屏），旧版缓存无 pathId 时自然被覆盖
        localStorage.setItem('cached_path', JSON.stringify(activePath.value))
        await fetchAdjustments()
      } else {
        localStorage.removeItem('cached_path')
        adjustments.value = []
      }
    }
  } catch (err) {
    // 无路线时页面走缺省态，不打断用户
  }
}

// 路线调整记录
const fetchAdjustments = async () => {
  if (!activePath.value?.pathId) return
  try {
    const res = await axios.get(`/api/path/adjustments?pathId=${activePath.value.pathId}`)
    if (res.data.code === 0) {
      adjustments.value = res.data.data || []
    }
  } catch (err) {
    adjustments.value = []
  }
}

// 按学习画像重新生成路线（语言/方向来自能力评估，无需表单；旧路线自动归档）
const handleRegenerate = async () => {
  try {
    await ElMessageBox.confirm('将按你的学习画像（语言/方向）重新生成路线，当前路线自动归档保留历史，是否继续？', '重新生成路线', {
      confirmButtonText: '继续生成',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch (err) {
    return
  }
  regenLoading.value = true
  try {
    const res = await axios.post('/api/path/regenerate')
    if (res.data.code === 0) {
      ElMessage.success('学习路线已更新')
      await refreshPath()
    } else {
      ElMessage.error(res.data.message || '重新生成失败')
    }
  } catch (err) {
    ElMessage.error('无法连接后端服务')
  } finally {
    regenLoading.value = false
  }
}

// 节点状态操作：0→1 开始学习（标记学习中后跳知识体系页学习）
const handleStartLearning = async (node) => {
  try {
    const res = await axios.post(`/api/path/node/status?nodeId=${node.id}&status=1`)
    if (res.data.code === 0) {
      await refreshPath()
      router.push('/workspace/study/knowledge')
    } else {
      ElMessage.error(res.data.message || '状态更新失败')
    }
  } catch (err) {
    ElMessage.error('无法连接后端服务')
  }
}

// 继续学习：跳知识体系页继续学习该阶段
const handleContinueLearning = () => {
  router.push('/workspace/study/knowledge')
}

// 🌟 获取简单介绍（请求后端节点缓存查询接口，AI 不可用时后端返回模板介绍）
const handleShowDetail = async (node) => {
  selectedNodeName.value = node.nodeName
  knowledgeDetail.value = ''
  drawerVisible.value = true
  detailLoading.value = true

  try {
    const res = await axios.get(`/api/path/node/detail?nodeId=${node.id}`)
    if (res.data.code === 0) {
      knowledgeDetail.value = res.data.data
    } else {
      knowledgeDetail.value = '❌ 无法获取简单介绍：' + res.data.message
    }
  } catch (err) {
    knowledgeDetail.value = '❌ 无法连接后端服务器，请稍后再试。'
  } finally {
    detailLoading.value = false
  }
}

// 画像语言 → 题库 language 字段（题库存 java/python/cpp，路线存 Java/Python/C++）
const BANK_LANGUAGE = {
  Java: 'java', java: 'java',
  Python: 'python', python: 'python',
  'C++': 'cpp', CPlusPlus: 'cpp', cpp: 'cpp',
  Go: 'go', go: 'go',
  JavaScript: 'javascript', javascript: 'javascript'
}

// 知识点 tag 前缀 → 题库主题展示名（与 theme_name 一致，便于题库筛选项回显）
const BANK_THEME_NAME = {
  'java-basics': 'Java基础',
  collection: '集合',
  exception: '异常',
  io: 'IO',
  concurrency: '并发',
  jvm: 'JVM',
  mysql: 'MySQL',
  spring: 'Spring',
  'python-basics': '基础语法',
  'python-container': '内置类型与容器',
  'python-function': '函数与模块',
  'python-oop': '面向对象与异常',
  'cpp-basics': '基础语法',
  'cpp-memory': '指针与内存',
  'cpp-stl': 'STL',
  'cpp-oop': '类与继承',
  'go-basics': '基础语法',
  'go-container': '切片与Map',
  'go-interface': '接口与错误处理',
  'go-concurrency': 'Goroutine并发',
  'js-basics': '基础语法',
  'js-function': '函数与作用域',
  'js-prototype': '原型与对象',
  'js-async': '异步与ES6'
}

// 去练习：跳转题库中心，按路线语言 + 当前阶段知识点主题筛选客观题
const goPractice = (node) => {
  const query = {}
  const langRaw = activePath.value?.language
  const lang = BANK_LANGUAGE[langRaw] || (langRaw ? String(langRaw).toLowerCase() : '')
  if (lang) query.language = lang
  const tag = node?.point?.tag
  if (tag) {
    const prefix = tag.includes(':') ? tag.slice(0, tag.lastIndexOf(':')) : tag
    const themeName = BANK_THEME_NAME[prefix]
    if (themeName) query.theme = themeName
  }
  router.push({ path: '/workspace/practice/problems', query })
}

// 跳知识点详情
const goPoint = (point) => {
  router.push(`/workspace/study/point/${point.id}`)
}

// 去完成能力测评
const goAssessment = () => router.push('/workspace/ability/assessment')

// 节点状态展示
const statusText = (status) => status === 2 ? '已掌握' : (status === 1 ? '学习中' : '未开始')
const statusType = (status) => status === 2 ? 'success' : (status === 1 ? 'primary' : 'info')

// 知识点掌握度 chip 样式
const masteryChipClass = (mastery) => {
  if (mastery == null) return 'point-chip point-chip--none'
  if (mastery >= 70) return 'point-chip point-chip--high'
  if (mastery >= 40) return 'point-chip point-chip--mid'
  return 'point-chip point-chip--low'
}

// 调整记录展示
const reasonTypeText = (type) => ({ mastery_change: '掌握度变化', manual: '手动操作', user_feedback: '用户反馈', ai_suggest: 'AI 建议' }[type] || type)
const triggerByText = (by) => ({ system: '系统', user: '用户', ai: 'AI', admin: '管理员' }[by] || by)
const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'

onMounted(() => {
  // 💡 优先从本地缓存读取路线，避免切换 Tab/刷新导致的白屏现象
  const cachedPath = localStorage.getItem('cached_path')
  if (cachedPath) {
    try {
      const cached = JSON.parse(cachedPath)
      // 兼容旧版缓存：无 pathId 的旧结构直接丢弃
      if (cached && cached.pathId) {
        activePath.value = cached
      }
    } catch (err) {
      localStorage.removeItem('cached_path')
    }
  }
  // 学习会话埋点：进入学习路线模块
  axios.post('/api/session/start', { sessionType: 'roadmap' }).catch(() => {})
})

// keep-alive 页面：每次切回刷新路线状态（测评自动生成/AC 联动后数据最新）
onActivated(fetchUser)
</script>

<template>
  <div class="roadmap-page" v-loading="pageLoading">
    <div class="roadmap-container">
      <!-- 未生成路线时的缺省占位（路线由能力测评自动生成） -->
      <div v-if="!activePath" class="empty-state-card">
        <el-card class="placeholder-card">
          <el-empty description="学习路线由能力测评自动生成：完善学习信息并完成测评后，系统将按你的语言、方向与掌握度规划专属路线。">
            <div class="empty-icon-box">
              <el-icon size="48" color="#94a3b8"><Compass /></el-icon>
            </div>
            <el-button type="primary" class="empty-btn" @click="goAssessment">去完成能力测评</el-button>
          </el-empty>
        </el-card>
      </div>

      <!-- 路径渲染区 -->
      <div v-else class="active-roadmap-wrapper">
        <!-- 1. 进度大屏 Dashboard Banner -->
        <div class="dashboard-banner">
          <div class="dashboard-left">
            <h3>{{ activePath.name }}</h3>
            <p>路线已按你的学习画像自动生成——学习精讲、闯关练习，掌握度达标后路线自动推进更新。</p>

            <!-- 画像来源标签 -->
            <div class="meta-tags">
              <el-tag size="small" effect="dark" type="primary">{{ activePath.language }}</el-tag>
              <el-tag v-if="activePath.target" size="small" effect="dark" type="info">{{ activePath.target }}</el-tag>
            </div>

            <!-- 快捷统计 -->
            <div class="stat-group">
              <div class="stat-item">
                <span class="number count-completed">{{ completedCount }}/{{ totalCount }} 阶段</span>
                <span class="label">已完成</span>
              </div>
              <div class="stat-item">
                <span class="number count-learning">{{ activePath.progress ?? 0 }}%</span>
                <span class="label">总体进度</span>
              </div>
            </div>
          </div>

          <div class="dashboard-right">
            <!-- 环形进度条（真实进度，来自后端 learning_path.progress） -->
            <el-progress
                type="circle"
                :percentage="activePath.progress ?? 0"
                :width="100"
                :stroke-width="8"
                :status="(activePath.progress ?? 0) >= 100 ? 'success' : undefined"
            />
            <el-button
                size="small"
                :loading="regenLoading"
                icon="Refresh"
                class="regen-btn"
                @click="handleRegenerate"
            >
              重新生成路线
            </el-button>
          </div>
        </div>

        <!-- 2. 核心时间轴节点展示 -->
        <div class="timeline-container">
          <el-timeline>
            <el-timeline-item
                v-for="node in pathNodes"
                :key="node.id"
                placement="top"
                :timestamp="`第 ${node.sequence} 阶段`"
            >
              <!-- 自定义节点卡片（状态三色左边条） -->
              <div class="node-interactive-card" :class="`node-card--status-${node.status}`">
                <!-- 头部：阶段名称 + 状态 -->
                <div class="node-card-header">
                  <div class="title-with-icon">
                    <el-icon class="status-icon icon-learn"><Aim /></el-icon>
                    <h4>{{ node.nodeName }}</h4>
                    <el-tag size="small" :type="statusType(node.status)" effect="plain">{{ statusText(node.status) }}</el-tag>
                  </div>
                </div>

                <!-- 描述 -->
                <p class="node-card-desc">{{ node.nodeDesc }}</p>

                <!-- 关联知识点 chip（挂知识点 + 掌握度） -->
                <div v-if="node.point" class="point-chip-row">
                  <div
                      :class="masteryChipClass(node.point.masteryLevel)"
                      @click="goPoint(node.point)"
                  >
                    <span class="point-chip-name">{{ node.point.name }}</span>
                    <span class="point-chip-tag">{{ node.point.tag }}</span>
                    <span v-if="node.point.masteryLevel != null" class="point-chip-mastery">
                      掌握度 {{ node.point.masteryLevel }}
                    </span>
                    <span v-else class="point-chip-mastery">未测评</span>
                  </div>
                </div>

                <!-- 底部操作与关联标签 -->
                <div class="node-card-footer">
                  <div class="meta-tag-info">
                    <el-icon><PriceTag /></el-icon>
                    <span>技术标签：<code>{{ node.matchedTag }}</code></span>
                  </div>

                  <div class="node-btn-group">
                    <el-button
                        v-if="node.status === 0"
                        type="primary"
                        size="small"
                        icon="VideoPlay"
                        @click="handleStartLearning(node)"
                    >
                      开始学习
                    </el-button>
                    <el-button
                        v-else-if="node.status === 1"
                        type="primary"
                        size="small"
                        plain
                        icon="Reading"
                        @click="handleContinueLearning"
                    >
                      继续学习
                    </el-button>
                    <el-button
                        v-else
                        size="small"
                        icon="Reading"
                        @click="handleShowDetail(node)"
                    >
                      简单介绍
                    </el-button>
                    <el-button
                        size="small"
                        type="success"
                        plain
                        icon="Right"
                        @click="goPractice(node)"
                    >
                      去练习
                    </el-button>
                  </div>
                </div>
              </div>
            </el-timeline-item>
          </el-timeline>
        </div>

        <!-- 3. 路线调整记录（动态路径凭证） -->
        <div v-if="adjustments.length" class="adjustment-panel">
          <el-collapse>
            <el-collapse-item :title="`路线调整记录（${adjustments.length}）`" name="adjustments">
              <div
                  v-for="adj in adjustments"
                  :key="adj.id"
                  class="adjustment-item"
              >
                <div class="adjustment-head">
                  <el-tag size="small" :type="adj.reasonType === 'mastery_change' ? 'success' : 'primary'" effect="plain">
                    {{ reasonTypeText(adj.reasonType) }}
                  </el-tag>
                  <el-tag size="small" type="info" effect="plain">{{ triggerByText(adj.triggerBy) }}</el-tag>
                  <span class="adjustment-time">{{ formatTime(adj.createTime) }}</span>
                </div>
                <div class="adjustment-reason">{{ adj.reason }}</div>
              </div>
            </el-collapse-item>
          </el-collapse>
        </div>
      </div>
    </div>

    <!-- 🌟 知识精讲/简单介绍抽屉面板 -->
    <el-drawer
        v-model="drawerVisible"
        :title="`📘 概念精讲：${selectedNodeName}`"
        size="42%"
        destroy-on-close
        direction="rtl"
    >
      <div v-loading="detailLoading" class="knowledge-drawer-content">
        <!-- pre 标签保留排版格式 -->
        <pre class="knowledge-text-block" v-if="knowledgeDetail">{{ knowledgeDetail }}</pre>

        <!-- 底部友好提示框，包含高亮外链 -->
        <div class="knowledge-runoob-tip" v-if="knowledgeDetail && !detailLoading">
          <el-icon class="tip-icon"><InfoFilled /></el-icon>
          <span>
            此为简单介绍，详细学习请至
            <a href="https://www.runoob.com" target="_blank" class="runoob-link">runoob.com</a>
            或知识体系查看完整资料
          </span>
        </div>

        <el-empty v-else-if="!detailLoading" description="暂无精讲数据" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.roadmap-page {
  padding: 24px;
}

.roadmap-container {
  max-width: 1000px;
  margin: 0 auto;
}

/* 缺省态占位符 */
.empty-state-card {
  height: 100%;
}

.placeholder-card {
  border-radius: 12px;
  border: 1px dashed #cbd5e1;
  background-color: #f8fafc;
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 450px;
}

.empty-btn {
  margin-top: 8px;
}

/* 进度大屏仪表盘样式 */
.dashboard-banner {
  background: linear-gradient(135deg, #1e293b 0%, #0f172a 100%);
  color: #fff;
  border-radius: 16px;
  padding: 24px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 30px;
  box-shadow: 0 10px 15px -3px rgba(15, 23, 42, 0.1);
}

.dashboard-left h3 {
  margin: 0 0 8px 0;
  font-size: 20px;
  color: #3b82f6;
}

.dashboard-left p {
  margin: 0 0 14px 0;
  color: #94a3b8;
  font-size: 13.5px;
  max-width: 550px;
  line-height: 1.5;
}

.meta-tags {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.stat-group {
  display: flex;
  gap: 30px;
}

.stat-item {
  display: flex;
  flex-direction: column;
}

.stat-item .number {
  font-size: 24px;
  font-weight: bold;
  line-height: 1.2;
}

.count-completed { color: #10b981; }
.count-learning { color: #3b82f6; }

.stat-item .label {
  font-size: 12px;
  color: #64748b;
  margin-top: 4px;
}

.dashboard-right {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.regen-btn {
  border-radius: 6px;
}

/* 交互式时间轴卡片样式 */
.timeline-container {
  padding-left: 10px;
}

.node-interactive-card {
  background-color: #fff;
  border: 1px solid #e2e8f0;
  border-left: 5px solid #94a3b8; /* 状态三色：0 灰 / 1 蓝 / 2 绿 */
  border-radius: 12px;
  padding: 20px;
  margin-bottom: 20px;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
}

.node-card--status-1 {
  border-left-color: #3b82f6;
}

.node-card--status-2 {
  border-left-color: #10b981;
}

.node-interactive-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 15px -3px rgba(59, 130, 246, 0.08);
}

.node-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.title-with-icon {
  display: flex;
  align-items: center;
  gap: 10px;
}

.status-icon {
  font-size: 20px;
}

.icon-learn { color: #3b82f6; }

.title-with-icon h4 {
  margin: 0;
  font-size: 16px;
  color: #0f172a;
}

.node-card-desc {
  margin: 12px 0 16px 0;
  font-size: 14px;
  color: #475569;
  line-height: 1.5;
}

/* 关联知识点 chip */
.point-chip-row {
  margin-bottom: 14px;
}

.point-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  border-radius: 8px;
  padding: 6px 12px;
  font-size: 12.5px;
  cursor: pointer;
  transition: box-shadow 0.15s ease;
}

.point-chip:hover {
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.12);
}

.point-chip--none { background: #f1f5f9; color: #64748b; }
.point-chip--low { background: #fef2f2; color: #dc2626; }
.point-chip--mid { background: #fffbeb; color: #d97706; }
.point-chip--high { background: #f0fdf4; color: #065f46; }

.point-chip-name {
  font-weight: 500;
}

.point-chip-tag {
  font-family: monospace;
  opacity: 0.8;
}

.point-chip-mastery {
  font-weight: bold;
}

.node-card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-top: 1px dashed #cbd5e1;
  padding-top: 12px;
  flex-wrap: wrap;
  gap: 8px;
}

.meta-tag-info {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #64748b;
}

.meta-tag-info code {
  background-color: #f1f5f9;
  padding: 2px 6px;
  border-radius: 4px;
  font-family: monospace;
  color: #0f172a;
}

.node-btn-group {
  display: flex;
  gap: 10px;
  align-items: center;
}

/* 路线调整记录面板 */
.adjustment-panel {
  margin-top: 8px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 4px 16px;
}

.adjustment-item {
  padding: 10px 0;
  border-bottom: 1px dashed #e2e8f0;
}

.adjustment-item:last-child {
  border-bottom: none;
}

.adjustment-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.adjustment-time {
  font-size: 12px;
  color: #94a3b8;
}

.adjustment-reason {
  font-size: 13px;
  color: #475569;
  line-height: 1.6;
}

/* 右侧知识精讲抽屉样式 */
.knowledge-drawer-content {
  min-height: 240px;
  padding: 4px 12px;
  display: flex;
  flex-direction: column;
}

.knowledge-text-block {
  white-space: pre-wrap;
  font-family: inherit;
  line-height: 1.7;
  color: #334155;
  font-size: 14.5px;
  margin: 0;
  flex: 1;
}

.knowledge-runoob-tip {
  margin-top: 30px;
  padding: 12px 16px;
  background-color: #f0fdf4;
  border-left: 4px solid #10b981;
  border-radius: 6px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  color: #065f46;
}

.tip-icon {
  font-size: 16px;
  color: #10b981;
}

.runoob-link {
  color: #10b981;
  text-decoration: underline;
  font-weight: bold;
}

.runoob-link:hover {
  color: #047857;
}
</style>

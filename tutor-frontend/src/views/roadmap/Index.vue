<script setup>
import { ref, onMounted, onActivated, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import axios from 'axios'

const router = useRouter()
const pageLoading = ref(true)
const pathError = ref('')
const regenLoading = ref(false)
const startingNodeId = ref(null)
const hasFinishedAssessment = ref(false)

const drawerVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const selectedNode = ref(null)
const knowledgeDetail = ref('')
let detailRequest = 0

const adjustments = ref([])
const activePath = ref(null)
const pathNodes = computed(() => activePath.value?.nodes || [])
const completedCount = computed(() => pathNodes.value.filter(node => node.status === 2).length)
const nextNode = computed(() => pathNodes.value.find(node => node.status !== 2))

const refreshPath = async () => {
  pageLoading.value = true
  pathError.value = ''
  try {
    const res = await axios.get('/api/path/my')
    if (res.data.code !== 0) throw new Error(res.data.message || '学习路线加载失败')

    const path = res.data.data
    activePath.value = path
    adjustments.value = []
    if (path) {
      const history = await axios.get('/api/path/adjustments', { params: { pathId: path.pathId } }).catch(() => null)
      if (history?.data.code === 0) adjustments.value = history.data.data || []
    } else {
      const status = await axios.get('/api/assessment/status')
      if (status.data.code !== 0) throw new Error(status.data.message || '测评状态加载失败')
      hasFinishedAssessment.value = Boolean(status.data.data?.hasFinishedAssessment)
    }
  } catch (err) {
    pathError.value = axios.isAxiosError(err) ? '无法连接学习路线服务，请重试。' : err.message
  } finally {
    pageLoading.value = false
  }
}

const handleRegenerate = async () => {
  if (regenLoading.value) return
  if (activePath.value) {
    try {
      await ElMessageBox.confirm('将按当前学习画像重新生成路线。已达标的知识点会带入新路线，当前路线将归档。', '重新生成路线', {
        confirmButtonText: '继续生成',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch {
      return
    }
  }

  regenLoading.value = true
  try {
    const res = await axios.post('/api/path/regenerate')
    if (res.data.code === 0) {
      await refreshPath()
      if (!pathError.value) ElMessage.success('学习路线已更新')
    } else {
      ElMessage.error(res.data.message || '重新生成失败')
    }
  } catch {
    ElMessage.error('无法连接学习路线服务')
  } finally {
    regenLoading.value = false
  }
}

const goPoint = (point) => router.push({
  name: 'KnowledgePointDetail',
  params: { id: point.id },
  query: { from: 'roadmap' }
})

const handleLearn = async (node) => {
  if (startingNodeId.value != null) return
  if (node.status === 0) {
    startingNodeId.value = node.id
    try {
      const res = await axios.post('/api/path/node/status', null, { params: { nodeId: node.id, status: 1 } })
      if (res.data.code !== 0 || !res.data.data) {
        ElMessage.error(res.data.message || '未能开始学习，请刷新路线')
        return
      }
      node.status = 1
    } catch {
      ElMessage.error('无法连接学习路线服务')
      return
    } finally {
      startingNodeId.value = null
    }
  }

  if (node.point) {
    await goPoint(node.point)
  } else {
    await handleShowDetail(node)
  }
}

const handleShowDetail = async (node) => {
  const request = ++detailRequest
  selectedNode.value = node
  knowledgeDetail.value = ''
  detailError.value = ''
  drawerVisible.value = true
  detailLoading.value = true
  try {
    const res = await axios.get('/api/path/node/detail', { params: { nodeId: node.id } })
    if (request !== detailRequest) return
    if (res.data.code === 0) {
      knowledgeDetail.value = res.data.data
    } else {
      detailError.value = res.data.message || '概念精讲加载失败'
    }
  } catch {
    if (request === detailRequest) detailError.value = '无法连接学习路线服务，请重试。'
  } finally {
    if (request === detailRequest) detailLoading.value = false
  }
}

const goPractice = (node) => {
  if (!node.point) {
    return router.push({ name: 'ProblemList' })
  }
  return router.push({
    name: 'Strengthen',
    query: { pointId: node.point.id, pointName: node.point.name, language: activePath.value.language }
  })
}

const goAssessment = () => router.push({ name: 'Assessment' })
const statusText = (status) => status === 2 ? '已完成' : (status === 1 ? '学习中' : '未开始')
const statusType = (status) => status === 2 ? 'success' : (status === 1 ? 'primary' : 'info')
const masteryChipClass = (mastery) => {
  if (mastery == null) return 'point-chip point-chip--none'
  if (mastery >= 70) return 'point-chip point-chip--high'
  if (mastery >= 40) return 'point-chip point-chip--mid'
  return 'point-chip point-chip--low'
}

const reasonTypeText = (type) => ({ mastery_change: '掌握度变化', manual: '手动操作', user_feedback: '用户反馈', ai_suggest: 'AI 建议' }[type] || type)
const triggerByText = (by) => ({ system: '系统', user: '用户', ai: 'AI', admin: '管理员' }[by] || by)
const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'

onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'roadmap' }).catch(() => {})
})
onActivated(refreshPath)
</script>

<template>
  <div class="roadmap-page" v-loading="pageLoading">
    <div class="roadmap-container">
      <el-skeleton v-if="pageLoading && !activePath" :rows="6" animated />
      <el-empty v-else-if="pathError" :description="pathError">
        <el-button type="primary" @click="refreshPath">重新加载</el-button>
      </el-empty>
      <div v-else-if="!activePath || !pathNodes.length" class="empty-state-card">
        <el-card class="placeholder-card">
          <el-empty :description="activePath || hasFinishedAssessment ? '当前没有可学习的路线节点，可以按学习画像生成路线。' : '完善学习画像并完成测评后，系统会生成学习路线。'">
            <el-button v-if="activePath || hasFinishedAssessment" type="primary" :loading="regenLoading" @click="handleRegenerate">生成学习路线</el-button>
            <el-button v-else type="primary" @click="goAssessment">去完成能力测评</el-button>
          </el-empty>
        </el-card>
      </div>

      <!-- 路径渲染区 -->
      <div v-else class="active-roadmap-wrapper">
        <!-- 1. 进度大屏 Dashboard Banner -->
        <div class="dashboard-banner">
          <div class="dashboard-left">
            <h3>{{ activePath.name }}</h3>
            <p v-if="nextNode">建议下一步学习「{{ nextNode.nodeName }}」，完成对应练习后可查看掌握度变化。</p>
            <p v-else>当前路线的节点已全部完成。可以复习已学内容或重新生成路线。</p>

            <!-- 画像来源标签 -->
            <div class="meta-tags">
              <el-tag size="small" effect="dark" type="primary">{{ activePath.language }}</el-tag>
              <el-tag v-if="activePath.target" size="small" effect="dark" type="info">{{ activePath.target }}</el-tag>
            </div>

            <!-- 快捷统计 -->
            <div class="stat-group">
              <div class="stat-item">
                <span class="number count-completed">{{ completedCount }}/{{ pathNodes.length }} 个节点</span>
                <span class="label">路线完成进度</span>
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
                :timestamp="`第 ${node.sequence} 个学习节点`"
            >
              <!-- 自定义节点卡片（状态三色左边条） -->
              <div class="node-interactive-card" :class="`node-card--status-${node.status}`">
                <!-- 头部：阶段名称 + 状态 -->
                <div class="node-card-header">
                  <div class="title-with-icon">
                    <el-icon class="status-icon icon-learn"><Aim /></el-icon>
                    <h4>{{ node.nodeName }}</h4>
                    <el-tag size="small" :type="statusType(node.status)" effect="plain">{{ statusText(node.status) }}</el-tag>
                    <el-tag v-if="node.id === nextNode?.id" size="small" type="primary">建议下一步</el-tag>
                  </div>
                </div>

                <!-- 描述 -->
                <p class="node-card-desc">{{ node.nodeDesc }}</p>

                <!-- 关联知识点 chip（挂知识点 + 掌握度） -->
                <div v-if="node.point" class="point-chip-row">
                  <button
                      type="button"
                      :class="masteryChipClass(node.point.masteryLevel)"
                      @click="goPoint(node.point)"
                  >
                    <span class="point-chip-name">{{ node.point.name }}</span>
                    <span class="point-chip-tag">{{ node.point.tag }}</span>
                    <span v-if="node.point.masteryLevel != null" class="point-chip-mastery">
                      掌握度 {{ node.point.masteryLevel }}
                    </span>
                    <span v-else class="point-chip-mastery">未测评</span>
                  </button>
                </div>

                <!-- 底部操作与关联标签 -->
                <div class="node-card-footer">
                  <div v-if="node.matchedTag" class="meta-tag-info">
                    <el-icon><PriceTag /></el-icon>
                    <span>技术标签：<code>{{ node.matchedTag }}</code></span>
                  </div>

                  <div class="node-btn-group">
                    <el-button
                        type="primary"
                        size="small"
                        :plain="node.id !== nextNode?.id"
                        :loading="startingNodeId === node.id"
                        @click="handleLearn(node)"
                    >
                      {{ node.status === 0 ? '开始学习' : (node.status === 1 ? '继续学习' : '复习知识点') }}
                    </el-button>
                    <el-button
                        v-if="node.point"
                        size="small"
                        icon="Reading"
                        @click="handleShowDetail(node)"
                    >
                      概念精讲
                    </el-button>
                    <el-button
                        size="small"
                        type="success"
                        plain
                        icon="Right"
                        @click="goPractice(node)"
                    >
                      {{ node.point ? '去练习' : '浏览题库' }}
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
        :title="`概念精讲 · ${selectedNode?.nodeName || ''}`"
        size="min(560px, 100vw)"
        destroy-on-close
        direction="rtl"
    >
      <div v-loading="detailLoading" class="knowledge-drawer-content">
        <el-empty v-if="detailError" :description="detailError">
          <el-button @click="handleShowDetail(selectedNode)">重新加载</el-button>
        </el-empty>
        <template v-else-if="knowledgeDetail">
          <pre class="knowledge-text-block">{{ knowledgeDetail }}</pre>
          <el-button v-if="selectedNode?.point" @click="goPoint(selectedNode.point); drawerVisible = false">打开知识点详情</el-button>
        </template>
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
  flex-wrap: wrap;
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
  flex-wrap: wrap;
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
  flex-wrap: wrap;
  gap: 8px;
  border: 0;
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
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.node-btn-group .el-button + .el-button {
  margin-left: 0;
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
  gap: 16px;
  align-items: flex-start;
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

@media (max-width: 820px) {
  .roadmap-page { padding: 16px; }
  .dashboard-banner { flex-wrap: wrap; gap: 16px; }
  .dashboard-right { flex-direction: row; }
  .node-interactive-card { padding: 14px; }
}
</style>

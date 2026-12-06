<script setup>
import { ref, onMounted, onActivated, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Right } from '@element-plus/icons-vue'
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
const viewFilter = ref('all')
const nodeFilters = [
  { value: 'all', label: '全部' },
  { value: 'pending', label: '待学习' },
  { value: 'complete', label: '已完成' }
]
const visibleNodes = computed(() => pathNodes.value.filter(node =>
  viewFilter.value === 'all' || (viewFilter.value === 'complete' ? node.status === 2 : node.status !== 2)
))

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
      viewFilter.value = 'all'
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
const reasonTypeText = (type) => ({ mastery_change: '掌握度变化', manual: '手动操作', user_feedback: '用户反馈', ai_suggest: 'AI 建议' }[type] || type)
const triggerByText = (by) => ({ system: '系统', user: '用户', ai: 'AI', admin: '管理员' }[by] || by)
const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'

onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'roadmap' }).catch(() => {})
})
onActivated(refreshPath)
</script>

<template>
  <div class="roadmap-page" :aria-busy="pageLoading">
    <el-skeleton v-if="pageLoading && !activePath" :rows="6" animated />
    <el-empty v-else-if="pathError" :description="pathError" class="route-empty">
      <el-button type="primary" @click="refreshPath">重新加载</el-button>
    </el-empty>
    <el-empty v-else-if="!activePath || !pathNodes.length" class="route-empty"
              :description="activePath || hasFinishedAssessment ? '当前没有可学习的路线节点，可以按学习画像生成路线。' : '完成能力测评后，系统会安排你接下来要学的知识点。'">
      <el-button v-if="activePath || hasFinishedAssessment" type="primary" :loading="regenLoading" @click="handleRegenerate">生成学习路线</el-button>
      <el-button v-else type="primary" @click="goAssessment">去完成能力测评</el-button>
    </el-empty>

    <template v-else>
      <section class="route-overview" aria-labelledby="route-title">
        <div class="route-brief">
          <span class="route-language">{{ activePath.language }}</span>
          <h2 id="route-title">{{ activePath.target || activePath.name }}</h2>
          <p v-if="nextNode">接下来学习 <strong>{{ nextNode.nodeName }}</strong></p>
          <p v-else>路线节点已全部完成，可以继续练习或回顾已学内容。</p>
          <el-button plain :icon="Refresh" :loading="regenLoading" @click="handleRegenerate">重新生成路线</el-button>
        </div>
        <div class="route-metric">
          <div class="metric-line">
            <span>路线进度</span>
            <strong>{{ activePath.progress ?? 0 }}%</strong>
          </div>
          <el-progress :percentage="activePath.progress ?? 0" :stroke-width="8" :show-text="false"
                       :status="(activePath.progress ?? 0) >= 100 ? 'success' : undefined" />
          <p>已完成 {{ completedCount }} / {{ pathNodes.length }} 个节点</p>
        </div>
      </section>

      <section class="nodes-section" aria-labelledby="route-nodes-title">
        <header class="nodes-header">
          <h3 id="route-nodes-title">学习节点</h3>
          <div class="node-filter" role="group" aria-label="筛选学习节点">
            <button v-for="filter in nodeFilters" :key="filter.value" type="button"
                    :aria-pressed="viewFilter === filter.value"
                    @click="viewFilter = filter.value">{{ filter.label }}</button>
          </div>
        </header>

        <ol v-if="visibleNodes.length" class="route-track">
          <li v-for="node in visibleNodes" :key="node.id" class="route-step">
            <span class="step-number" :class="{ 'step-number--next': node.id === nextNode?.id, 'step-number--done': node.status === 2 }">
              {{ node.sequence }}
            </span>
            <article class="step-card" :class="{ 'step-card--next': node.id === nextNode?.id }">
              <header class="step-heading">
                <h4>{{ node.nodeName }}</h4>
                <el-tag size="small" :type="statusType(node.status)" effect="light">{{ statusText(node.status) }}</el-tag>
              </header>
              <p v-if="node.nodeDesc" class="step-description">{{ node.nodeDesc }}</p>
              <div class="step-footer">
                <span v-if="node.point" class="step-mastery">
                  {{ node.point.masteryLevel == null ? '掌握度待测' : '掌握度 ' + node.point.masteryLevel + ' 分' }}
                </span>
                <div class="step-actions">
                  <el-button :type="node.id === nextNode?.id ? 'primary' : 'default'"
                             :loading="startingNodeId === node.id" @click="handleLearn(node)">
                    {{ node.status === 0 ? '开始学习' : (node.status === 1 ? '继续学习' : '复习知识点') }}
                  </el-button>
                  <el-button v-if="node.point" @click="handleShowDetail(node)">概念精讲</el-button>
                  <el-button text type="primary" :icon="Right" @click="goPractice(node)">
                    {{ node.point ? '去练习' : '浏览题库' }}
                  </el-button>
                </div>
              </div>
            </article>
          </li>
        </ol>

        <el-empty v-else :description="viewFilter === 'complete' ? '还没有已完成的节点。' : '当前路线没有待学习的节点。'" class="route-empty" />
      </section>

      <section v-if="adjustments.length" class="adjustment-panel" aria-label="路线调整记录">
        <el-collapse>
          <el-collapse-item :title="'路线调整记录（' + adjustments.length + '）'" name="adjustments">
            <div v-for="adj in adjustments" :key="adj.id" class="adjustment-item">
              <div class="adjustment-head">
                <el-tag size="small" :type="adj.reasonType === 'mastery_change' ? 'success' : 'primary'" effect="light">
                  {{ reasonTypeText(adj.reasonType) }}
                </el-tag>
                <span>{{ triggerByText(adj.triggerBy) }}</span>
                <time>{{ formatTime(adj.createTime) }}</time>
              </div>
              <p>{{ adj.reason }}</p>
            </div>
          </el-collapse-item>
        </el-collapse>
      </section>
    </template>

    <el-drawer v-model="drawerVisible" :title="'概念精讲 · ' + (selectedNode?.nodeName || '')"
               size="min(560px, 100vw)" destroy-on-close>
      <div v-loading="detailLoading" class="knowledge-drawer-content">
        <el-empty v-if="detailError" :description="detailError">
          <el-button @click="handleShowDetail(selectedNode)">重新加载</el-button>
        </el-empty>
        <template v-else-if="knowledgeDetail">
          <pre class="knowledge-text-block">{{ knowledgeDetail }}</pre>
          <el-button v-if="selectedNode?.point" type="primary" plain @click="goPoint(selectedNode.point); drawerVisible = false">打开知识点详情</el-button>
        </template>
        <el-empty v-else-if="!detailLoading" description="暂无精讲数据" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.roadmap-page {
  display: grid;
  gap: 24px;
  max-width: 1100px;
  padding-bottom: 76px;
}

.route-overview, .route-empty, .step-card, .adjustment-panel {
  border: 1px solid var(--tutor-border);
  border-radius: var(--tutor-radius);
  background: var(--tutor-surface);
}

.route-overview {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(230px, 32%);
  align-items: center;
  gap: clamp(15px, 4vw, 46px);
  padding: clamp(19px, 3vw, 31px);
}

.route-language {
  display: inline-block;
  padding: 3px 8px;
  border-radius: 5px;
  background: var(--tutor-primary-soft);
  color: var(--tutor-primary);
  font-size: 12px;
  font-weight: 700;
}

.route-brief h2 {
  margin: 11px 0 7px;
  font-size: clamp(25px, 3vw, 37px);
  line-height: 1.22;
  letter-spacing: -.036em;
  overflow-wrap: anywhere;
}

.route-brief p {
  margin: 0 0 17px;
  color: var(--tutor-muted);
}

.route-brief strong { color: var(--tutor-ink); }

.route-metric {
  min-width: 0;
  padding: 16px 19px;
  border-radius: 11px;
  background: #edf3fc;
}

.metric-line {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 8px;
  color: var(--tutor-muted);
  font-weight: 650;
}

.metric-line strong {
  color: var(--tutor-primary);
  font-size: 29px;
  font-variant-numeric: tabular-nums;
}

.route-metric p { margin: 10px 0 0; color: var(--tutor-muted); font-size: 13px; }

.route-empty { min-height: 240px; }

.nodes-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 13px;
}

.nodes-header h3 { margin: 0; font-size: 19px; }

.node-filter {
  display: flex;
  flex-wrap: wrap;
  gap: 3px;
  padding: 3px;
  border: 1px solid var(--tutor-border);
  border-radius: 8px;
  background: var(--tutor-surface);
}

.node-filter button {
  min-height: 32px;
  padding: 4px 10px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--tutor-muted);
  cursor: pointer;
  font-size: 12px;
}

.node-filter button:hover, .node-filter button[aria-pressed="true"] {
  background: var(--tutor-primary-soft);
  color: var(--tutor-primary);
}

.node-filter button[aria-pressed="true"] { font-weight: 700; }

.route-track {
  --rail-center: 16px;
  display: grid;
  gap: 12px;
  position: relative;
  margin: 0;
  padding: 0;
  list-style: none;
}

.route-track::before {
  position: absolute;
  inset: 20px auto 20px var(--rail-center);
  width: 1px;
  background: var(--tutor-border);
  content: "";
}

.route-step {
  position: relative;
  display: grid;
  grid-template-columns: 33px minmax(0, 1fr);
  align-items: start;
  gap: 14px;
}

.step-number {
  display: grid;
  place-items: center;
  height: 33px;
  margin-top: 17px;
  border: 1px solid var(--tutor-border);
  border-radius: 50%;
  background: var(--tutor-surface);
  color: var(--tutor-muted);
  font-size: 12px;
  font-weight: 750;
  font-variant-numeric: tabular-nums;
}

.step-number--done { background: #e8f4ef; border-color: #d0e9df; color: var(--tutor-success); }
.step-number--next { background: var(--tutor-primary); border-color: var(--tutor-primary); color: #ffffff; }

.step-card { padding: clamp(14px, 2vw, 21px); }
.step-card--next { border-color: #9cb4e4; }

.step-heading, .step-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
}

.step-heading h4 { margin: 0; font-size: 16px; overflow-wrap: anywhere; }
.step-description { margin: 9px 0 13px; color: var(--tutor-muted); line-height: 1.7; overflow-wrap: anywhere; }

.step-footer { justify-content: space-between; }
.step-mastery { color: var(--tutor-muted); font-size: 12px; font-variant-numeric: tabular-nums; }
.step-actions { display: flex; flex-wrap: wrap; gap: 6px; }
.step-actions .el-button { margin-left: 0; }

.adjustment-panel { padding: 4px 16px; }
.adjustment-head { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; color: var(--tutor-muted); font-size: 12px; }
.adjustment-item { padding: 10px 0; border-bottom: 1px solid var(--tutor-border); }
.adjustment-item:last-child { border: 0; }
.adjustment-item p { margin: 6px 0 0; color: var(--tutor-ink); }

.knowledge-drawer-content { min-height: 200px; }
.knowledge-text-block {
  margin: 0 0 18px;
  color: var(--tutor-ink);
  font: inherit;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.85;
}

@media (max-width: 690px) {
  .roadmap-page { gap: 17px; }
  .route-overview { grid-template-columns: minmax(0, 1fr); }
  .route-metric { padding: 12px; }
  .route-step { gap: 9px; }
  .step-footer { align-items: flex-start; }
}

@media (max-width: 390px) {
  .route-track { --rail-center: 12px; }
  .route-step { grid-template-columns: 25px minmax(0, 1fr); }
  .step-number { height: 25px; }
  .step-card { padding: 12px; }
}
</style>

<script setup>
import { ref, onMounted, onActivated, computed, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Setting } from '@element-plus/icons-vue'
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
const themeByPoint = ref(new Map())
const pathNodes = computed(() => activePath.value?.nodes || [])
const completedCount = computed(() => pathNodes.value.filter(node => node.status === 2).length)
const routeProgress = computed(() => pathNodes.value.length
  ? Math.round(100 * completedCount.value / pathNodes.value.length)
  : 0
)
const nextNode = computed(() => pathNodes.value.find(node => node.status !== 2))
const viewFilter = ref('all')
const expandedStages = ref([])
const nodeFilters = [
  { value: 'all', label: '全部' },
  { value: 'pending', label: '待学习' },
  { value: 'complete', label: '已完成' }
]

const stages = computed(() => {
  const groups = []
  for (const node of pathNodes.value) {
    const theme = themeByPoint.value.get(String(node.point?.id))
    let stage = groups.at(-1)
    // 相同主题的相邻节点归为一组，保留原有的先修顺序。
    if (!stage || stage.themeId !== theme?.id) {
      stage = { key: node.id, themeId: theme?.id, title: theme?.name || '学习任务', nodes: [], completed: 0 }
      groups.push(stage)
    }
    stage.nodes.push(node)
    if (node.status === 2) stage.completed++
  }
  return groups
})

const currentStage = computed(() => stages.value.find(stage => stage.completed < stage.nodes.length))
const visibleStages = computed(() => stages.value.map(stage => ({
  ...stage,
  visibleNodes: stage.nodes.filter(node => viewFilter.value === 'all'
    || (viewFilter.value === 'complete' ? node.status === 2 : node.status !== 2))
})).filter(stage => stage.visibleNodes.length > 0))

watch([() => activePath.value?.pathId, () => currentStage.value?.key, viewFilter, themeByPoint], () => {
  if (viewFilter.value === 'complete') {
    expandedStages.value = visibleStages.value.map(stage => stage.key)
  } else {
    expandedStages.value = currentStage.value ? [currentStage.value.key] : []
  }
})

const loadThemes = async () => {
  try {
    const res = await axios.get('/api/knowledge/tree')
    if (res.data.code === 0) {
      themeByPoint.value = new Map(res.data.data.flatMap(language =>
        language.children.flatMap(theme => theme.points.map(point => [String(point.id), theme]))
      ))
    }
  } catch {
    // 知识树暂不可用时，连续节点仍可按路线顺序展示和学习。
  }
}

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
      viewFilter.value = 'all'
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
const learnLabel = (node) => node.status === 2 ? '复习知识点' : (node.status === 1 ? '继续学习' : '开始学习')
const statusText = (status) => status === 2 ? '已完成' : (status === 1 ? '学习中' : '未开始')
const statusType = (status) => status === 2 ? 'success' : (status === 1 ? 'primary' : 'info')
const reasonTypeText = (type) => ({ mastery_change: '掌握度变化', manual: '手动操作', user_feedback: '用户反馈', ai_suggest: 'AI 建议' }[type] || type)
const triggerByText = (by) => ({ system: '系统', user: '用户', ai: 'AI', admin: '管理员' }[by] || by)
const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'

onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'roadmap' }).catch(() => {})
  loadThemes()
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
        <div class="route-header">
          <div class="route-identity">
            <span v-if="activePath.language" class="route-language">{{ activePath.language }}</span>
            <h2 id="route-title">{{ activePath.target || activePath.name }}</h2>
          </div>
          <el-dropdown trigger="click" placement="bottom-end" :disabled="regenLoading" @command="handleRegenerate">
            <el-button :icon="Setting" :loading="regenLoading">路线设置</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="regenerate" :icon="Refresh">重新生成路线</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>

        <div class="next-task">
          <div class="task-summary" v-if="nextNode">
            <p class="task-caption">{{ nextNode.status === 1 ? '正在学习' : '下一步' }}</p>
            <h3>{{ nextNode.nodeName }}</h3>
            <p v-if="nextNode.nodeDesc" class="task-description">{{ nextNode.nodeDesc }}</p>
          </div>
          <div class="task-summary" v-else>
            <h3>路线已完成</h3>
            <p class="task-description">可以回顾已学知识，或从阶段列表选择一个知识点继续练习。</p>
          </div>
          <el-button v-if="nextNode" type="primary" size="large" :loading="startingNodeId === nextNode.id"
                     @click="handleLearn(nextNode)">{{ learnLabel(nextNode) }}</el-button>
          <el-button v-else size="large" @click="viewFilter = 'complete'">回顾已完成</el-button>
        </div>

        <div class="route-metric">
          <span>已完成 <strong>{{ completedCount }} / {{ pathNodes.length }}</strong> 个节点</span>
          <el-progress :percentage="routeProgress" :stroke-width="6" :show-text="false"
                       :status="routeProgress === 100 ? 'success' : undefined" aria-label="路线进度" />
          <span class="progress-value">{{ routeProgress }}%</span>
        </div>
      </section>

      <section class="nodes-section" aria-labelledby="route-nodes-title">
        <header class="nodes-header">
          <h3 id="route-nodes-title">学习阶段</h3>
          <div class="node-filter" role="group" aria-label="筛选学习节点">
            <button v-for="filter in nodeFilters" :key="filter.value" type="button"
                    :aria-pressed="viewFilter === filter.value"
                    @click="viewFilter = filter.value">{{ filter.label }}</button>
          </div>
        </header>

        <el-collapse v-if="visibleStages.length" v-model="expandedStages" class="stage-list">
          <el-collapse-item v-for="stage in visibleStages" :key="stage.key" :name="stage.key"
                            :class="{ 'stage-current': stage.key === currentStage?.key }">
            <template #title>
              <div class="stage-heading">
                <span class="stage-name">{{ stage.title }}</span>
                <el-tag v-if="stage.key === currentStage?.key" size="small" effect="light">当前阶段</el-tag>
                <span class="stage-progress">已完成 {{ stage.completed }} / {{ stage.nodes.length }}</span>
              </div>
            </template>
            <ol class="stage-nodes">
              <li v-for="node in stage.visibleNodes" :key="node.id" class="stage-node"
                  :class="{ 'stage-node--next': node.id === nextNode?.id }">
                <div class="step-content">
                  <div class="step-heading">
                    <h4>{{ node.nodeName }}</h4>
                    <el-tag size="small" :type="statusType(node.status)" effect="light">{{ statusText(node.status) }}</el-tag>
                  </div>
                  <p v-if="node.nodeDesc" class="step-description">{{ node.nodeDesc }}</p>
                  <span v-if="node.point" class="step-mastery">
                    {{ node.point.masteryLevel == null ? '掌握度待测' : '掌握度 ' + node.point.masteryLevel + ' 分' }}
                  </span>
                </div>
                <div class="step-actions">
                  <el-button size="small" :type="node.id === nextNode?.id ? 'primary' : 'default'"
                             :loading="startingNodeId === node.id" @click="handleLearn(node)">{{ learnLabel(node) }}</el-button>
                  <el-button size="small" text type="primary" @click="goPractice(node)">
                    {{ node.point ? '去练习' : '浏览题库' }}
                  </el-button>
                  <el-button v-if="node.point" size="small" text @click="handleShowDetail(node)">概念精讲</el-button>
                </div>
              </li>
            </ol>
          </el-collapse-item>
        </el-collapse>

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

.route-overview, .route-empty, .stage-list, .adjustment-panel {
  border: 1px solid var(--tutor-border);
  border-radius: var(--tutor-radius);
  background: var(--tutor-surface);
}

.route-overview {
  overflow: hidden;
}

.route-header, .route-identity, .step-heading {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
}

.route-header {
  justify-content: space-between;
  padding: 14px clamp(16px, 3vw, 26px);
  border-bottom: 1px solid var(--tutor-border);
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

.route-identity h2 {
  margin: 0;
  font-size: 17px;
  line-height: 1.4;
  overflow-wrap: anywhere;
}

.next-task {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 18px 28px;
  padding: clamp(17px, 3vw, 27px) clamp(16px, 3vw, 26px);
  background: var(--tutor-primary-soft);
}

.task-summary { min-width: 0; }

.task-caption {
  margin: 0 0 5px;
  color: var(--tutor-primary);
  font-size: 13px;
  font-weight: 700;
}

.task-summary h3 {
  margin: 0;
  font-size: clamp(22px, 3vw, 31px);
  line-height: 1.28;
  overflow-wrap: anywhere;
}

.task-description {
  max-width: 56ch;
  margin: 7px 0 0;
  color: var(--tutor-muted);
  line-height: 1.65;
  overflow-wrap: anywhere;
}

.route-metric {
  display: grid;
  grid-template-columns: auto minmax(50px, 1fr) auto;
  align-items: center;
  gap: 10px 15px;
  padding: 13px clamp(16px, 3vw, 26px);
  color: var(--tutor-muted);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.route-metric strong, .progress-value { color: var(--tutor-ink); font-weight: 700; }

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

.node-filter button:focus-visible, .stage-list :deep(.el-collapse-item__header:focus-visible) {
  outline: 2px solid var(--tutor-primary);
  outline-offset: -2px;
}

.stage-list { overflow: hidden; }

.stage-list :deep(.el-collapse-item__header) {
  min-height: 56px;
  height: auto;
  padding: 10px clamp(12px, 2vw, 20px);
  line-height: 1.4;
}

.stage-list :deep(.el-collapse-item__content) { padding-bottom: 0; }
.stage-list :deep(.el-collapse-item:last-child .el-collapse-item__wrap),
.stage-list :deep(.el-collapse-item:last-child .el-collapse-item__header) { border-bottom: 0; }
.stage-current :deep(.el-collapse-item__header) { background: var(--tutor-primary-soft); }

.stage-heading {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  align-items: center;
  min-width: 0;
  padding-right: 12px;
  gap: 5px 10px;
}

.stage-name { font-size: 15px; font-weight: 700; overflow-wrap: anywhere; }
.stage-progress { margin-left: auto; color: var(--tutor-muted); font-size: 12px; font-variant-numeric: tabular-nums; }

.stage-nodes { margin: 0; padding: 0; list-style: none; }

.stage-node {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px 18px;
  padding: 13px clamp(12px, 2vw, 20px);
  border-top: 1px solid var(--tutor-border);
}

.stage-node--next {
  border-left: 3px solid var(--tutor-primary);
  padding-left: calc(clamp(12px, 2vw, 20px) - 3px);
}

.step-heading h4 { margin: 0; font-size: 15px; overflow-wrap: anywhere; }
.step-description { margin: 5px 0; color: var(--tutor-muted); line-height: 1.6; overflow-wrap: anywhere; }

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
  .next-task, .stage-node { grid-template-columns: minmax(0, 1fr); }
  .next-task .el-button { justify-self: start; }
}

@media (max-width: 390px) {
  .route-metric { gap: 8px; }
  .stage-heading { padding-right: 6px; }
}
</style>

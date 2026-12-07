<script setup>
import { computed, onActivated, ref } from 'vue'
import { ArrowRight, ChatLineRound, Collection, Notebook, Aim } from '@element-plus/icons-vue'
import axios from 'axios'
import workspaceArt from '../../assets/learning-workspace.jpg'

const status = ref(null)
const summary = ref(null)
const path = ref(null)
const loading = ref(true)
const loadError = ref(false)

const nodes = computed(() => path.value?.nodes || [])
const completed = computed(() => nodes.value.filter(node => node.status === 2).length)
const nextNode = computed(() => nodes.value.find(node => node.status !== 2))
const pathPreview = computed(() => {
  const start = nextNode.value ? Math.max(0, nodes.value.indexOf(nextNode.value) - 1) : 0
  return nodes.value.slice(start, start + 4)
})

const nextTask = computed(() => {
  if (status.value?.inProgressRecordId) {
    return {
      title: '继续能力测评',
      detail: '你有一份未完成的测评，可以从上次作答的位置继续。',
      label: '继续测评',
      to: '/workspace/ability/assessment'
    }
  }
  if (nextNode.value) {
    return {
      title: nextNode.value.nodeName,
      detail: nextNode.value.nodeDesc || '打开学习路线，查看知识点和配套练习。',
      label: '前往学习路线',
      to: '/workspace/roadmap'
    }
  }
  if (nodes.value.length) {
    return {
      title: '当前路线已完成',
      detail: '回顾已学知识，或从推荐练习中选择下一组题。',
      label: '查看推荐练习',
      to: '/workspace/practice/recommend'
    }
  }
  if (status.value?.hasFinishedAssessment) {
    return {
      title: '准备你的学习路线',
      detail: '测评已经完成。打开路线页面，查看你的学习计划。',
      label: '查看学习路线',
      to: '/workspace/roadmap'
    }
  }
  return {
    title: '从能力测评开始',
    detail: '选择你想学习的语言，完成测评后，系统会为你安排知识点和练习。',
    label: '开始测评',
    to: '/workspace/ability/assessment'
  }
})

const shortcuts = [
  { title: '知识体系', detail: '查看知识点及先修关系', icon: Collection, to: '/workspace/study/knowledge' },
  { title: '课程中心', detail: '阅读章节与学习资料', icon: Notebook, to: '/workspace/study/courses' },
  { title: '推荐练习', detail: '按薄弱知识点找题', icon: Aim, to: '/workspace/practice/recommend' },
  { title: 'AI 导师', detail: '针对卡住的步骤提问', icon: ChatLineRound, to: '/workspace/assistant/tutor' }
]

async function fetchData() {
  loading.value = true
  loadError.value = false
  const [statusResult, pathResult] = await Promise.allSettled([
    axios.get('/api/assessment/status'),
    axios.get('/api/path/my')
  ])

  if (pathResult.status === 'fulfilled' && pathResult.value.data.code === 0) {
    path.value = pathResult.value.data.data
  } else {
    loadError.value = true
  }

  if (statusResult.status === 'fulfilled' && statusResult.value.data.code === 0) {
    status.value = statusResult.value.data.data
    if (status.value?.hasFinishedAssessment) {
      try {
        const res = await axios.get('/api/assessment/result', { params: { recordId: 'latest' } })
        if (res.data.code === 0) summary.value = res.data.data
      } catch {
        // 路线和常用入口仍然可用。
      }
    } else {
      summary.value = null
    }
  } else {
    loadError.value = true
  }
  loading.value = false
}

const levelText = (level) => ({ L1: '入门', L2: '进阶', L3: '熟练' }[level] || level)
onActivated(fetchData)
</script>

<template>
  <div class="home-page" :aria-busy="loading">
    <section class="next-task" aria-labelledby="next-task-title">
      <div class="task-copy">
        <span class="task-label">{{ nextNode ? '接下来学习' : '学习起点' }}</span>
        <h2 id="next-task-title">{{ nextTask.title }}</h2>
        <p>{{ nextTask.detail }}</p>
        <RouterLink :to="nextTask.to" class="task-action">
          {{ nextTask.label }} <el-icon><ArrowRight /></el-icon>
        </RouterLink>
      </div>
      <div class="task-visual">
        <img :src="workspaceArt" alt="" width="1536" height="1024" />
      </div>
    </section>

    <div v-if="loadError" class="overview-warning" role="status">
      <span>学习数据暂时加载失败，仍可使用下方入口。</span>
      <el-button link type="primary" @click="fetchData">重新加载</el-button>
    </div>

    <div class="home-columns">
      <section class="route-summary" aria-labelledby="route-summary-title">
        <div class="section-bar">
          <div>
            <h3 id="route-summary-title">学习路线</h3>
            <p v-if="path">{{ path.language }}<template v-if="path.target"> / {{ path.target }}</template></p>
          </div>
          <RouterLink to="/workspace/roadmap" class="text-link">查看路线 <el-icon><ArrowRight /></el-icon></RouterLink>
        </div>

        <el-skeleton v-if="loading && !path" :rows="3" animated />
        <template v-else-if="nodes.length">
          <div class="route-progress">
            <span>已完成 <strong>{{ completed }} / {{ nodes.length }}</strong> 个节点</span>
            <strong class="percent">{{ path.progress ?? 0 }}%</strong>
          </div>
          <el-progress :percentage="path.progress ?? 0" :stroke-width="6" :show-text="false" />
          <ol class="route-preview">
            <li v-for="node in pathPreview" :key="node.id">
              <span class="route-node-number" :class="{ 'is-next': node.id === nextNode?.id }">{{ node.sequence }}</span>
              <span class="route-node-name">{{ node.nodeName }}</span>
              <span class="route-node-status" :class="{ 'is-done': node.status === 2 }">
                {{ node.status === 2 ? '已完成' : (node.status === 1 ? '学习中' : '待学习') }}
              </span>
            </li>
          </ol>
        </template>
        <p v-else class="section-empty">完成能力测评后，可以在这里查看学习路线和进度。</p>
      </section>

      <section class="ability-summary" aria-labelledby="ability-summary-title">
        <div class="section-bar">
          <div><h3 id="ability-summary-title">能力概览</h3></div>
          <RouterLink to="/workspace/ability/profile" class="text-link">查看画像 <el-icon><ArrowRight /></el-icon></RouterLink>
        </div>
        <el-skeleton v-if="loading && !summary" :rows="2" animated />
        <template v-else-if="summary">
          <div class="assessment-score">
            <strong>{{ summary.totalScore }}</strong>
            <span>最近测评得分</span>
          </div>
          <ul v-if="summary.skills?.length" class="skill-list">
            <li v-for="skill in summary.skills.slice(0, 4)" :key="skill.tag">
              <span>{{ skill.name }}</span>
              <span>{{ levelText(skill.level) }}</span>
            </li>
          </ul>
        </template>
        <p v-else class="section-empty">测评完成后，这里会显示得分和当前的能力水平。</p>
      </section>
    </div>

    <section class="shortcut-section" aria-labelledby="shortcut-title">
      <div class="section-bar">
        <h3 id="shortcut-title">常用入口</h3>
      </div>
      <div class="shortcut-grid">
        <RouterLink v-for="item in shortcuts" :key="item.to" :to="item.to" class="shortcut-link">
          <span class="shortcut-icon"><el-icon><component :is="item.icon" /></el-icon></span>
          <span class="shortcut-content">
            <strong>{{ item.title }}</strong>
            <span>{{ item.detail }}</span>
          </span>
          <el-icon class="shortcut-arrow"><ArrowRight /></el-icon>
        </RouterLink>
      </div>
    </section>
  </div>
</template>

<style scoped>
.home-page {
  display: grid;
  gap: 24px;
  max-width: 1410px;
  padding-bottom: max(80px, var(--tutor-page-pad));
}

.next-task {
  display: grid;
  grid-template-columns: minmax(0, 1.12fr) minmax(0, 1fr);
  min-height: 280px;
  overflow: hidden;
  isolation: isolate;
  border-radius: 18px;
  background: #0d223c;
  color: #ffffff;
}

.task-copy {
  position: relative;
  z-index: 1;
  align-self: center;
  padding: clamp(23px, 3.4vw, 44px);
}

.task-label { color: #b4c8e3; font-size: 13px; font-weight: 650; }

.task-copy h2 {
  margin: 9px 0 11px;
  font-size: clamp(26px, 3.05vw, 44px);
  font-weight: 750;
  letter-spacing: -.045em;
  line-height: 1.16;
  overflow-wrap: anywhere;
}

.task-copy p {
  display: -webkit-box;
  max-width: 32em;
  margin: 0 0 25px;
  overflow: hidden;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  color: #d6e3f4;
  line-height: 1.7;
}

.task-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 42px;
  padding: 0 15px;
  border-radius: 8px;
  background: #ffffff;
  color: var(--tutor-navy);
  font-weight: 750;
  text-decoration: none;
}

.task-action:hover { background: #e9f0fa; }

.task-visual {
  position: relative;
  min-width: 0;
}

.task-visual img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 61% 55%;
}

.task-visual::after {
  position: absolute;
  inset: 0;
  content: "";
  background: linear-gradient(90deg, #0d223c, transparent 22%);
  pointer-events: none;
}

.overview-warning {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 16px;
  padding: 9px 13px;
  border: 1px solid var(--tutor-border);
  border-radius: 8px;
  color: var(--tutor-muted);
  background: var(--tutor-surface);
}

.home-columns {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr);
  gap: 20px;
}

.route-summary, .ability-summary {
  min-width: 0;
  padding: clamp(17px, 2vw, 24px);
  border: 1px solid var(--tutor-border);
  border-radius: var(--tutor-radius);
  background: var(--tutor-surface);
}

.section-bar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 16px;
}

.section-bar h3 { margin: 0; font-size: 18px; font-weight: 750; }
.section-bar p { margin: 4px 0 0; color: var(--tutor-muted); font-size: 13px; }

.text-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border-radius: 4px;
  color: var(--tutor-primary);
  font-size: 13px;
  font-weight: 650;
  text-decoration: none;
  white-space: nowrap;
}

.text-link:hover { text-decoration: underline; }

.route-progress {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
  color: var(--tutor-muted);
  font-size: 13px;
}

.route-progress strong { color: var(--tutor-primary); }
.percent, .route-node-number { font-variant-numeric: tabular-nums; }

.route-preview, .skill-list { list-style: none; padding: 0; margin: 13px 0 0; }

.route-preview li, .skill-list li {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 9px;
  min-height: 37px;
  border-bottom: 1px solid #edf1f6;
  font-size: 13px;
}

.route-preview li:last-child, .skill-list li:last-child { border-bottom: 0; }

.route-node-number {
  display: grid;
  place-items: center;
  width: 23px;
  height: 23px;
  border-radius: 100%;
  background: var(--tutor-paper);
  color: var(--tutor-muted);
  font-size: 11px;
  font-weight: 700;
}

.route-node-number.is-next { background: var(--tutor-primary); color: #ffffff; }
.route-node-name { overflow-wrap: anywhere; }
.route-node-status, .skill-list li span:last-child { color: var(--tutor-muted); font-size: 12px; }
.route-node-status.is-done { color: var(--tutor-success); }
.skill-list li { grid-template-columns: minmax(0, 1fr) auto; }

.assessment-score {
  display: flex;
  align-items: baseline;
  gap: 10px;
  color: var(--tutor-muted);
  font-size: 13px;
}

.assessment-score strong { color: var(--tutor-ink); font-size: 31px; font-variant-numeric: tabular-nums; }
.section-empty { margin: 0; color: var(--tutor-muted); line-height: 1.7; }

.shortcut-section .section-bar { margin-bottom: 9px; }
.shortcut-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }

.shortcut-link {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
  min-width: 0;
  padding: 13px;
  border: 1px solid var(--tutor-border);
  border-radius: 10px;
  color: var(--tutor-ink);
  background: var(--tutor-surface);
  text-decoration: none;
}

.shortcut-link:hover { border-color: #a5b9de; background: #f8faff; }
.shortcut-icon { display: grid; place-items: center; color: var(--tutor-primary); font-size: 20px; }
.shortcut-content { display: grid; gap: 3px; }
.shortcut-content strong { font-size: 14px; }
.shortcut-content > span { color: var(--tutor-muted); font-size: 12px; }
.shortcut-arrow { color: var(--tutor-muted); }

@media (max-width: 1130px) {
  .shortcut-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 690px) {
  .home-page { gap: 16px; }
  .home-columns { grid-template-columns: 1fr; gap: 12px; }
  .next-task { grid-template-columns: minmax(0, 1fr); position: relative; min-height: 238px; }
  .task-visual { position: absolute; inset: 0 0 0 37%; opacity: .41; }
  .task-visual::after { background: linear-gradient(90deg, #0d223c 4%, transparent 72%); }
  .task-copy { padding: 22px; }
  .task-copy p { max-width: 22em; font-size: 13px; }
}

@media (max-width: 380px) {
  .shortcut-grid { grid-template-columns: 1fr; }
}
</style>

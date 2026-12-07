<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { ArrowLeft, VideoCamera, Document, Link, VideoPlay } from '@element-plus/icons-vue'
import KnowledgeGraph from './components/KnowledgeGraph.vue'

const route = useRoute()
const router = useRouter()

const detail = ref(null)
const loading = ref(true)
const notFound = ref(false)
// 关联编程题（阶段5：problem_knowledge 多对多）
const problems = ref([])

const load = async () => {
  loading.value = true
  notFound.value = false
  detail.value = null
  problems.value = []
  try {
    const res = await axios.get(`/api/knowledge/point/${route.params.id}`)
    if (res.data.code === 0) {
      detail.value = res.data.data
    } else if (res.data.code === 40400) {
      notFound.value = true
    } else {
      ElMessage.error(res.data.message || '知识点加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接知识体系服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
  // 关联编程题独立加载，失败不阻断详情
  axios.get(`/api/knowledge/point/${route.params.id}/problems`)
      .then(res => {
        if (res.data.code === 0) {
          problems.value = res.data.data || []
        }
      })
      .catch(() => {})
}
// keep-alive 的 :key=fullPath 保证换 id 重建实例，onMounted 每次都会执行
onMounted(load)

// 依赖关系图数据
const graphNodes = computed(() => {
  if (!detail.value) return []
  const d = detail.value
  const nodes = [{ id: d.id, name: d.name, category: 'current' }]
  d.prerequisites.forEach(p => nodes.push({ id: p.pointId, name: p.name, category: 'prereq' }))
  d.nextPoints.forEach(p => nodes.push({ id: p.pointId, name: p.name, category: 'next' }))
  d.related.forEach(p => nodes.push({ id: p.pointId, name: p.name, category: 'related' }))
  return nodes
})
const graphLinks = computed(() => {
  if (!detail.value) return []
  const d = detail.value
  const links = []
  d.prerequisites.forEach(p => links.push({ source: p.pointId, target: d.id, relationType: 'prerequisite' }))
  d.nextPoints.forEach(p => links.push({ source: d.id, target: p.pointId, relationType: 'prerequisite' }))
  d.related.forEach(p => links.push({ source: d.id, target: p.pointId, relationType: 'related' }))
  return links
})

const hasGraph = computed(() => graphNodes.value.length > 1)

const difficultyType = (d) => d === 'easy' ? 'success' : (d === 'hard' ? 'danger' : 'warning')
const difficultyText = (d) => d === 'easy' ? '入门' : (d === 'hard' ? '困难' : '中等')
const levelType = (level) => level === 'L3' ? 'success' : (level === 'L2' ? 'primary' : 'info')
const levelText = (level) => level === 'L3' ? '熟练' : (level === 'L2' ? '进阶' : '入门')

const resourceIcon = (type) => type === 'video' ? VideoCamera : (type === 'pdf' ? Document : (type === 'article' ? Document : Link))

const fromRoadmap = computed(() => route.query.from === 'roadmap')
const goPoint = (id) => router.push({ name: 'KnowledgePointDetail', params: { id },
  query: fromRoadmap.value ? { from: 'roadmap' } : {} })
const goBack = () => router.push(fromRoadmap.value ? { name: 'Roadmap' } : '/workspace/study/knowledge')
const goChapter = (ch) => router.push({ path: '/workspace/study/courses', query: { course: ch.courseId, chapter: ch.chapterId } })
const goProblem = (id) => router.push({ name: 'ProblemDetail', params: { id },
  query: fromRoadmap.value ? { from: 'roadmap', language: detail.value?.languageName } : {} })

const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'
</script>

<template>
  <div class="point-detail-page">
    <el-skeleton v-if="loading" :rows="10" animated />

    <!-- 不存在兜底 -->
    <div v-else-if="notFound" class="error-card">
      <el-empty description="知识点不存在或已下架" />
      <div class="error-actions">
        <el-button :icon="ArrowLeft" @click="goBack">{{ fromRoadmap ? '返回学习路线' : '返回知识体系' }}</el-button>
      </div>
    </div>

    <template v-else-if="detail">
      <!-- 面包屑 -->
      <el-breadcrumb separator="/" class="breadcrumb">
        <el-breadcrumb-item v-if="fromRoadmap" :to="{ name: 'Roadmap' }">返回学习路线</el-breadcrumb-item>
        <el-breadcrumb-item v-else :to="{ path: '/workspace/study/knowledge' }">知识体系</el-breadcrumb-item>
        <el-breadcrumb-item v-if="detail.languageName">{{ detail.languageName }}</el-breadcrumb-item>
        <el-breadcrumb-item v-if="detail.categoryName">{{ detail.categoryName }}</el-breadcrumb-item>
        <el-breadcrumb-item>{{ detail.name }}</el-breadcrumb-item>
      </el-breadcrumb>

      <!-- 头部卡：基本信息 + 掌握度 -->
      <div class="head-card">
        <div class="head-main">
          <h2 class="head-name">{{ detail.name }}</h2>
          <div class="head-meta">
            <span class="head-tag">{{ detail.tag }}</span>
            <el-tag size="small" :type="difficultyType(detail.difficulty)" effect="plain">
              {{ difficultyText(detail.difficulty) }}
            </el-tag>
          </div>
          <p v-if="detail.description" class="head-desc">{{ detail.description }}</p>
        </div>
        <div v-if="detail.mastery" class="head-mastery">
          <div class="mastery-label">我的掌握度</div>
          <div class="mastery-row">
            <span class="mastery-num" :class="{ 'mastery-num--high': detail.mastery.masteryLevel >= 70 }">
              {{ detail.mastery.masteryLevel }}
            </span>
            <el-tag size="small" :type="levelType(detail.mastery.level)">{{ levelText(detail.mastery.level) }}</el-tag>
          </div>
          <div class="mastery-counts">
            答对 {{ detail.mastery.correctCount }} · 答错 {{ detail.mastery.wrongCount }}
          </div>
          <el-progress
              :percentage="detail.mastery.masteryLevel"
              :stroke-width="8"
              :color="detail.mastery.masteryLevel >= 70 ? '#22c55e' : (detail.mastery.masteryLevel >= 40 ? '#3b82f6' : '#f59e0b')"
          />
        </div>
        <div v-else class="head-mastery head-mastery--empty">
          <div class="mastery-label">我的掌握度</div>
          <span class="mastery-empty-text">尚未测评该知识点</span>
        </div>
      </div>

      <!-- 依赖关系卡 -->
      <div class="section-card">
        <h3 class="section-title">依赖关系</h3>
        <KnowledgeGraph
            v-if="hasGraph"
            :nodes="graphNodes"
            :links="graphLinks"
            height="320px"
        />
        <el-empty v-else description="该知识点暂无依赖关系" :image-size="70" />
        <div class="relation-lists">
          <div class="relation-col">
            <div class="relation-col-title">前置知识点</div>
            <div v-if="detail.prerequisites.length" class="relation-items">
              <div
                  v-for="p in detail.prerequisites"
                  :key="p.pointId"
                  class="relation-item"
                  @click="goPoint(p.pointId)"
              >{{ p.name }}</div>
            </div>
            <div v-else class="relation-empty">无</div>
          </div>
          <div class="relation-col">
            <div class="relation-col-title">后继知识点</div>
            <div v-if="detail.nextPoints.length" class="relation-items">
              <div
                  v-for="p in detail.nextPoints"
                  :key="p.pointId"
                  class="relation-item relation-item--next"
                  @click="goPoint(p.pointId)"
              >{{ p.name }}</div>
            </div>
            <div v-else class="relation-empty">无</div>
          </div>
          <div class="relation-col">
            <div class="relation-col-title">相关知识点</div>
            <div v-if="detail.related.length" class="relation-items">
              <div
                  v-for="p in detail.related"
                  :key="p.pointId"
                  class="relation-item relation-item--related"
                  @click="goPoint(p.pointId)"
              >{{ p.name }}</div>
            </div>
            <div v-else class="relation-empty">无</div>
          </div>
        </div>
      </div>

      <!-- 学习资源卡 -->
      <div class="section-card">
        <h3 class="section-title">学习资源</h3>
        <div v-if="detail.resources.length" class="resource-list">
          <a
              v-for="res in detail.resources"
              :key="res.id"
              class="resource-item"
              :href="res.url"
              target="_blank"
              rel="noopener"
          >
            <el-icon class="resource-icon" :size="18"><component :is="resourceIcon(res.type)" /></el-icon>
            <div class="resource-body">
              <div class="resource-title">{{ res.title }}</div>
              <div v-if="res.description" class="resource-desc">{{ res.description }}</div>
            </div>
            <el-tag size="small" effect="plain" class="resource-type">{{ res.type }}</el-tag>
          </a>
        </div>
        <el-empty v-else description="暂无学习资源" :image-size="70" />
      </div>

      <!-- 关联课程章节卡 -->
      <div class="section-card">
        <h3 class="section-title">关联课程章节</h3>
        <div v-if="detail.courseChapters.length" class="chapter-list">
          <div
              v-for="ch in detail.courseChapters"
              :key="ch.chapterId"
              class="chapter-item"
              @click="goChapter(ch)"
          >
            <el-icon class="chapter-icon" :size="16"><VideoPlay /></el-icon>
            <span class="chapter-course">{{ ch.courseTitle }}</span>
            <span class="chapter-sep">·</span>
            <span class="chapter-title">第{{ ch.sequence }}章 {{ ch.chapterTitle }}</span>
            <el-icon class="chapter-arrow" :size="14"><ArrowLeft style="transform: rotate(180deg)" /></el-icon>
          </div>
        </div>
        <el-empty v-else description="暂无关联课程章节" :image-size="70" />
      </div>

      <!-- 关联编程题卡（阶段5：problem_knowledge） -->
      <div class="section-card" v-if="problems.length">
        <h3 class="section-title">关联编程题</h3>
        <div class="problem-list">
          <div
              v-for="p in problems"
              :key="p.id"
              class="problem-item"
              @click="goProblem(p.id)"
          >
            <div class="problem-title">{{ p.title }}</div>
            <el-tag size="small" effect="plain" :type="difficultyType(p.difficulty)">{{ difficultyText(p.difficulty) }}</el-tag>
            <span v-if="p.tags" class="problem-tags">{{ p.tags }}</span>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.point-detail-page {
  padding: 24px;
  max-width: 1000px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.breadcrumb {
  font-size: 13px;
}

.error-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 32px;
}

.error-actions {
  display: flex;
  justify-content: center;
}

.head-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 24px;
  display: flex;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
}

.head-main {
  flex: 1;
  min-width: 260px;
}

.head-name {
  margin: 0 0 10px;
  font-size: 22px;
  color: #0f172a;
}

.head-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.head-tag {
  font-size: 12px;
  color: #94a3b8;
  background: #f8fafc;
  border-radius: 6px;
  padding: 3px 8px;
  font-family: monospace;
}

.head-desc {
  margin: 0;
  font-size: 14px;
  color: #475569;
  line-height: 1.7;
}

.head-mastery {
  width: 260px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.head-mastery--empty {
  justify-content: center;
}

.mastery-label {
  font-size: 13px;
  color: #64748b;
}

.mastery-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.mastery-num {
  font-size: 30px;
  font-weight: bold;
  color: #3b82f6;
}

.mastery-num--high {
  color: #22c55e;
}

.mastery-counts {
  font-size: 12px;
  color: #94a3b8;
}

.mastery-empty-text {
  font-size: 13px;
  color: #94a3b8;
}

.section-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 20px 24px;
}

.section-title {
  margin: 0 0 14px;
  font-size: 16px;
  color: #0f172a;
}

.relation-lists {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  margin-top: 14px;
}

.relation-col-title {
  font-size: 13px;
  color: #64748b;
  margin-bottom: 8px;
}

.relation-items {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.relation-item {
  font-size: 13px;
  color: #1e40af;
  background: #eff6ff;
  border: 1px solid #dbeafe;
  border-radius: 8px;
  padding: 7px 10px;
  cursor: pointer;
  transition: border-color 0.15s ease;
}

.relation-item:hover {
  border-color: #3b82f6;
}

.relation-item--next {
  color: #1e3a8a;
  background: #f8fafc;
  border-color: #e2e8f0;
}

.relation-item--related {
  color: #92400e;
  background: #fffbeb;
  border-color: #fde68a;
}

.relation-empty {
  font-size: 13px;
  color: #cbd5e1;
}

.resource-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.resource-item {
  display: flex;
  align-items: center;
  gap: 12px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 12px 14px;
  text-decoration: none;
  transition: border-color 0.15s ease;
}

.resource-item:hover {
  border-color: #3b82f6;
}

.resource-icon {
  color: #3b82f6;
  flex-shrink: 0;
}

.resource-body {
  flex: 1;
  min-width: 0;
}

.resource-title {
  font-size: 14px;
  color: #0f172a;
}

.resource-desc {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chapter-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.chapter-item {
  display: flex;
  align-items: center;
  gap: 8px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 11px 14px;
  cursor: pointer;
  transition: border-color 0.15s ease;
}

.chapter-item:hover {
  border-color: #3b82f6;
}

.chapter-icon {
  color: #3b82f6;
  flex-shrink: 0;
}

.chapter-course {
  font-size: 13px;
  color: #64748b;
  flex-shrink: 0;
}

.chapter-sep {
  color: #cbd5e1;
}

.chapter-title {
  font-size: 14px;
  color: #0f172a;
  flex: 1;
}

.chapter-arrow {
  color: #94a3b8;
}

.problem-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.problem-item {
  display: flex;
  align-items: center;
  gap: 10px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 11px 14px;
  cursor: pointer;
  transition: border-color 0.15s ease;
}

.problem-item:hover {
  border-color: #3b82f6;
}

.problem-title {
  font-size: 14px;
  color: #0f172a;
  flex: 1;
}

.problem-tags {
  font-size: 12px;
  color: #94a3b8;
}
</style>

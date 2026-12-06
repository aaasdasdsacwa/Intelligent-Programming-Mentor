<script setup>
import { ref, computed, onMounted, onActivated } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { marked } from 'marked'
import { ArrowLeft, Notebook } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()

const courses = ref([])
const detail = ref(null)
const currentChapterId = ref(null)
const loading = ref(true)
const detailLoading = ref(false)

// list / detail 双态（不改路由：detail 通过 query.course 深链）
const view = ref('list')

const loadList = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/courses')
    if (res.data.code === 0) {
      courses.value = res.data.data || []
    } else {
      ElMessage.error(res.data.message || '课程列表加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接课程服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}

const loadDetail = async (courseId) => {
  detailLoading.value = true
  detail.value = null
  try {
    const res = await axios.get(`/api/courses/${courseId}`)
    if (res.data.code === 0) {
      detail.value = res.data.data
      // 深链章节定位（?chapter=N）
      const chapterQuery = Number(route.query.chapter)
      const first = res.data.data.chapters?.[0]
      currentChapterId.value = (chapterQuery && res.data.data.chapters.some(c => c.id === chapterQuery))
          ? chapterQuery
          : (first ? first.id : null)
    } else if (res.data.code === 40400) {
      ElMessage.warning('课程不存在')
      backToList()
    } else {
      ElMessage.error(res.data.message || '课程详情加载失败')
      backToList()
    }
  } catch (err) {
    ElMessage.error('无法连接课程服务，请确认后端已启动')
    backToList()
  } finally {
    detailLoading.value = false
  }
}

// keep-alive 下每次进入页面重读 query 状态（:key=fullPath 保证带 query 深链为独立实例）
const init = () => {
  const courseQuery = route.query.course
  if (courseQuery) {
    view.value = 'detail'
    loadDetail(Number(courseQuery))
  } else {
    view.value = 'list'
    loadList()
  }
}
onActivated(init)

// 学习会话埋点：进入课程中心
onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'knowledge' }).catch(() => {})
})

const currentChapter = computed(() =>
    (detail.value?.chapters || []).find(c => c.id === currentChapterId.value))

const renderedContent = computed(() => {
  const ch = currentChapter.value
  if (!ch || !ch.content) return ''
  // 内容为管理员手工种子（非用户输入），marked 渲染为 HTML
  return marked.parse(ch.content)
})

const openDetail = (courseId) => {
  router.replace({ path: '/workspace/study/courses', query: { course: courseId } })
  view.value = 'detail'
  loadDetail(courseId)
}

const selectChapter = (ch) => {
  currentChapterId.value = ch.id
  // 同步 query 便于刷新后仍定位到该章节
  router.replace({ path: '/workspace/study/courses', query: { course: detail.value.id, chapter: ch.id } })
}

const backToList = () => {
  router.replace({ path: '/workspace/study/courses' })
  view.value = 'list'
}

const difficultyText = (d) => d === 'easy' ? '入门' : (d === 'hard' ? '进阶' : '中级')
const difficultyType = (d) => d === 'easy' ? 'success' : (d === 'hard' ? 'danger' : 'warning')

// 课程封面渐变（cover 为空时兜底，5 语言各一色）
const coverStyle = (index) => ({
  background: `linear-gradient(135deg, ${['#3b82f6', '#0ea5e9', '#6366f1', '#8b5cf6', '#10b981'][index % 5]} 0%, #1e3a8a 100%)`
})
</script>

<template>
  <div class="course-page">
    <!-- 列表态 -->
    <template v-if="view === 'list'">
      <div class="page-head">
        <h2 class="page-title">课程中心</h2>
        <p class="page-desc">体系化课程与章节学习——讲义 Markdown 精讲，配套视频/文章/外链资源。</p>
      </div>

      <el-skeleton v-if="loading" :rows="6" animated />

      <div v-else-if="courses.length" class="course-grid">
        <div
            v-for="(course, index) in courses"
            :key="course.id"
            class="course-card"
            @click="openDetail(course.id)"
        >
          <div class="course-cover" :style="coverStyle(index)">
            <el-icon :size="34" color="#ffffff"><Notebook /></el-icon>
          </div>
          <div class="course-body">
            <h3 class="course-title">{{ course.title }}</h3>
            <p class="course-desc">{{ course.description }}</p>
            <div class="course-meta">
              <el-tag size="small" :type="difficultyType(course.difficulty)" effect="plain">
                {{ difficultyText(course.difficulty) }}
              </el-tag>
              <span class="course-count">{{ course.chapterCount }} 章 · {{ course.resourceCount }} 资源</span>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else description="暂无已发布课程" />
    </template>

    <!-- 详情态 -->
    <template v-else>
      <div class="detail-head">
        <el-button :icon="ArrowLeft" @click="backToList">返回课程列表</el-button>
        <h2 v-if="detail" class="detail-title">{{ detail.title }}</h2>
      </div>

      <el-skeleton v-if="detailLoading" :rows="10" animated />

      <div v-else-if="detail" class="detail-layout">
        <!-- 左：章节列表 -->
        <div class="chapter-panel">
          <div class="chapter-panel-title">章节目录</div>
          <div
              v-for="ch in detail.chapters"
              :key="ch.id"
              class="chapter-nav"
              :class="{ 'chapter-nav--active': ch.id === currentChapterId }"
              @click="selectChapter(ch)"
          >
            <span class="chapter-nav-seq">{{ ch.sequence }}</span>
            <span class="chapter-nav-title">{{ ch.title }}</span>
          </div>

          <!-- 课程资源 -->
          <div v-if="detail.resources.length" class="chapter-panel-title chapter-panel-title--res">课程资源</div>
          <a
              v-for="res in detail.resources"
              :key="res.id"
              class="res-link"
              :href="res.url"
              target="_blank"
              rel="noopener"
          >
            <span class="res-link-title">{{ res.title }}</span>
            <el-tag size="small" effect="plain">{{ res.type }}</el-tag>
          </a>
        </div>

        <!-- 右：Markdown 正文 -->
        <div class="content-panel">
          <template v-if="currentChapter">
            <div class="content-body markdown-body" v-html="renderedContent"></div>
          </template>
          <el-empty v-else description="该课程暂无章节内容" />
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.course-page {
  padding: 24px;
  max-width: 1100px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 20px;
}

.page-title {
  margin: 0 0 6px;
  font-size: 20px;
  color: var(--tutor-ink);
}

.page-desc {
  margin: 0;
  font-size: 13px;
  color: var(--tutor-muted);
}

.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 260px), 1fr));
  gap: 16px;
}

.course-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  overflow: hidden;
  cursor: pointer;
  transition: all 0.15s ease;
}

.course-card:hover {
  border-color: var(--tutor-primary);
  box-shadow: 0 4px 14px rgba(59, 130, 246, 0.14);
  transform: translateY(-2px);
}

.course-cover {
  height: 110px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.course-body {
  padding: 16px;
}

.course-title {
  margin: 0 0 8px;
  font-size: 16px;
  color: var(--tutor-ink);
}

.course-desc {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--tutor-muted);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 42px;
}

.course-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.course-count {
  font-size: 12px;
  color: #94a3b8;
}

/* 详情态 */
.detail-head {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}

.detail-title {
  margin: 0;
  font-size: 20px;
  color: var(--tutor-ink);
}

.detail-layout {
  display: grid;
  grid-template-columns: minmax(185px, 245px) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.chapter-panel {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 14px 12px;
  position: sticky;
  top: 24px;
}

.chapter-panel-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--tutor-ink);
  padding: 6px 8px 10px;
}

.chapter-panel-title--res {
  margin-top: 14px;
  border-top: 1px solid #f1f5f9;
  padding-top: 14px;
}

.chapter-nav {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.12s ease;
}

.chapter-nav:hover {
  background: #f8fafc;
}

.chapter-nav--active {
  background: #eff6ff;
}

.chapter-nav-seq {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  background: #f1f5f9;
  color: var(--tutor-muted);
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.chapter-nav--active .chapter-nav-seq {
  background: #3b82f6;
  color: #fff;
}

.chapter-nav-title {
  font-size: 13px;
  color: #334155;
}

.chapter-nav--active .chapter-nav-title {
  color: #1d4ed8;
  font-weight: 500;
}

.res-link {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  text-decoration: none;
  transition: background 0.12s ease;
}

.res-link:hover {
  background: #f8fafc;
}

.res-link-title {
  font-size: 12px;
  color: var(--tutor-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.content-panel {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 28px 32px;
  min-height: 480px;
}

/* Markdown 正文排版（marked 输出） */
.markdown-body :deep(h1) {
  font-size: 22px;
  color: var(--tutor-ink);
  margin: 0 0 16px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f1f5f9;
}

.markdown-body :deep(h2) {
  font-size: 17px;
  color: var(--tutor-ink);
  margin: 24px 0 10px;
}

.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  font-size: 15px;
  color: #1e293b;
  margin: 18px 0 8px;
}

.markdown-body :deep(p),
.markdown-body :deep(li) {
  font-size: 14px;
  color: #334155;
  line-height: 1.8;
}

.markdown-body :deep(code) {
  background: #f1f5f9;
  color: #be185d;
  border-radius: 4px;
  padding: 2px 6px;
  font-size: 13px;
  font-family: Consolas, Monaco, 'Courier New', monospace;
}

.markdown-body :deep(pre) {
  background: #f8fafc;
  border: 1px solid var(--tutor-border);
  border-radius: 10px;
  padding: 14px 16px;
  overflow: auto;
}

.markdown-body :deep(pre code) {
  background: transparent;
  color: #334155;
  padding: 0;
  font-size: 13px;
  line-height: 1.7;
}

.markdown-body :deep(table) {
  border-collapse: collapse;
  margin: 12px 0;
  font-size: 13px;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--tutor-border);
  padding: 8px 14px;
  color: #334155;
}

.markdown-body :deep(th) {
  background: #f8fafc;
  color: var(--tutor-ink);
  font-weight: 600;
}

.markdown-body :deep(blockquote) {
  margin: 12px 0;
  padding: 10px 16px;
  border-left: 3px solid #3b82f6;
  background: #f8fafc;
  border-radius: 0 8px 8px 0;
}

.markdown-body :deep(blockquote p) {
  margin: 0;
  color: #475569;
}

@media (max-width: 990px) {
  .detail-layout { grid-template-columns: minmax(0, 1fr); gap: 14px; }
  .chapter-panel { position: static; max-height: 330px; overflow: auto; }
  .detail-head { flex-wrap: wrap; }
}

@media (max-width: 520px) {
  .course-meta { flex-wrap: wrap; gap: 8px; }
  .course-grid { gap: 12px; }
}

</style>

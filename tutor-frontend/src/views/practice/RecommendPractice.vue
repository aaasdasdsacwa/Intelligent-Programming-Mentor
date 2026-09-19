<script setup>
import { ref, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { Document, Link, VideoCamera, VideoPlay, Reading } from '@element-plus/icons-vue'

const router = useRouter()

// 推荐总览：{hasAssessment, latestAssessmentLanguage, strongCount, weakPoints[], courses[]}
const overview = ref(null)
const loading = ref(true)

const load = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/recommend/overview')
    if (res.data.code === 0) {
      overview.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '推荐数据加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接推荐服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}
onActivated(load)

const hasData = () => overview.value && overview.value.hasAssessment

const resourceIcon = (type) => type === 'video' ? VideoCamera : (type === 'pdf' ? Document : (type === 'article' ? Document : Link))

const levelType = (level) => level === 'L3' ? 'success' : (level === 'L2' ? 'primary' : 'info')
const levelText = (level) => level === 'L3' ? '熟练' : (level === 'L2' ? '进阶' : '入门')

const goAssessment = () => router.push('/workspace/ability/assessment')
const goPoint = (id) => router.push(`/workspace/study/point/${id}`)
const goCourse = (courseId) => router.push({ path: '/workspace/study/courses', query: { course: courseId } })
const goChapter = (ch) => router.push({ path: '/workspace/study/courses', query: { course: ch.courseId, chapter: ch.chapterId } })
const goProblem = (id) => router.push(`/problems/${id}`)
const goProblemList = () => router.push('/workspace/coding/problems')

// 学习会话埋点
onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'practice' }).catch(() => {})
})
</script>

<template>
  <div class="recommend-page">
    <div class="page-head">
      <h2 class="page-title">推荐练习</h2>
      <p class="page-desc">基于能力画像与知识点掌握度的个性化推荐——薄弱知识点优先巩固，附推荐理由。</p>
    </div>

    <el-skeleton v-if="loading" :rows="8" animated />

    <!-- 空态：未测评 -->
    <div v-else-if="!hasData()" class="empty-card">
      <el-empty description="完成能力测评后，系统将根据你的知识点掌握度生成个性化推荐" />
      <div class="empty-actions">
        <el-button type="primary" @click="goAssessment">去完成能力测评</el-button>
      </div>
    </div>

    <template v-else>
      <!-- 顶部统计条 -->
      <div class="stats-bar">
        <div class="stat-item">
          <span class="stat-num">{{ overview.strongCount }}</span>
          <span class="stat-label">已掌握知识点</span>
        </div>
        <div class="stat-item">
          <span class="stat-num">{{ overview.weakPoints.length }}</span>
          <span class="stat-label">待巩固薄弱点</span>
        </div>
        <div class="stat-item">
          <span class="stat-num">{{ overview.courses.length }}</span>
          <span class="stat-label">推荐课程</span>
        </div>
      </div>

      <!-- 区块1：薄弱知识点 -->
      <div class="section-card" v-if="overview.weakPoints.length">
        <h3 class="section-title">🎯 薄弱知识点巩固</h3>
        <div class="weak-list">
          <div v-for="wp in overview.weakPoints" :key="wp.pointId" class="weak-item">
            <div class="weak-head">
              <div class="weak-info">
                <span class="weak-name" @click="goPoint(wp.pointId)">{{ wp.name }}</span>
                <span class="weak-tag">{{ wp.tag }}</span>
                <el-tag size="small" :type="levelType(wp.level)" effect="plain">{{ levelText(wp.level) }}</el-tag>
              </div>
              <div class="weak-mastery">
                <span class="weak-num">{{ wp.masteryLevel }}</span>
                <span class="weak-unit">/100</span>
              </div>
            </div>
            <el-progress
                :percentage="wp.masteryLevel"
                :stroke-width="8"
                :color="wp.masteryLevel >= 70 ? '#22c55e' : (wp.masteryLevel >= 40 ? '#3b82f6' : '#ef4444')"
                class="weak-progress"
            />

            <div class="weak-detail">
              <!-- 学习资源 -->
              <div v-if="wp.resources.length" class="detail-block">
                <div class="detail-label">📚 学习资源</div>
                <a
                    v-for="res in wp.resources"
                    :key="res.id"
                    class="resource-item"
                    :href="res.url"
                    target="_blank"
                    rel="noopener"
                >
                  <el-icon :size="14"><component :is="resourceIcon(res.type)" /></el-icon>
                  <span class="resource-title">{{ res.title }}</span>
                  <el-tag size="small" effect="plain">{{ res.type }}</el-tag>
                </a>
              </div>

              <!-- 课程章节 -->
              <div v-if="wp.courseChapters.length" class="detail-block">
                <div class="detail-label">📖 关联课程章节</div>
                <div
                    v-for="ch in wp.courseChapters"
                    :key="ch.chapterId"
                    class="chapter-item"
                    @click="goChapter(ch)"
                >
                  <el-icon :size="14"><VideoPlay /></el-icon>
                  <span class="chapter-title">{{ ch.courseTitle }} · 第{{ ch.sequence }}章 {{ ch.chapterTitle }}</span>
                </div>
              </div>

              <!-- 匹配编程题 -->
              <div v-if="wp.problems.length" class="detail-block">
                <div class="detail-label">💻 推荐编程题</div>
                <div
                    v-for="p in wp.problems"
                    :key="p.id"
                    class="problem-item"
                    @click="goProblem(p.id)"
                >
                  <div class="problem-main">
                    <span class="problem-title">{{ p.title }}</span>
                    <el-tag size="small" effect="plain" :type="p.difficulty === 'easy' ? 'success' : (p.difficulty === 'hard' ? 'danger' : 'warning')">
                      {{ p.difficulty }}
                    </el-tag>
                    <span class="problem-match">标签：{{ p.matchTag }}</span>
                  </div>
                  <div class="problem-reason">{{ p.reason }}</div>
                </div>
              </div>
              <div v-else class="detail-block">
                <div class="detail-label">💻 推荐编程题</div>
                <div class="problem-empty" @click="goProblemList">暂无匹配题目，可前往题库中心练习</div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 区块2：推荐课程 -->
      <div class="section-card" v-if="overview.courses.length">
        <h3 class="section-title">📕 推荐课程</h3>
        <div class="course-grid">
          <div
              v-for="course in overview.courses"
              :key="course.courseId"
              class="course-card"
              @click="goCourse(course.courseId)"
          >
            <div class="course-card-head">
              <el-icon :size="18" class="course-icon"><Reading /></el-icon>
              <span class="course-title">{{ course.title }}</span>
            </div>
            <div class="course-meta">{{ course.chapterCount }} 章 · 覆盖 {{ course.matchedWeakCount }} 个薄弱点</div>
            <div class="course-reason">{{ course.reason }}</div>
          </div>
        </div>
      </div>

      <!-- 全部掌握：正向反馈 -->
      <div v-if="!overview.weakPoints.length" class="section-card all-done-card">
        <el-empty description="🎉 太棒了！当前没有薄弱知识点（掌握度 < 40），保持练习即可" :image-size="90" />
      </div>
    </template>
  </div>
</template>

<style scoped>
.recommend-page {
  padding: 24px;
  max-width: 1000px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 20px;
}

.page-title {
  margin: 0 0 6px;
  font-size: 20px;
  color: #0f172a;
}

.page-desc {
  margin: 0;
  font-size: 13px;
  color: #64748b;
}

.empty-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 32px;
}

.empty-actions {
  display: flex;
  justify-content: center;
}

.stats-bar {
  display: flex;
  gap: 16px;
  margin-bottom: 16px;
}

.stat-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 14px 0;
}

.stat-num {
  font-size: 24px;
  font-weight: bold;
  color: #3b82f6;
}

.stat-label {
  font-size: 12px;
  color: #64748b;
}

.section-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 20px 24px;
  margin-bottom: 16px;
}

.section-title {
  margin: 0 0 16px;
  font-size: 16px;
  color: #0f172a;
}

.weak-list {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.weak-item {
  border: 1px solid #f1f5f9;
  border-radius: 10px;
  padding: 16px;
  background: #fafafa;
}

.weak-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.weak-info {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.weak-name {
  font-size: 15px;
  font-weight: 500;
  color: #0f172a;
  cursor: pointer;
}

.weak-name:hover {
  color: #3b82f6;
}

.weak-tag {
  font-size: 12px;
  color: #94a3b8;
  font-family: monospace;
}

.weak-mastery {
  flex-shrink: 0;
}

.weak-num {
  font-size: 22px;
  font-weight: bold;
  color: #ef4444;
}

.weak-unit {
  font-size: 12px;
  color: #94a3b8;
}

.weak-progress {
  margin-bottom: 12px;
}

.weak-detail {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.detail-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.detail-label {
  font-size: 12.5px;
  color: #64748b;
  font-weight: 500;
}

.resource-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border-radius: 8px;
  text-decoration: none;
  background: #fff;
  border: 1px solid #e2e8f0;
  transition: border-color 0.15s ease;
  max-width: 480px;
}

.resource-item:hover {
  border-color: #3b82f6;
}

.resource-title {
  flex: 1;
  font-size: 13px;
  color: #334155;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chapter-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border-radius: 8px;
  background: #eff6ff;
  border: 1px solid #dbeafe;
  cursor: pointer;
  max-width: 560px;
  transition: border-color 0.15s ease;
}

.chapter-item:hover {
  border-color: #3b82f6;
}

.chapter-title {
  font-size: 13px;
  color: #1e40af;
}

.problem-item {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  background: #fff;
  cursor: pointer;
  max-width: 560px;
  transition: border-color 0.15s ease;
}

.problem-item:hover {
  border-color: #3b82f6;
}

.problem-main {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 4px;
}

.problem-title {
  font-size: 14px;
  color: #0f172a;
  font-weight: 500;
}

.problem-match {
  font-size: 12px;
  color: #94a3b8;
}

.problem-reason {
  font-size: 12px;
  color: #64748b;
}

.problem-empty {
  font-size: 13px;
  color: #94a3b8;
  cursor: pointer;
}

.problem-empty:hover {
  color: #3b82f6;
}

.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 12px;
}

.course-card {
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.course-card:hover {
  border-color: #3b82f6;
  box-shadow: 0 2px 8px rgba(59, 130, 246, 0.12);
}

.course-card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.course-icon {
  color: #3b82f6;
}

.course-title {
  font-size: 14px;
  font-weight: 500;
  color: #0f172a;
}

.course-meta {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 6px;
}

.course-reason {
  font-size: 12px;
  color: #94a3b8;
  line-height: 1.5;
}

.all-done-card {
  text-align: center;
}
</style>

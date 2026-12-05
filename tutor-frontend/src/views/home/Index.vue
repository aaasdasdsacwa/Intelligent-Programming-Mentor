<script setup>
import { ref, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { Compass, Trophy, ArrowRight, Close, Collection, DataAnalysis, Reading } from '@element-plus/icons-vue'

const router = useRouter()

// 测评状态聚合：{hasProfile, hasFinishedAssessment, hasSkillProfile, inProgressRecordId}
const status = ref(null)
// 最近一次测评结果（能力概览卡片用）
const summary = ref(null)
const loading = ref(true)
// 「暂不」隐藏引导横幅（本地隐藏，可随时从能力中心菜单再次进入）
const bannerHidden = ref(localStorage.getItem('hide_assessment_banner') === '1')

const fetchData = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/assessment/status')
    if (res.data.code === 0) {
      status.value = res.data.data
      if (res.data.data && res.data.data.hasFinishedAssessment) {
        const r = await axios.get('/api/assessment/result?recordId=latest')
        if (r.data.code === 0) {
          summary.value = r.data.data
        }
      }
    }
  } catch (err) {
    // 后端不可用时静默，页面仅展示欢迎区
  } finally {
    loading.value = false
  }
}

const goAssessment = () => router.push('/workspace/ability/assessment')
const goProfile = () => router.push('/workspace/ability/profile')

// 学习入口（第三阶段新增）
const entryCards = [
  { key: 'knowledge', title: '知识体系', desc: '浏览 5 语言 24 主题 108 知识点与依赖关系', icon: Collection, path: '/workspace/study/knowledge' },
  { key: 'mastery', title: '知识点掌握度', desc: '掌握度热力图与明细，测评后自动生成', icon: DataAnalysis, path: '/workspace/ability/mastery' },
  { key: 'courses', title: '课程中心', desc: '体系化课程与章节讲义，配套学习资源', icon: Reading, path: '/workspace/study/courses' }
]
const goEntry = (path) => router.push(path)

const dismissBanner = () => {
  localStorage.setItem('hide_assessment_banner', '1')
  bannerHidden.value = true
}

// keep-alive 页面：仅用 onActivated 保证每次切回刷新（避免 mounted+activated 双请求）
onActivated(fetchData)
</script>

<template>
  <div class="home-page">
    <!-- 欢迎区 -->
    <div class="welcome-card">
      <div class="welcome-left">
        <h2 class="welcome-title">欢迎来到智能编程导师</h2>
        <p class="welcome-subtitle">
          AI 个性化编程学习系统：初始能力评估 → 能力画像 → 定制学习路线 → 智能练习 → 编程实践，闭环提升。
        </p>
        <div class="welcome-actions">
          <el-button type="primary" :icon="Compass" @click="goAssessment">进入能力评估</el-button>
          <el-button :icon="Trophy" @click="goProfile">查看能力画像</el-button>
        </div>
      </div>
    </div>

    <!-- 引导横幅：无画像且未隐藏时显示 -->
    <div v-if="status && !status.hasProfile && !bannerHidden" class="guide-banner">
      <div class="banner-content">
        <span class="banner-text">
          🎯 完善学习信息，开启 AI 定制学习之旅——系统将根据你的水平自适应出题，生成专属能力画像
        </span>
        <div class="banner-actions">
          <el-button type="primary" size="small" @click="goAssessment">
            立即测评
            <el-icon class="el-icon--right"><ArrowRight /></el-icon>
          </el-button>
          <el-button size="small" :icon="Close" @click="dismissBanner">暂不</el-button>
        </div>
      </div>
    </div>

    <!-- 继续测评横幅：存在进行中记录 -->
    <div v-else-if="status && status.inProgressRecordId" class="guide-banner resume-banner">
      <div class="banner-content">
        <span class="banner-text">📝 你有一份进行中的能力测评，可以继续上次的进度</span>
        <div class="banner-actions">
          <el-button type="primary" size="small" @click="goAssessment">
            继续上次测评
            <el-icon class="el-icon--right"><ArrowRight /></el-icon>
          </el-button>
        </div>
      </div>
    </div>

    <!-- 能力概览卡片：已完成测评 -->
    <div v-else-if="summary" class="overview-card">
      <div class="overview-header">
        <h3 class="overview-title">我的能力概览</h3>
        <el-button text type="primary" @click="goProfile">
          查看完整画像
          <el-icon class="el-icon--right"><ArrowRight /></el-icon>
        </el-button>
      </div>
      <div class="overview-body">
        <div class="score-block">
          <div class="score-number">{{ summary.totalScore }}</div>
          <div class="score-label">测评总分</div>
        </div>
        <el-divider direction="vertical" class="overview-divider" />
        <div class="skills-block">
          <div v-for="skill in (summary.skills || []).slice(0, 4)" :key="skill.tag" class="skill-chip">
            <span class="skill-name">{{ skill.name }}</span>
            <el-tag size="small" :type="skill.level === 'L3' ? 'success' : (skill.level === 'L2' ? 'primary' : 'info')">
              {{ skill.level }}
            </el-tag>
          </div>
        </div>
      </div>
    </div>

    <!-- 学习入口 -->
    <div class="entry-grid">
      <div
          v-for="card in entryCards"
          :key="card.key"
          class="entry-card"
          @click="goEntry(card.path)"
      >
        <el-icon class="entry-icon" :size="22"><component :is="card.icon" /></el-icon>
        <div class="entry-body">
          <div class="entry-title">{{ card.title }}</div>
          <div class="entry-desc">{{ card.desc }}</div>
        </div>
        <el-icon class="entry-arrow" :size="14"><ArrowRight /></el-icon>
      </div>
    </div>

    <el-skeleton v-if="loading" :rows="3" animated style="margin-top: 24px" />
  </div>
</template>

<style scoped>
.home-page {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.welcome-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 28px;
}

.welcome-title {
  margin: 0 0 8px;
  font-size: 22px;
  color: #0f172a;
}

.welcome-subtitle {
  margin: 0 0 20px;
  font-size: 14px;
  color: #64748b;
  line-height: 1.6;
  max-width: 640px;
}

.guide-banner {
  background: linear-gradient(135deg, #3b82f6 0%, #1d4ed8 100%);
  border-radius: 12px;
  padding: 18px 24px;
}

.guide-banner.resume-banner {
  background: linear-gradient(135deg, #0ea5e9 0%, #0369a1 100%);
}

.banner-content {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.banner-text {
  color: #fff;
  font-size: 14px;
}

.banner-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.overview-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 24px;
}

.overview-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.overview-title {
  margin: 0;
  font-size: 16px;
  color: #0f172a;
}

.overview-body {
  display: flex;
  align-items: center;
}

.score-block {
  text-align: center;
  min-width: 120px;
}

.score-number {
  font-size: 40px;
  font-weight: bold;
  color: #3b82f6;
  line-height: 1.1;
}

.score-label {
  font-size: 13px;
  color: #64748b;
}

.overview-divider {
  height: 56px;
  margin: 0 24px;
}

.skills-block {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.skill-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 8px 12px;
}

.skill-name {
  font-size: 13px;
  color: #334155;
}

.entry-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
}

.entry-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 18px;
  display: flex;
  align-items: center;
  gap: 14px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.entry-card:hover {
  border-color: #3b82f6;
  box-shadow: 0 4px 14px rgba(59, 130, 246, 0.12);
  transform: translateY(-2px);
}

.entry-icon {
  color: #3b82f6;
  background: #eff6ff;
  border-radius: 10px;
  padding: 10px;
  flex-shrink: 0;
}

.entry-body {
  flex: 1;
  min-width: 0;
}

.entry-title {
  font-size: 15px;
  font-weight: 500;
  color: #0f172a;
  margin-bottom: 4px;
}

.entry-desc {
  font-size: 12px;
  color: #64748b;
  line-height: 1.5;
}

.entry-arrow {
  color: #cbd5e1;
  flex-shrink: 0;
}
</style>

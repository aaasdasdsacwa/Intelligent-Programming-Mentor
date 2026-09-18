<script setup>
import { ref, computed, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import AbilityRadar from './components/AbilityRadar.vue'
import { Compass } from '@element-plus/icons-vue'

const router = useRouter()
const result = ref(null)
const loading = ref(true)
const noRecord = ref(false)

const levelType = (level) => {
  if (level === 'L3') return 'success'
  if (level === 'L2') return 'primary'
  return 'info'
}

const levelText = (level) => {
  if (level === 'L3') return '熟练'
  if (level === 'L2') return '进阶'
  return '入门'
}

const overallLevel = computed(() => {
  const score = result.value ? result.value.totalScore : 0
  if (score >= 70) return { level: 'L3', type: 'success' }
  if (score >= 40) return { level: 'L2', type: 'primary' }
  return { level: 'L1', type: 'info' }
})

const fetchResult = async () => {
  loading.value = true
  noRecord.value = false
  try {
    const res = await axios.get('/api/assessment/result?recordId=latest')
    if (res.data.code === 0) {
      result.value = res.data.data
    } else if (res.data.code === 40400) {
      noRecord.value = true
    } else {
      ElMessage.error(res.data.message || '获取能力画像失败')
    }
  } catch (err) {
    ElMessage.error('无法连接测评服务')
  } finally {
    loading.value = false
  }
}

// keep-alive 页面：每次切回时刷新，保证画像是最新测评结果
onActivated(fetchResult)

const goAssessment = () => router.push('/workspace/ability/assessment')
</script>

<template>
  <div class="profile-page">
    <el-skeleton v-if="loading" :rows="8" animated />

    <!-- 空状态：尚未完成测评 -->
    <div v-else-if="noRecord" class="empty-card">
      <el-empty description="你还没有完成能力测评">
        <el-button type="primary" :icon="Compass" @click="goAssessment">去测评</el-button>
      </el-empty>
    </div>

    <template v-else-if="result">
      <!-- 顶部信息卡 -->
      <div class="top-card">
        <div class="user-brief">
          <div class="brief-name">
            <el-tag :type="overallLevel.type" size="large" effect="dark">
              {{ overallLevel.level }} {{ levelText(overallLevel.level) }}
            </el-tag>
            <span class="brief-title">能力画像</span>
          </div>
          <div class="brief-meta" v-if="result.profile">
            <div class="meta-row">
              <span class="meta-label">目标方向</span>
              <span class="meta-value">{{ result.profile.targetDirection || '-' }}</span>
              <span class="meta-label">偏好语言</span>
              <span class="meta-value">{{ result.profile.preferredLanguage || '-' }}</span>
              <span class="meta-label">当前水平</span>
              <span class="meta-value">{{ result.profile.currentLevel || '-' }}</span>
            </div>
            <div class="meta-row">
              <span class="meta-label">学习目标</span>
              <span class="meta-value">{{ result.profile.learningGoal || '-' }}</span>
              <span class="meta-label">每周时长</span>
              <span class="meta-value">{{ result.profile.weeklyStudyHours ? result.profile.weeklyStudyHours + ' 小时' : '-' }}</span>
            </div>
          </div>
        </div>
        <div class="score-block">
          <div class="score-number">{{ result.totalScore }}</div>
          <div class="score-label">测评总分</div>
        </div>
      </div>

      <div class="content-grid">
        <!-- 雷达图 -->
        <div class="content-card">
          <h4 class="card-title">能力雷达</h4>
          <AbilityRadar :radar="result.radar" height="400px" />
        </div>

        <!-- 技能标签列表（表格视图，与雷达互补） -->
        <div class="content-card">
          <h4 class="card-title">技能标签</h4>
          <div class="skill-list">
            <div v-for="skill in result.skills" :key="skill.tag" class="skill-item">
              <div class="skill-head">
                <span class="skill-name">{{ skill.name }}</span>
                <el-tag size="small" :type="levelType(skill.level)">
                  {{ skill.level }} {{ levelText(skill.level) }}
                </el-tag>
              </div>
              <el-progress :percentage="skill.mastery" :stroke-width="10" :color="skill.mastery >= 70 ? '#22c55e' : (skill.mastery >= 40 ? '#3b82f6' : '#f59e0b')" />
            </div>
          </div>
        </div>
      </div>

      <!-- AI 能力评价 -->
      <div class="content-card summary-card">
        <h4 class="card-title">AI 能力评价与学习建议</h4>
        <p class="summary-text">{{ result.summary }}</p>
      </div>
    </template>
  </div>
</template>

<style scoped>
.profile-page {
  padding: 24px;
  max-width: 1000px;
  margin: 0 auto;
}

.empty-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 48px;
}

.top-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.brief-name {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.brief-title {
  font-size: 18px;
  font-weight: bold;
  color: #0f172a;
}

.brief-meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.meta-row {
  display: flex;
  gap: 12px;
  font-size: 13px;
  flex-wrap: wrap;
}

.meta-label {
  color: #94a3b8;
}

.meta-value {
  color: #334155;
  margin-right: 12px;
}

.score-block {
  text-align: center;
  min-width: 120px;
}

.score-number {
  font-size: 44px;
  font-weight: bold;
  color: #3b82f6;
  line-height: 1.1;
}

.score-label {
  font-size: 13px;
  color: #64748b;
}

.content-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.content-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 24px;
}

.card-title {
  margin: 0 0 16px;
  font-size: 15px;
  color: #0f172a;
}

.skill-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.skill-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.skill-name {
  font-size: 13px;
  color: #334155;
  font-weight: 500;
}

.summary-card {
  margin-bottom: 24px;
}

.summary-text {
  margin: 0;
  font-size: 14px;
  color: #334155;
  line-height: 1.9;
}

@media (max-width: 900px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
}
</style>

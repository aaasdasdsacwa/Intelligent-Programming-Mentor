<script setup>
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import AbilityRadar from './AbilityRadar.vue'
import { Trophy } from '@element-plus/icons-vue'

const props = defineProps({
  // 数字 id 或 'latest'
  recordId: { type: [Number, String], required: true }
})

const router = useRouter()
const result = ref(null)
const loading = ref(true)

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

const fetchResult = async () => {
  loading.value = true
  try {
    const res = await axios.get(`/api/assessment/result?recordId=${props.recordId}`)
    if (res.data.code === 0) {
      result.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '获取测评结果失败')
    }
  } catch (err) {
    ElMessage.error('无法连接测评服务')
  } finally {
    loading.value = false
  }
}

watch(() => props.recordId, fetchResult, { immediate: true })

const goProfile = () => router.push({ name: 'AbilityProfile', query: { language: result.value?.language } })
</script>

<template>
  <div class="result-step">
    <el-skeleton v-if="loading" :rows="8" animated />

    <template v-else-if="result">
      <div class="result-hero">
        <div class="hero-score">
          <el-progress
              type="circle"
              :percentage="result.totalScore"
              :width="140"
              :stroke-width="10"
              color="#3b82f6"
          >
            <template #default>
              <div class="hero-score-inner">
                <div class="hero-score-num">{{ result.totalScore }}</div>
                <div class="hero-score-label">总分</div>
              </div>
            </template>
          </el-progress>
        </div>
        <div class="hero-info">
          <h3 class="hero-title">{{ result.title }}</h3>
          <div class="hero-meta">
            <span>完成时间：{{ result.finishedAt ? result.finishedAt.slice(0, 16).replace('T', ' ') : '-' }}</span>
            <span v-if="result.duration">用时：{{ Math.round(result.duration / 60) }} 分钟</span>
          </div>
          <div class="hero-summary">{{ result.summary }}</div>
        </div>
      </div>

      <div class="result-grid">
        <!-- 主题掌握度（表格视图：与雷达图互补，避免仅靠颜色表达） -->
        <div class="result-card">
          <h4 class="card-title">主题掌握度</h4>
          <div class="theme-list">
            <div v-for="theme in result.themeResults" :key="theme.tag" class="theme-item">
              <div class="theme-head">
                <span class="theme-name">{{ theme.name }}</span>
                <el-tag size="small" :type="levelType(theme.level)">
                  {{ theme.level }} {{ levelText(theme.level) }}
                </el-tag>
              </div>
              <el-progress :percentage="theme.mastery" :stroke-width="10" :color="theme.mastery >= 70 ? '#22c55e' : (theme.mastery >= 40 ? '#3b82f6' : '#f59e0b')" />
              <div class="theme-meta">答对 {{ theme.correctCount }} / {{ theme.questionCount }} 题</div>
            </div>
          </div>
        </div>

        <!-- 能力雷达 -->
        <div class="result-card">
          <h4 class="card-title">能力雷达</h4>
          <AbilityRadar :radar="result.radar" height="380px" />
        </div>
      </div>

      <div class="result-actions">
        <el-button type="primary" :icon="Trophy" @click="goProfile">查看完整能力画像</el-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.result-step {
  max-width: 960px;
  margin: 0 auto;
}

.result-hero {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 28px;
  display: flex;
  align-items: center;
  gap: 32px;
  margin-bottom: 16px;
}

.hero-score-inner {
  text-align: center;
}

.hero-score-num {
  font-size: 32px;
  font-weight: bold;
  color: #0f172a;
  line-height: 1.1;
}

.hero-score-label {
  font-size: 12px;
  color: #64748b;
}

.hero-info {
  flex: 1;
}

.hero-title {
  margin: 0 0 8px;
  font-size: 18px;
  color: #0f172a;
}

.hero-meta {
  display: flex;
  gap: 24px;
  font-size: 12px;
  color: #94a3b8;
  margin-bottom: 12px;
}

.hero-summary {
  font-size: 14px;
  color: #334155;
  line-height: 1.8;
  background: #f8fafc;
  border-radius: 8px;
  padding: 12px 16px;
}

.result-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.result-card {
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

.theme-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.theme-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}

.theme-name {
  font-size: 13px;
  color: #334155;
  font-weight: 500;
}

.theme-meta {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 2px;
}

.result-actions {
  display: flex;
  justify-content: center;
  padding: 8px 0 24px;
}

@media (max-width: 900px) {
  .result-grid {
    grid-template-columns: 1fr;
  }
}
</style>

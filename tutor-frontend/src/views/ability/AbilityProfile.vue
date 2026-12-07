<script setup>
import { ref, computed, onActivated } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import AbilityRadar from './components/AbilityRadar.vue'
import { Compass } from '@element-plus/icons-vue'

const router = useRouter()
const route = useRoute()
const result = ref(null)
const loading = ref(true)
const languages = ref([])
const language = ref('')
const error = ref('')
let resultRequest = 0

const selectedLanguage = computed(() => languages.value.find(item => item.tag === language.value))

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
  const request = ++resultRequest
  loading.value = true
  error.value = ''
  result.value = null
  try {
    const res = await axios.get('/api/assessment/result', { params: { recordId: 'latest', language: language.value } })
    if (request !== resultRequest) return
    if (res.data.code === 0) {
      result.value = res.data.data
    } else if (res.data.code !== 40400) {
      error.value = res.data.message || '获取能力画像失败'
    }
  } catch {
    if (request === resultRequest) error.value = '无法连接测评服务，请重试。'
  } finally {
    if (request === resultRequest) loading.value = false
  }
}

const loadLanguages = async () => {
  loading.value = true
  error.value = ''
  try {
    const { data } = await axios.get('/api/assessment/status')
    if (data.code !== 0) throw new Error(data.message)
    languages.value = data.data.languages
    if (!selectedLanguage.value) {
      language.value = languages.value.find(item => item.tag === route.query.language)?.tag || data.data.defaultLanguage
    }
    await fetchResult()
  } catch {
    error.value = '无法加载测评语言，请重试。'
    loading.value = false
  }
}

onActivated(loadLanguages)

const goAssessment = () => router.push({ name: 'Assessment', query: { language: language.value } })
</script>

<template>
  <div class="profile-page">
    <header class="profile-toolbar">
      <div>
        <h2>能力画像</h2>
        <p>查看各语言最近一次完成的能力测评。</p>
      </div>
      <el-select v-if="languages.length" v-model="language" aria-label="画像语言" @change="fetchResult">
        <el-option v-for="item in languages" :key="item.tag" :label="item.name" :value="item.tag" />
      </el-select>
    </header>
    <el-skeleton v-if="loading" :rows="8" animated />

    <el-empty v-else-if="error" :description="error">
      <el-button @click="loadLanguages">重新加载</el-button>
    </el-empty>
    <div v-else-if="!result" class="empty-card">
      <el-empty :description="'还没有完成 ' + (selectedLanguage?.name || '') + ' 能力测评'">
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
            <span class="brief-title">{{ result.languageName }} 测评结果</span>
          </div>
          <p v-if="result.finishedAt" class="result-date">完成于 {{ result.finishedAt.slice(0, 16).replace('T', ' ') }}</p>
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
        <h4 class="card-title">本次测评的能力评价与学习建议</h4>
        <p class="summary-text">{{ result.summary }}</p>
      </div>
    </template>
  </div>
</template>

<style scoped>
.profile-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}
.profile-toolbar h2 { margin: 0 0 6px; }
.profile-toolbar p, .result-date { margin: 0; color: var(--tutor-muted); }
.profile-toolbar :deep(.el-select) { width: 150px; }
.result-date { margin-top: 10px; }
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

<script setup>
import { computed, onActivated, ref } from 'vue'
import { useRoute } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import QuizStep from './components/QuizStep.vue'
import ResultStep from './components/ResultStep.vue'

const route = useRoute()
const step = ref(1)
const recordId = ref(null)
const status = ref(null)
const language = ref('')
const loading = ref(true)
const starting = ref(false)
const error = ref('')

const selected = computed(() => status.value?.languages.find(item => item.tag === language.value))

const loadStatus = async () => {
  loading.value = true
  error.value = ''
  try {
    const { data } = await axios.get('/api/assessment/status')
    if (data.code !== 0) throw new Error(data.message || '加载测评状态失败')
    status.value = data.data
    if (!selected.value) {
      const requested = data.data.languages.find(item => item.tag === route.query.language)
      language.value = requested?.tag || data.data.defaultLanguage
    }
  } catch {
    error.value = '无法加载测评状态，请重试。'
  } finally {
    loading.value = false
  }
}

const startAssessment = async () => {
  if (starting.value || !selected.value || !status.value?.hasProfile) return
  starting.value = true
  try {
    const { data } = await axios.post('/api/assessment/start', null, { params: { language: language.value } })
    if (data.code !== 0) {
      ElMessage.error(data.message || '开始测评失败')
      return
    }
    recordId.value = data.data.recordId
    step.value = 2
  } catch {
    ElMessage.error('无法连接测评服务，请稍后重试')
  } finally {
    starting.value = false
  }
}

const returnToSelection = () => {
  recordId.value = null
  step.value = 1
  loadStatus()
}

const viewLastResult = () => {
  recordId.value = selected.value.latestResultRecordId
  step.value = 3
}

const startLabel = computed(() => {
  if (selected.value?.inProgressRecordId) return '继续测评'
  return selected.value?.latestResultRecordId ? '开始新一轮测评' : '开始测评'
})

onActivated(() => {
  if (step.value === 1) loadStatus()
})
</script>

<template>
  <div class="assessment-page">
    <el-steps :active="step - 1" align-center class="steps-bar">
      <el-step title="选择语言" />
      <el-step title="能力测评" />
      <el-step title="测评结果" />
    </el-steps>

    <el-skeleton v-if="loading" :rows="6" animated />
    <el-empty v-else-if="error" :description="error">
      <el-button @click="loadStatus">重新加载</el-button>
    </el-empty>

    <section v-else-if="step === 1 && status" class="assessment-selection" aria-labelledby="assessment-title">
      <div class="selection-header">
        <div>
          <h2 id="assessment-title">选择测评语言</h2>
          <p>各语言的测评进度独立保存，切回时可以继续作答。</p>
        </div>
        <el-button text type="primary" tag="router-link" :to="{ name: 'LearningSettings' }">学习设置</el-button>
      </div>

      <div class="language-grid" role="group" aria-label="测评语言">
        <button v-for="item in status.languages" :key="item.tag" type="button" class="language-choice"
                :aria-pressed="language === item.tag" :disabled="starting" @click="language = item.tag">
          <strong>{{ item.name }}</strong>
          <span v-if="item.inProgressRecordId">已答 {{ item.answeredCount }} / {{ item.totalQuestions }} 题</span>
          <span v-else-if="item.latestResultRecordId">已完成测评</span>
          <span v-else>{{ item.totalQuestions }} 题</span>
        </button>
      </div>

      <div class="selection-actions">
        <el-button v-if="status.hasProfile" type="primary" :loading="starting" @click="startAssessment">
          {{ startLabel }}
        </el-button>
        <el-button v-else type="primary" tag="router-link" :to="{ name: 'LearningSettings' }">先保存学习设置</el-button>
        <el-button v-if="selected?.latestResultRecordId" :disabled="starting" @click="viewLastResult">查看最近结果</el-button>
      </div>
    </section>

    <QuizStep v-else-if="step === 2" :record-id="recordId" :language-name="selected?.name"
              @finished="step = 3" @reset="returnToSelection" @exit="returnToSelection" />
    <template v-else-if="step === 3">
      <el-button class="return-button" text type="primary" @click="returnToSelection">返回语言选择</el-button>
      <ResultStep :record-id="recordId" />
    </template>
  </div>
</template>

<style scoped>
.assessment-page { padding: clamp(8px, 3vw, 24px); max-width: 1000px; margin: 0 auto; }
.steps-bar { margin-bottom: 26px; }
.assessment-selection {
  padding: clamp(17px, 3vw, 30px);
  background: var(--tutor-surface);
  border: 1px solid var(--tutor-border);
  border-radius: var(--tutor-radius);
}
.selection-header, .selection-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 10px 16px; }
.selection-header { justify-content: space-between; margin-bottom: 18px; }
.selection-header h2 { margin: 0 0 6px; font-size: 21px; }
.selection-header p { margin: 0; color: var(--tutor-muted); }
.language-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 116px), 1fr)); gap: 9px; }
.language-choice {
  display: grid;
  gap: 7px;
  min-height: 72px;
  text-align: left;
  font: inherit;
  padding: 11px 12px;
  color: var(--tutor-ink);
  background: var(--tutor-surface);
  border: 1px solid var(--tutor-border);
  border-radius: 9px;
  cursor: pointer;
}
.language-choice span { color: var(--tutor-muted); font-size: 12px; }
.language-choice[aria-pressed="true"] { background: var(--tutor-primary-soft); border-color: var(--tutor-primary); }
.language-choice:focus-visible { outline: 2px solid var(--tutor-primary); outline-offset: 2px; }
.selection-actions { margin-top: 20px; }
.selection-actions :deep(.el-button + .el-button) { margin-left: 0; }
.return-button { margin-bottom: 8px; }
</style>

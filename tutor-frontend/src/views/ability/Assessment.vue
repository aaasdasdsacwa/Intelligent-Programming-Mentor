<script setup>
import { ref, onMounted, onActivated } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import ProfileFormStep from './components/ProfileFormStep.vue'
import QuizStep from './components/QuizStep.vue'
import ResultStep from './components/ResultStep.vue'
import { VideoPlay, Trophy } from '@element-plus/icons-vue'

// 步骤状态机：0 欢迎/确认  1 学习信息表单  2 答题  3 结果
const step = ref(0)
const recordId = ref(null)
const loading = ref(true)

/**
 * 开始测评：后端自动恢复进行中记录或新开一条
 */
const startAssessment = async () => {
  try {
    const res = await axios.post('/api/assessment/start')
    if (res.data.code === 0) {
      recordId.value = res.data.data.recordId
      if (res.data.data.resume) {
        ElMessage.success(`已恢复上次进度（已完成 ${res.data.data.answeredCount} / ${res.data.data.totalQuestions} 题）`)
      }
      step.value = 2
    } else {
      ElMessage.error(res.data.message || '开始测评失败')
      step.value = 1
    }
  } catch (err) {
    ElMessage.error('无法连接测评服务，请确认后端已启动')
  }
}

/**
 * 进入页面时按服务端状态路由到对应步骤
 */
const init = async () => {
  loading.value = true
  try {
    // 答题中（step 2）不打断；结果页（step 3）重进时按最新状态回确认页，无需刷新
    if (step.value === 2) return
    const res = await axios.get('/api/assessment/status')
    if (res.data.code !== 0) {
      step.value = 1
      return
    }
    const st = res.data.data
    if (st.inProgressRecordId) {
      // 有进行中记录：直接恢复答题
      recordId.value = st.inProgressRecordId
      step.value = 2
    } else if (!st.hasProfile) {
      // 未填写学习信息：先走表单
      step.value = 1
    } else if (st.hasFinishedAssessment) {
      // 已完成过测评：确认页（开始新一轮或查看上次结果）
      step.value = 0
    } else {
      // 有画像但从未完成：直接开始
      await startAssessment()
    }
  } catch (err) {
    step.value = 1
  } finally {
    loading.value = false
  }
}

const handleSaved = () => startAssessment()
const handleFinished = () => {
  step.value = 3
}
const returnToProfile = () => {
  recordId.value = null
  step.value = 1
}
const viewLastResult = () => {
  recordId.value = 'latest'
  step.value = 3
}
// 新一轮测评：先进学习信息表单（预填已有画像供修改），确认后再开始答题
const startNewRound = () => {
  step.value = 1
}

onMounted(init)
// keep-alive 页面：每次切回时重检状态（答题中除外），完成后切回自动显示确认页
onActivated(() => {
  if (step.value !== 2) init()
})
</script>

<template>
  <div class="assessment-page">
    <!-- 步骤条 -->
    <el-steps v-if="step >= 1" :active="step - 1" align-center class="steps-bar">
      <el-step title="学习信息" description="完善画像信息" />
      <el-step title="能力测评" description="按语言自适应测评" />
      <el-step title="测评结果" description="能力画像与建议" />
    </el-steps>

    <el-skeleton v-if="loading" :rows="6" animated style="margin-top: 24px" />

    <!-- 步骤 0：确认页（已完成过测评的老用户） -->
    <div v-else-if="step === 0" class="confirm-card">
      <h3 class="confirm-title">能力评估中心</h3>
      <p class="confirm-desc">
        你已经完成过一次能力测评。可以先修改学习信息（目标方向、偏好语言等），再开始新一轮测评刷新画像；也可以直接查看上次的测评结果。
      </p>
      <div class="confirm-actions">
        <el-button type="primary" :icon="VideoPlay" @click="startNewRound">开始新一轮测评</el-button>
        <el-button :icon="Trophy" @click="viewLastResult">查看上次测评结果</el-button>
      </div>
    </div>

    <ProfileFormStep v-else-if="step === 1" @saved="handleSaved" />
    <QuizStep
        v-else-if="step === 2"
        :record-id="recordId"
        @finished="handleFinished"
        @reset="returnToProfile"
        @exit="returnToProfile"
    />
    <ResultStep v-else-if="step === 3" :record-id="recordId" />
  </div>
</template>

<style scoped>
.assessment-page {
  padding: 24px;
  max-width: 1000px;
  margin: 0 auto;
}

.steps-bar {
  margin-bottom: 28px;
}

.confirm-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 40px;
  text-align: center;
}

.confirm-title {
  margin: 0 0 12px;
  font-size: 20px;
  color: #0f172a;
}

.confirm-desc {
  margin: 0 0 24px;
  font-size: 14px;
  color: #64748b;
}

.confirm-actions {
  display: flex;
  justify-content: center;
  gap: 12px;
}
</style>

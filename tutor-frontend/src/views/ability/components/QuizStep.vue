<script setup>
import { ref, computed, onMounted, onActivated } from 'vue'
import axios from 'axios'
import { ElMessage, ElMessageBox } from 'element-plus'

const props = defineProps({
  recordId: { type: [Number, String], required: true },
  languageName: { type: String, default: '' }
})
const emit = defineEmits(['finished', 'reset', 'exit'])

const question = ref(null)
const answer = ref('')
const submitting = ref(false)
const loading = ref(false)
const feedback = ref(null)

const typeLabel = (type) => {
  if (type === 'choice') return '单选题'
  if (type === 'judge') return '判断题'
  return '简答题'
}

const typeTag = (type) => {
  if (type === 'choice') return 'primary'
  if (type === 'judge') return 'warning'
  return 'success'
}

const fetchNext = async () => {
  loading.value = true
  feedback.value = null
  answer.value = ''
  try {
    const res = await axios.get(`/api/assessment/next?recordId=${props.recordId}`)
    if (res.data.code === 0) {
      question.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '获取题目失败')
    }
  } catch (err) {
    ElMessage.error('无法连接测评服务')
  } finally {
    loading.value = false
  }
}

const handleSubmit = async () => {
  if (!question.value || submitting.value) return
  if (!answer.value && question.value.type !== 'short_answer') {
    ElMessage.warning('请先选择答案')
    return
  }
  if (question.value.type === 'short_answer' && !answer.value.trim()) {
    ElMessage.warning('简答题不能为空')
    return
  }
  submitting.value = true
  try {
    const res = await axios.post('/api/assessment/submit', {
      recordId: props.recordId,
      questionId: question.value.questionId,
      answer: answer.value
    })
    if (res.data.code === 0) {
      feedback.value = res.data.data
      if (res.data.data.finished) {
        ElMessage.success('测评完成，正在生成你的能力画像')
        emit('finished')
      }
    } else if (res.data.code === 40100 || res.data.code === 40300) {
      // 登录态失效或记录不属于当前用户：重置会话
      ElMessage.error(res.data.message || '会话异常，请重新开始')
      emit('reset')
    } else if (res.data.code === 50001 && res.data.message && res.data.message.includes('已完成')) {
      // 该记录已完成（如本地缓存的旧记录）：直接进结果页
      emit('finished')
    } else {
      ElMessage.error(res.data.message || '提交失败')
    }
  } catch (err) {
    ElMessage.error('无法连接测评服务，请稍后重试')
  } finally {
    submitting.value = false
  }
}

const canSubmit = () => {
  if (!question.value) return false
  if (question.value.type === 'short_answer') {
    return answer.value.trim().length > 0
  }
  return answer.value !== ''
}

const handleExit = async () => {
  if (!feedback.value && canSubmit()) {
    try {
      await ElMessageBox.confirm('本题答案尚未提交。返回后可以继续已提交的测评进度。', '退出能力测评', {
        confirmButtonText: '返回语言选择',
        cancelButtonText: '继续答题',
        type: 'warning'
      })
    } catch {
      return
    }
  }
  emit('exit')
}

// 判断题的正确答案展示为 正确/错误 而非 T/F
const displayCorrectAnswer = computed(() => {
  if (!feedback.value) return ''
  if (question.value && question.value.type === 'judge') {
    return feedback.value.correctAnswer === 'T' ? '正确' : '错误'
  }
  return feedback.value.correctAnswer
})

// 挂载时取第一题；keep-alive 切回时重取（未作答返回同一题，已作答推进到下一题）
onMounted(fetchNext)
onActivated(fetchNext)

defineExpose({ fetchNext })
</script>

<template>
  <div class="quiz-step">
    <el-skeleton v-if="loading || !question" :rows="6" animated />

    <template v-else>
      <!-- 进度条 -->
      <div class="quiz-progress">
        <el-progress
            :percentage="Math.round(question.answeredCount / question.totalCount * 100)"
            :stroke-width="8"
            :format="() => `第 ${question.questionIndex} / ${question.totalCount} 题`"
        />
        <div class="progress-meta">
          <span v-if="languageName">{{ languageName }} · </span>
          当前主题「{{ question.themeName }}」已答 {{ question.themeAnsweredCount }} / {{ question.themeTotalCount }} 题
        </div>
      </div>

      <!-- 题卡 -->
      <div class="question-card">
        <div class="question-header">
          <el-tag :type="typeTag(question.type)" size="small">{{ typeLabel(question.type) }}</el-tag>
          <el-tag size="small" effect="plain">{{ question.themeName }}</el-tag>
          <span v-if="question.maxScore" class="max-score">满分 {{ question.maxScore }} 分</span>
        </div>
        <div class="question-stem">{{ question.stem }}</div>

        <!-- 选择题 / 判断题 -->
        <el-radio-group v-if="question.type !== 'short_answer'" v-model="answer" class="option-group" :disabled="!!feedback">
          <el-radio
              v-for="(option, index) in question.options"
              :key="index"
              :value="question.type === 'judge' ? (index === 0 ? 'T' : 'F') : String.fromCharCode(65 + index)"
              class="option-item"
              border
          >
            <span class="option-prefix">{{ question.type === 'judge' ? (index === 0 ? '✓' : '✗') : String.fromCharCode(65 + index) + '.' }}</span>
            {{ option }}
          </el-radio>
        </el-radio-group>

        <!-- 简答题 -->
        <div v-else class="short-answer-area">
          <el-input
              v-model="answer"
              type="textarea"
              :rows="5"
              :disabled="!!feedback"
              maxlength="1000"
              show-word-limit
              placeholder="请用几句话简要作答（AI 将结合参考答案要点评分）"
          />
        </div>

        <!-- 测评操作 -->
        <div class="question-actions">
          <el-button :disabled="submitting" @click="handleExit">退出能力测评</el-button>
          <el-button
              v-if="!feedback"
              type="primary"
              :loading="submitting"
              :disabled="!canSubmit()"
              @click="handleSubmit"
          >
            {{ submitting ? (question.questionIndex === question.totalCount ? '正在生成能力画像…' : '提交中…') : '提交答案' }}
          </el-button>
          <el-button v-else type="primary" @click="fetchNext">
            {{ question.questionIndex >= question.totalCount ? '查看测评结果' : '下一题' }}
          </el-button>
        </div>

        <!-- 作答反馈 -->
        <el-alert
            v-if="feedback"
            :type="feedback.correct ? 'success' : 'error'"
            :closable="false"
            class="feedback-alert"
        >
          <template #title>
            <div class="feedback-title">
              {{ feedback.correct ? '回答正确' : '回答有误' }}
              <span class="feedback-score">{{ feedback.score }} 分</span>
            </div>
          </template>
          <div class="feedback-body">
            <div><strong>正确答案：</strong>{{ displayCorrectAnswer }}</div>
            <div v-if="feedback.aiReason"><strong>评分理由：</strong>{{ feedback.aiReason }}</div>
            <div v-if="feedback.analysis"><strong>解析：</strong>{{ feedback.analysis }}</div>
          </div>
        </el-alert>
      </div>
    </template>
  </div>
</template>

<style scoped>
.quiz-step {
  max-width: 760px;
  margin: 0 auto;
}

.quiz-progress {
  margin-bottom: 20px;
}

.progress-meta {
  margin-top: 6px;
  font-size: 12px;
  color: #94a3b8;
  text-align: right;
}

.question-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 24px;
}

.question-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.max-score {
  margin-left: auto;
  font-size: 12px;
  color: #94a3b8;
}

.question-stem {
  font-size: 16px;
  color: #0f172a;
  line-height: 1.7;
  margin-bottom: 20px;
}

.option-group {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 10px;
  width: 100%;
}

.option-item {
  height: auto;
  padding: 12px 16px;
  margin-right: 0;
  white-space: normal;
}

.option-prefix {
  font-weight: bold;
  margin-right: 6px;
  color: #3b82f6;
}

.short-answer-area {
  margin-bottom: 8px;
}

.question-actions {
  margin-top: 20px;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px;
}

.question-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.feedback-alert {
  margin-top: 16px;
}

.feedback-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.feedback-score {
  font-size: 13px;
  opacity: 0.8;
}

.feedback-body {
  font-size: 13px;
  line-height: 1.8;
  margin-top: 8px;
}
</style>

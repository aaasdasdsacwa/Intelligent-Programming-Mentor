<script setup>
import { ref, onMounted, onActivated, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { Aim, ArrowLeft, RefreshLeft, Notebook, VideoPlay } from '@element-plus/icons-vue'

const router = useRouter()
const route = useRoute()
const focusedPointId = computed(() => {
  const id = route.query.pointId
  return typeof id === 'string' && /^[1-9]\d*$/.test(id) ? id : null
})
const focusedPointName = computed(() => typeof route.query.pointName === 'string' ? route.query.pointName : '')

// 阶段状态机：plan 计划 / quiz 作答 / result 结果
const stage = ref('plan')
const plan = ref(null)
const planLoading = ref(true)
const count = ref(10)

const questions = ref([])
const answers = ref([])          // 与 questions 对齐的作答
const feedbacks = ref([])        // 客户端即时反馈（选择/判断）
const currentIndex = ref(0)
const result = ref(null)
const submitting = ref(false)
const generating = ref(false)
const focusedEmpty = ref(false)
const focusedProblems = ref([])
const focusedProblemsLoading = ref(false)
const focusedProblemsError = ref(false)

const loadPlan = async () => {
  planLoading.value = true
  try {
    const res = await axios.get('/api/strengthen/plan')
    if (res.data.code === 0) {
      plan.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '训练计划加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接强化训练服务，请确认后端已启动')
  } finally {
    planLoading.value = false
  }
}
const loadFocusedProblems = async () => {
  const pointId = focusedPointId.value
  if (!pointId) return
  focusedProblemsLoading.value = true
  focusedProblemsError.value = false
  try {
    const res = await axios.get(`/api/knowledge/point/${pointId}/problems`)
    if (res.data.code !== 0) throw new Error(res.data.message)
    focusedProblems.value = res.data.data || []
  } catch {
    focusedProblemsError.value = true
  } finally {
    focusedProblemsLoading.value = false
  }
}

onActivated(() => {
  if (stage.value !== 'plan') return
  if (focusedPointId.value) loadFocusedProblems()
  else loadPlan()
})

const generate = async () => {
  if (generating.value) return
  generating.value = true
  focusedEmpty.value = false
  try {
    const params = { count: count.value }
    if (focusedPointId.value) params.pointIds = [focusedPointId.value]
    const res = await axios.post('/api/strengthen/generate', params)
    if (res.data.code === 0) {
      questions.value = res.data.data || []
      if (!questions.value.length) {
        if (focusedPointId.value) focusedEmpty.value = true
        else ElMessage.warning('暂无可训练题目，请先完成能力测评')
        return
      }
      answers.value = questions.value.map(() => '')
      feedbacks.value = questions.value.map(() => null)
      currentIndex.value = 0
      stage.value = 'quiz'
    } else {
      ElMessage.error(res.data.message || '生成训练题失败')
    }
  } catch (err) {
    ElMessage.error('无法连接强化训练服务')
  } finally {
    generating.value = false
  }
}

const goAssessment = () => router.push('/workspace/ability/assessment')
const goWrongBook = () => router.push('/workspace/practice/wrong')
const goRoadmap = () => router.push({ name: 'Roadmap' })
const goFocusedProblem = (problem) => router.push({
  name: 'ProblemDetail',
  params: { id: problem.id },
  query: { from: 'roadmap', language: route.query.language }
})

const currentQuestion = computed(() => questions.value[currentIndex.value] || null)
const currentAnswer = computed({
  get: () => answers.value[currentIndex.value],
  set: (v) => { answers.value[currentIndex.value] = v }
})
const currentFeedback = computed(() => feedbacks.value[currentIndex.value])
const isLast = computed(() => currentIndex.value >= questions.value.length - 1)
const answeredCount = computed(() => answers.value.filter(a => a !== '').length)

const typeLabel = (type) => type === 'choice' ? '单选题' : (type === 'judge' ? '判断题' : '简答题')
const typeTag = (type) => type === 'choice' ? 'primary' : (type === 'judge' ? 'warning' : 'success')

const optionValue = (q, idx) => q.type === 'judge' ? (idx === 0 ? 'T' : 'F') : String.fromCharCode(65 + idx)

/**
 * 提交当前题（客户端即时反馈）：选择/判断直接比对答案；
 * 简答只展示参考答案与解析，正确性由服务端收尾统一判分
 */
const submitCurrent = () => {
  const q = currentQuestion.value
  if (!q) return
  if (!currentAnswer.value.trim()) {
    ElMessage.warning('请先作答')
    return
  }
  if (q.type !== 'short_answer') {
    const correct = currentAnswer.value.trim().toUpperCase() === String(q.correctAnswer).trim().toUpperCase()
    feedbacks.value[currentIndex.value] = { correct }
    ElMessage[correct ? 'success' : 'error'](correct ? '回答正确！' : '回答有误，看看解析巩固一下')
  } else {
    // 简答：展示参考答案，判分在整组提交时由服务端完成
    feedbacks.value[currentIndex.value] = { correct: null }
    ElMessage.info('简答题已记录，整组提交后由系统统一判分')
  }
}

const nextQuestion = () => {
  if (!isLast.value) {
    currentIndex.value++
  } else {
    submitBatch()
  }
}

const submitBatch = async () => {
  if (submitting.value) return
  submitting.value = true
  try {
    const payload = questions.value.map((q, i) => ({ questionId: q.questionId, answer: answers.value[i] || '' }))
    const res = await axios.post('/api/strengthen/submit', {
      batchId: questions.value[0].batchId,
      questions: payload
    })
    if (res.data.code === 0) {
      result.value = res.data.data
      stage.value = 'result'
    } else {
      ElMessage.error(res.data.message || '训练提交失败')
    }
  } catch (err) {
    ElMessage.error('无法连接强化训练服务')
  } finally {
    submitting.value = false
  }
}

const restart = () => {
  stage.value = 'plan'
  if (!focusedPointId.value) loadPlan()
}

const diffTag = (d) => d === 'easy' ? 'success' : (d === 'hard' ? 'danger' : 'warning')

// 学习会话埋点
onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'practice' }).catch(() => {})
})
</script>

<template>
  <div class="strengthen-page">
    <div v-if="focusedPointId" class="page-head">
      <el-button :icon="ArrowLeft" @click="goRoadmap">返回学习路线</el-button>
    </div>
    <!-- ═══ 阶段1：训练计划 ═══ -->
    <template v-if="stage === 'plan'">
      <template v-if="focusedPointId">
        <div class="page-head">
          <h2 class="page-title">{{ focusedPointName || '知识点' }} · 专项练习</h2>
          <p class="page-desc">本轮只抽取当前知识点的题目。提交后可以查看掌握度变化。</p>
        </div>
        <section class="plan-card">
          <h3 class="plan-title">客观练习</h3>
          <div class="generate-row">
            <el-button type="primary" :icon="Aim" :loading="generating" @click="generate">开始专项训练</el-button>
            <el-text v-if="focusedEmpty" type="info">该知识点暂无可提交的客观题。</el-text>
          </div>
        </section>
        <section v-loading="focusedProblemsLoading" class="plan-card focused-problems">
          <h3 class="plan-title">关联编程题</h3>
          <el-button v-if="focusedProblemsError" @click="loadFocusedProblems">重新加载编程题</el-button>
          <div v-else-if="focusedProblems.length" class="focused-problem-list">
            <el-button v-for="problem in focusedProblems" :key="problem.id" @click="goFocusedProblem(problem)">
              {{ problem.title }}
            </el-button>
          </div>
          <el-text v-else-if="!focusedProblemsLoading" type="info">该知识点暂无关联编程题。</el-text>
        </section>
      </template>
      <template v-else>
      <div class="page-head">
        <h2 class="page-title">强化训练</h2>
        <p class="page-desc">针对薄弱知识点与错题自动组卷——答错的题会进入错题本，答对会提升掌握度并联动学习路线。</p>
      </div>

      <el-skeleton v-if="planLoading" :rows="6" animated />

      <template v-else-if="plan">
        <div class="stats-bar">
          <div class="stat-item">
            <span class="stat-num">{{ plan.weakPoints.length }}</span>
            <span class="stat-label">薄弱知识点</span>
          </div>
          <div class="stat-item">
            <span class="stat-num">{{ plan.wrongUnmasteredCount }}</span>
            <span class="stat-label">未掌握错题</span>
          </div>
          <div class="stat-item">
            <span class="stat-num">{{ plan.wrongCount }}</span>
            <span class="stat-label">错题本总量</span>
          </div>
        </div>

        <div class="plan-card">
          <h3 class="plan-title">🎯 训练目标</h3>
          <div v-if="plan.weakPoints.length" class="weak-chips">
            <div v-for="wp in plan.weakPoints" :key="wp.pointId" class="weak-chip">
              <span class="chip-name">{{ wp.name }}</span>
              <span class="chip-mastery">{{ wp.masteryLevel }}分</span>
            </div>
          </div>
          <div v-else-if="plan.hasAssessment" class="plan-empty">
            当前没有薄弱知识点（掌握度均 ≥ 40），可前往错题本巩固错题。
          </div>
          <div v-else class="plan-empty plan-empty--cta">
            尚未完成能力测评，无法定位薄弱点。
            <el-button type="primary" size="small" style="margin-left: 12px" :icon="VideoPlay" @click="goAssessment">
              去完成能力测评
            </el-button>
          </div>

          <div class="generate-row">
            <span class="generate-label">训练题量</span>
            <el-select v-model="count" style="width: 110px">
              <el-option v-for="n in [5, 10, 15, 20]" :key="n" :label="`${n} 题`" :value="n" />
            </el-select>
            <el-button type="primary" size="large" :icon="Aim" :loading="generating" @click="generate">开始训练</el-button>
          </div>
        </div>
      </template>
      </template>
    </template>

    <!-- ═══ 阶段2：逐题作答 ═══ -->
    <template v-else-if="stage === 'quiz'">
      <div class="quiz-head">
        <el-progress
            :percentage="Math.round((currentIndex + (currentFeedback ? 1 : 0)) / questions.length * 100)"
            :stroke-width="8"
            :format="() => `第 ${currentIndex + 1} / ${questions.length} 题`"
        />
        <span class="quiz-answered">已作答 {{ answeredCount }} 题</span>
      </div>

      <div v-if="currentQuestion" class="question-card">
        <div class="question-header">
          <el-tag :type="typeTag(currentQuestion.type)" size="small">{{ typeLabel(currentQuestion.type) }}</el-tag>
          <el-tag size="small" effect="plain">{{ currentQuestion.themeName }}</el-tag>
          <el-tag size="small" :type="diffTag(currentQuestion.difficulty)" effect="plain">{{ currentQuestion.difficulty }}</el-tag>
          <span class="question-point">{{ currentQuestion.pointName }}</span>
        </div>
        <div class="question-stem">{{ currentQuestion.stem }}</div>

        <!-- 选择 / 判断 -->
        <el-radio-group v-if="currentQuestion.type !== 'short_answer'" v-model="currentAnswer" class="option-group" :disabled="!!currentFeedback">
          <el-radio
              v-for="(option, index) in currentQuestion.options"
              :key="index"
              :value="optionValue(currentQuestion, index)"
              class="option-item"
              border
          >
            <span class="option-prefix">{{ optionValue(currentQuestion, index) }}</span>
            {{ option }}
          </el-radio>
        </el-radio-group>

        <!-- 简答 -->
        <el-input
            v-else
            v-model="currentAnswer"
            type="textarea"
            :rows="4"
            :disabled="!!currentFeedback"
            maxlength="500"
            show-word-limit
            placeholder="请简要作答（整组提交后由系统按参考答案要点评分）"
        />

        <div class="question-actions">
          <el-button v-if="!currentFeedback" type="primary" @click="submitCurrent">提交本题</el-button>
          <el-button v-else type="primary" @click="nextQuestion">
            {{ isLast ? '提交训练结果' : '下一题' }}
          </el-button>
        </div>

        <!-- 即时反馈 -->
        <el-alert
            v-if="currentFeedback"
            :type="currentFeedback.correct === false ? 'error' : 'success'"
            :closable="false"
            class="feedback-alert"
        >
          <template #title>
            {{ currentFeedback.correct === false ? '回答有误' : (currentFeedback.correct === true ? '回答正确' : '简答已记录，待系统判分') }}
          </template>
          <div class="feedback-body">
            <div><strong>参考答案：</strong>{{ currentQuestion.correctAnswer }}</div>
            <div v-if="currentQuestion.analysis"><strong>解析：</strong>{{ currentQuestion.analysis }}</div>
          </div>
        </el-alert>
      </div>

      <div class="quiz-actions">
        <el-button :icon="RefreshLeft" @click="restart">放弃本轮</el-button>
      </div>
    </template>

    <!-- ═══ 阶段3：训练结果 ═══ -->
    <template v-else-if="stage === 'result' && result">
      <div class="result-card">
        <h2 class="result-title">本轮训练完成 🎉</h2>
        <div class="result-score">
          <span class="score-num">{{ result.accuracy }}</span>
          <span class="score-unit">分</span>
        </div>
        <div class="result-sub">共 {{ result.total }} 题 · 答对 {{ result.correctCount }} 题</div>

        <div v-if="result.pointChanges.length" class="point-changes">
          <h3 class="changes-title">知识点掌握度变化</h3>
          <div v-for="pc in result.pointChanges" :key="pc.pointId" class="change-item">
            <span class="change-name">{{ pc.pointName }}</span>
            <span class="change-value">{{ pc.before }} → {{ pc.after }}</span>
            <el-tag size="small" :type="pc.after > pc.before ? 'success' : 'danger'" effect="plain">
              {{ pc.after > pc.before ? '+' + (pc.after - pc.before) : (pc.after - pc.before) }}
            </el-tag>
          </div>
        </div>

        <div v-if="result.feedbacks.length" class="result-feedbacks">
          <h3 class="changes-title">答题回顾</h3>
          <div v-for="fb in result.feedbacks" :key="fb.questionId" class="fb-item" :class="{ 'fb-item--wrong': !fb.correct }">
            <span class="fb-mark">{{ fb.correct ? '✓' : '✗' }}</span>
            <span class="fb-answer">正确答案：{{ fb.correctAnswer }}</span>
          </div>
        </div>

        <div class="result-actions">
          <el-button type="primary" :icon="RefreshLeft" @click="restart">再练一轮</el-button>
          <el-button :icon="Notebook" @click="goWrongBook">查看错题本</el-button>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.strengthen-page {
  padding: 24px;
  max-width: 820px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 18px;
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

.focused-problems {
  margin-top: 14px;
}

.focused-problem-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.focused-problem-list .el-button + .el-button {
  margin-left: 0;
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
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 14px 0;
}

.stat-num {
  font-size: 24px;
  font-weight: bold;
  color: var(--tutor-primary);
}

.stat-label {
  font-size: 12px;
  color: var(--tutor-muted);
}

.plan-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 20px 24px;
}

.plan-title {
  margin: 0 0 14px;
  font-size: 16px;
  color: var(--tutor-ink);
}

.weak-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}

.weak-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  border-radius: 999px;
  padding: 6px 12px;
}

.chip-name {
  font-size: 13px;
  color: #b91c1c;
}

.chip-mastery {
  font-size: 12px;
  color: #ef4444;
  font-weight: 600;
}

.plan-empty {
  font-size: 13px;
  color: #94a3b8;
  margin-bottom: 20px;
  display: flex;
  align-items: center;
}

.generate-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.generate-label {
  font-size: 13px;
  color: var(--tutor-muted);
}

/* ── 答题阶段 ── */
.quiz-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 20px;
}

.quiz-head .el-progress {
  flex: 1;
}

.quiz-answered {
  font-size: 12px;
  color: #94a3b8;
  flex-shrink: 0;
}

.question-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 24px;
}

.question-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.question-point {
  margin-left: auto;
  font-size: 12px;
  color: #94a3b8;
}

.question-stem {
  font-size: 16px;
  color: var(--tutor-ink);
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
  color: var(--tutor-primary);
}

.question-actions {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

.feedback-alert {
  margin-top: 16px;
}

.feedback-body {
  font-size: 13px;
  line-height: 1.8;
  margin-top: 6px;
}

.quiz-actions {
  margin-top: 16px;
  display: flex;
  justify-content: center;
}

/* ── 结果阶段 ── */
.result-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 36px 32px;
  text-align: center;
}

.result-title {
  margin: 0 0 16px;
  font-size: 20px;
  color: var(--tutor-ink);
}

.result-score {
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 4px;
}

.score-num {
  font-size: 52px;
  font-weight: bold;
  color: var(--tutor-primary);
}

.score-unit {
  font-size: 16px;
  color: var(--tutor-muted);
}

.result-sub {
  font-size: 13px;
  color: var(--tutor-muted);
  margin-bottom: 24px;
}

.point-changes,
.result-feedbacks {
  text-align: left;
  max-width: 520px;
  margin: 0 auto 20px;
}

.changes-title {
  margin: 0 0 10px;
  font-size: 15px;
  color: var(--tutor-ink);
}

.change-item {
  display: flex;
  align-items: center;
  gap: 10px;
  border: 1px solid var(--tutor-border);
  border-radius: 8px;
  padding: 9px 12px;
  margin-bottom: 6px;
}

.change-name {
  flex: 1;
  font-size: 13px;
  color: #334155;
}

.change-value {
  font-size: 13px;
  color: var(--tutor-muted);
  font-family: monospace;
}

.fb-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: #16a34a;
  padding: 4px 0;
}

.fb-item--wrong {
  color: #dc2626;
}

.fb-mark {
  font-weight: bold;
  width: 18px;
}

.result-actions {
  display: flex;
  justify-content: center;
  gap: 12px;
}

@media (max-width: 550px) {
  .stats-bar { gap: 8px; }
  .result-actions { flex-wrap: wrap; gap: 8px; }
  .result-actions .el-button + .el-button { margin-left: 0; }
}

</style>

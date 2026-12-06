<script setup>
import { ref, computed, onMounted, onActivated } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()

// 客观题库中心：选择/判断/简答（assessment_question 216 题，按语言/主题/题型/难度浏览）
const loading = ref(false)
const questions = ref([])
const total = ref(0)

// 筛选表单
const queryForm = ref({
  current: 1,
  pageSize: 10,
  language: '',
  theme: '',
  type: '',
  difficulty: ''
})

// 语言选项（value 与题库 language 字段一致）
const languageOptions = [
  { label: 'Java', value: 'java' },
  { label: 'Python', value: 'python' },
  { label: 'C++', value: 'cpp' },
  { label: 'Go', value: 'go' },
  { label: 'JavaScript', value: 'javascript' }
]

// 主题选项：从知识树接口按语言动态取（tag + 名称）
const themeTree = ref([])
const themeOptions = computed(() => {
  const lang = themeTree.value.find(l => l.name === currentLanguageName())
  if (!lang) return []
  return lang.children.map(t => ({ label: t.name, value: t.name }))
})
const currentLanguageName = () => {
  const opt = languageOptions.find(o => o.value === queryForm.value.language)
  return opt ? opt.label : ''
}

const fetchThemes = async () => {
  try {
    const res = await axios.get('/api/knowledge/tree')
    if (res.data.code === 0) {
      themeTree.value = res.data.data || []
    }
  } catch (err) {
    // 主题下拉加载失败时仍可按语言/题型/难度筛选
  }
}

const fetchBank = async () => {
  loading.value = true
  try {
    const params = {
      current: queryForm.value.current,
      pageSize: queryForm.value.pageSize
    }
    if (queryForm.value.language) params.language = queryForm.value.language
    if (queryForm.value.theme) params.theme = queryForm.value.theme
    if (queryForm.value.type) params.type = queryForm.value.type
    if (queryForm.value.difficulty) params.difficulty = queryForm.value.difficulty
    const res = await axios.get('/api/question-bank/page', { params })
    if (res.data.code === 0) {
      questions.value = res.data.data.records || []
      total.value = res.data.data.total || 0
    } else {
      ElMessage.error(res.data.message || '题库加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接题库服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}

// 学习路线「去练习」会带 language/theme query，题库筛选项需同步回显
const applyRouteQuery = () => {
  const language = route.query.language
  const theme = route.query.theme
  if (language) queryForm.value.language = String(language)
  if (theme) queryForm.value.theme = String(theme)
}

onActivated(() => {
  applyRouteQuery()
  fetchBank()
})

// 筛选变化时回第一页并查询
const handleQuery = () => {
  queryForm.value.current = 1
  fetchBank()
}
const handleReset = () => {
  queryForm.value = { current: 1, pageSize: 10, language: '', theme: '', type: '', difficulty: '' }
  if (route.query.language || route.query.theme) {
    router.replace({ path: '/workspace/practice/problems' })
    return
  }
  fetchBank()
}
const handleLanguageChange = () => {
  // 语言切换后主题选项重置
  queryForm.value.theme = ''
  handleQuery()
}
const handlePageChange = () => fetchBank()

// 题目详情弹窗
const dialogVisible = ref(false)
const currentQuestion = ref(null)
const showAnswer = ref(false)

const openQuestion = (q) => {
  currentQuestion.value = q
  showAnswer.value = false
  dialogVisible.value = true
}

const typeText = (type) => ({ choice: '选择题', judge: '判断题', short_answer: '简答题' }[type] || type)
const typeTagType = (type) => ({ choice: 'primary', judge: 'warning', short_answer: 'success' }[type] || 'info')
const difficultyText = (d) => d === 'easy' ? '入门' : (d === 'hard' ? '困难' : '中等')
const difficultyType = (d) => d === 'easy' ? 'success' : (d === 'hard' ? 'danger' : 'warning')

// 判断题答案展示（T/F → 正确/错误）
const answerText = (q) => {
  if (q.type === 'judge') {
    return q.correctAnswer === 'T' ? '正确' : '错误'
  }
  return q.correctAnswer
}

// 学习会话埋点
onMounted(() => {
  fetchThemes()
  axios.post('/api/session/start', { sessionType: 'practice' }).catch(() => {})
})
</script>

<template>
  <div class="bank-page">
    <div class="page-head">
      <h2 class="page-title">题库中心</h2>
      <p class="page-desc">浏览全部选择、判断、简答客观题（5 语言 216 题），按语言/主题/题型/难度筛选，点击题目查看答案与解析。</p>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-card">
      <div class="filter-row">
        <el-select v-model="queryForm.language" placeholder="语言" style="width: 130px" clearable @change="handleLanguageChange">
          <el-option v-for="l in languageOptions" :key="l.value" :label="l.label" :value="l.value" />
        </el-select>
        <el-select v-model="queryForm.theme" placeholder="主题" style="width: 160px" clearable @change="handleQuery">
          <el-option v-for="t in themeOptions" :key="t.value" :label="t.label" :value="t.value" />
        </el-select>
        <el-select v-model="queryForm.type" placeholder="题型" style="width: 120px" clearable @change="handleQuery">
          <el-option label="选择题" value="choice" />
          <el-option label="判断题" value="judge" />
          <el-option label="简答题" value="short_answer" />
        </el-select>
        <el-select v-model="queryForm.difficulty" placeholder="难度" style="width: 120px" clearable @change="handleQuery">
          <el-option label="入门" value="easy" />
          <el-option label="中等" value="medium" />
          <el-option label="困难" value="hard" />
        </el-select>
        <el-button type="primary" icon="Search" @click="handleQuery">查询</el-button>
        <el-button icon="Refresh" @click="handleReset">重置</el-button>
      </div>
    </div>

    <!-- 题目列表 -->
    <div v-loading="loading" class="question-list">
      <el-empty v-if="!loading && !questions.length" description="没有符合条件的题目" />
      <div
          v-for="q in questions"
          :key="q.id"
          class="question-card"
          @click="openQuestion(q)"
      >
        <div class="question-meta">
          <el-tag size="small" :type="typeTagType(q.type)" effect="plain">{{ typeText(q.type) }}</el-tag>
          <el-tag size="small" :type="difficultyType(q.difficulty)" effect="plain">{{ difficultyText(q.difficulty) }}</el-tag>
          <el-tag size="small" type="info" effect="plain">{{ q.themeName }}</el-tag>
          <span class="question-tag">{{ q.knowledgeTag }}</span>
        </div>
        <div class="question-stem">{{ q.stem }}</div>
      </div>
    </div>

    <!-- 分页 -->
    <div class="pagination-footer">
      <span class="total-summary">共 <b>{{ total }}</b> 道题目</span>
      <el-pagination
          v-model:current-page="queryForm.current"
          v-model:page-size="queryForm.pageSize"
          :total="total"
          layout="prev, pager, next"
          background
          @current-change="handlePageChange"
      />
    </div>

    <!-- 题目详情弹窗 -->
    <el-dialog
        v-model="dialogVisible"
        :title="currentQuestion ? typeText(currentQuestion.type) : ''"
        width="640px"
        destroy-on-close
    >
      <div v-if="currentQuestion" class="question-detail">
        <div class="detail-meta">
          <el-tag size="small" :type="difficultyType(currentQuestion.difficulty)" effect="plain">{{ difficultyText(currentQuestion.difficulty) }}</el-tag>
          <el-tag size="small" type="info" effect="plain">{{ currentQuestion.themeName }}</el-tag>
          <span class="question-tag">{{ currentQuestion.knowledgeTag }}</span>
        </div>
        <div class="detail-stem">{{ currentQuestion.stem }}</div>

        <!-- 选择题选项 -->
        <div v-if="currentQuestion.type === 'choice'" class="option-list">
          <div class="option-item">
            <span class="option-label">A.</span>{{ currentQuestion.optionA }}
          </div>
          <div class="option-item">
            <span class="option-label">B.</span>{{ currentQuestion.optionB }}
          </div>
          <div v-if="currentQuestion.optionC" class="option-item">
            <span class="option-label">C.</span>{{ currentQuestion.optionC }}
          </div>
          <div v-if="currentQuestion.optionD" class="option-item">
            <span class="option-label">D.</span>{{ currentQuestion.optionD }}
          </div>
        </div>

        <!-- 答案与解析 -->
        <div class="answer-toggle">
          <el-button size="small" :type="showAnswer ? 'info' : 'primary'" @click="showAnswer = !showAnswer">
            {{ showAnswer ? '收起答案与解析' : '查看答案与解析' }}
          </el-button>
        </div>
        <div v-if="showAnswer" class="answer-block">
          <div class="answer-line">
            <span class="answer-label">参考答案：</span>
            <span class="answer-value">{{ answerText(currentQuestion) }}</span>
          </div>
          <div v-if="currentQuestion.analysis" class="analysis-line">
            <span class="answer-label">解析：</span>
            <span>{{ currentQuestion.analysis }}</span>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.bank-page {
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
  color: var(--tutor-ink);
}

.page-desc {
  margin: 0;
  font-size: 13px;
  color: var(--tutor-muted);
}

.filter-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 16px 20px;
  margin-bottom: 16px;
}

.filter-row {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 200px;
}

.question-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 16px 20px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.question-card:hover {
  border-color: var(--tutor-primary);
  box-shadow: 0 4px 12px rgba(59, 130, 246, 0.1);
  transform: translateY(-1px);
}

.question-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.question-tag {
  font-size: 12px;
  color: #94a3b8;
  font-family: monospace;
}

.question-stem {
  font-size: 14px;
  color: #334155;
  line-height: 1.7;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.pagination-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
}

.total-summary {
  font-size: 13px;
  color: var(--tutor-muted);
}

.total-summary b {
  color: var(--tutor-ink);
}

/* 弹窗内容 */
.question-detail {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.detail-meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.detail-stem {
  font-size: 15px;
  color: var(--tutor-ink);
  line-height: 1.8;
  font-weight: 500;
}

.option-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.option-item {
  font-size: 14px;
  color: #334155;
  line-height: 1.7;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 8px;
  padding: 8px 12px;
}

.option-label {
  font-weight: bold;
  color: var(--tutor-primary);
  margin-right: 8px;
}

.answer-toggle {
  display: flex;
  justify-content: center;
}

.answer-block {
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  border-left: 4px solid #10b981;
  border-radius: 8px;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.answer-line,
.analysis-line {
  font-size: 13.5px;
  color: #334155;
  line-height: 1.7;
}

.answer-label {
  font-weight: 600;
  color: #065f46;
}

.answer-value {
  font-weight: bold;
  color: var(--tutor-ink);
}

@media (max-width: 600px) {
  .filter-row { gap: 8px; }
  .filter-row :is(.el-select, .el-input) { max-width: 100%; }
}

</style>

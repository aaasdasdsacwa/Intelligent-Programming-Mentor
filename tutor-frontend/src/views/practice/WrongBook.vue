<script setup>
import { ref, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleClose, Aim, RefreshLeft, Check } from '@element-plus/icons-vue'

const router = useRouter()

const loading = ref(true)
const rows = ref([])
const total = ref(0)
const current = ref(1)
const pageSize = ref(10)

// 筛选
const filterType = ref('')
const filterStatus = ref('')

const statusMap = { 0: { text: '未掌握', type: 'danger' }, 1: { text: '已掌握', type: 'success' }, 2: { text: '已加强', type: 'primary' } }
const typeLabel = (t) => t === 'choice' ? '单选题' : (t === 'judge' ? '判断题' : (t === 'short_answer' ? '简答题' : '编程题'))
const typeTag = (t) => t === 'choice' ? 'primary' : (t === 'judge' ? 'warning' : (t === 'short_answer' ? 'success' : 'info'))

const load = async () => {
  loading.value = true
  try {
    const params = { current: current.value, pageSize: pageSize.value }
    if (filterType.value) params.questionType = filterType.value
    if (filterStatus.value !== null && filterStatus.value !== '') params.status = filterStatus.value
    const res = await axios.get('/api/wrong/page', { params })
    if (res.data.code === 0) {
      rows.value = res.data.data.records || []
      total.value = res.data.data.total || 0
    } else {
      ElMessage.error(res.data.message || '错题加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接错题本服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}
onActivated(load)

const handleFilter = () => {
  current.value = 1
  load()
}

const goProblem = (id) => router.push(`/problems/${id}`)
const goStrengthen = () => router.push('/workspace/practice/strengthen')

// ── 再练一次（客观题）──
const retryVisible = ref(false)
const retrying = ref(false)
const retryLoading = ref(false)
const retryQuestion = ref(null)
const retryAnswer = ref('')
const retryFeedback = ref(null)

const openRetry = async (row) => {
  retryVisible.value = true
  retryQuestion.value = null
  retryAnswer.value = ''
  retryFeedback.value = null
  retryLoading.value = true
  try {
    const res = await axios.get('/api/wrong/retry-question', { params: { id: row.id } })
    if (res.data.code === 0) {
      retryQuestion.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '取题失败')
      retryVisible.value = false
    }
  } catch (err) {
    ElMessage.error('无法连接错题本服务')
    retryVisible.value = false
  } finally {
    retryLoading.value = false
  }
}

const submitRetry = async () => {
  if (!retryQuestion.value || retrying.value) return
  if (!retryAnswer.value) {
    ElMessage.warning('请先作答')
    return
  }
  retrying.value = true
  try {
    const res = await axios.post('/api/wrong/retry', { id: retryQuestion.value.id, answer: retryAnswer.value })
    if (res.data.code === 0) {
      retryFeedback.value = res.data.data
      ElMessage[res.data.data.correct ? 'success' : 'error'](res.data.data.correct ? '答对了！已标记为已加强' : '仍然答错，已累计错误次数')
      load()
    } else {
      ElMessage.error(res.data.message || '再练提交失败')
    }
  } catch (err) {
    ElMessage.error('无法连接错题本服务')
  } finally {
    retrying.value = false
  }
}

const markMastered = async (row) => {
  try {
    const res = await axios.post('/api/wrong/mark-mastered', { id: row.id })
    if (res.data.code === 0) {
      ElMessage.success('已标记为掌握')
      load()
    } else {
      ElMessage.error(res.data.message || '操作失败')
    }
  } catch (err) {
    ElMessage.error('无法连接错题本服务')
  }
}

const removeRow = (row) => {
  ElMessageBox.confirm('移除后将不再出现在错题本中，确定移除？', '移除错题', {
    confirmButtonText: '移除', cancelButtonText: '取消', type: 'warning'
  }).then(async () => {
    try {
      const res = await axios.post('/api/wrong/remove', { ids: [row.id] })
      if (res.data.code === 0) {
        ElMessage.success('已移除')
        load()
      } else {
        ElMessage.error(res.data.message || '操作失败')
      }
    } catch (err) {
      ElMessage.error('无法连接错题本服务')
    }
  }).catch(() => {})
}

const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'

const statusFilterOptions = [
  { label: '全部状态', value: '' },
  { label: '未掌握', value: 0 },
  { label: '已掌握', value: 1 },
  { label: '已加强', value: 2 }
]

// 学习会话埋点
onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'practice' }).catch(() => {})
})
</script>

<template>
  <div class="wrongbook-page">
    <div class="page-head">
      <div>
        <h2 class="page-title">错题本</h2>
        <p class="page-desc">编程题未通过与客观题答错都会沉淀到这里——反复练习错题，直到真正掌握。</p>
      </div>
      <el-button type="primary" :icon="Aim" @click="goStrengthen">生成强化训练</el-button>
    </div>

    <!-- 筛选条 -->
    <div class="filter-bar">
      <el-radio-group v-model="filterType" @change="handleFilter">
        <el-radio-button value="">全部</el-radio-button>
        <el-radio-button value="code">编程题</el-radio-button>
        <el-radio-button value="objective">客观题</el-radio-button>
      </el-radio-group>
      <el-select v-model="filterStatus" placeholder="状态" style="width: 130px" @change="handleFilter">
        <el-option v-for="opt in statusFilterOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
      </el-select>
      <span class="filter-total">共 {{ total }} 道错题</span>
    </div>

    <el-skeleton v-if="loading" :rows="6" animated />

    <!-- 空态 -->
    <div v-else-if="!rows.length" class="empty-card">
      <el-empty description="太棒了，暂无错题！去做几道题检验一下自己吧">
        <el-button type="primary" @click="goStrengthen">去强化训练</el-button>
      </el-empty>
    </div>

    <!-- 错题列表 -->
    <div v-else class="wrong-list">
      <div v-for="row in rows" :key="row.id" class="wrong-item">
        <div class="wrong-main">
          <el-tag size="small" :type="typeTag(row.type)" effect="plain" class="wrong-type">
            {{ typeLabel(row.type) }}
          </el-tag>
          <span class="wrong-title" @click="row.questionType === 'objective' ? openRetry(row) : goProblem(row.questionId)">
            {{ row.title }}
          </span>
          <el-tag size="small" effect="plain" class="wrong-diff">{{ row.difficulty }}</el-tag>
        </div>
        <div class="wrong-meta">
          <span v-if="row.knowledgePointName" class="wrong-point">知识点：{{ row.knowledgePointName }}</span>
          <span class="wrong-count">错 {{ row.wrongCount }} 次</span>
          <span class="wrong-time">{{ formatTime(row.lastWrongTime) }}</span>
          <el-tag size="small" :type="statusMap[row.masteryStatus].type" effect="plain">
            {{ statusMap[row.masteryStatus].text }}
          </el-tag>
        </div>
        <div class="wrong-actions">
          <el-button v-if="row.questionType === 'objective'" size="small" :icon="RefreshLeft" @click="openRetry(row)">
            再练一次
          </el-button>
          <el-button v-else size="small" type="primary" @click="goProblem(row.questionId)">去练习</el-button>
          <el-button v-if="row.masteryStatus !== 1" size="small" :icon="Check" @click="markMastered(row)">
            标记已掌握
          </el-button>
          <el-button size="small" type="danger" plain :icon="CircleClose" @click="removeRow(row)">移除</el-button>
        </div>
      </div>
    </div>

    <!-- 分页 -->
    <div v-if="total > pageSize" class="pager">
      <el-pagination
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="current"
          @current-change="(p) => { current = p; load() }"
      />
    </div>

    <!-- 再练一次 dialog -->
    <el-dialog v-model="retryVisible" title="再练一次" width="620px" :close-on-click-modal="false">
      <el-skeleton v-if="retryLoading" :rows="4" animated />
      <template v-else-if="retryQuestion">
        <div class="retry-stem">{{ retryQuestion.stem }}</div>
        <div class="retry-body">
          <el-radio-group v-if="retryQuestion.type !== 'short_answer'" v-model="retryAnswer" class="retry-options">
            <el-radio
                v-for="(opt, idx) in retryQuestion.options"
                :key="idx"
                :value="retryQuestion.type === 'judge' ? (idx === 0 ? 'T' : 'F') : String.fromCharCode(65 + idx)"
                border
            >
              {{ retryQuestion.type === 'judge' ? opt : String.fromCharCode(65 + idx) + '. ' + opt }}
            </el-radio>
          </el-radio-group>
          <el-input
              v-else
              v-model="retryAnswer"
              type="textarea"
              :rows="3"
              placeholder="请简要作答（系统将按参考答案要点评分）"
          />
        </div>
        <el-alert v-if="retryFeedback" :type="retryFeedback.correct ? 'success' : 'error'" :closable="false" class="retry-feedback">
          <template #title>
            {{ retryFeedback.correct ? '回答正确，已标记为已加强' : '仍然答错，已累计错误次数' }}
          </template>
          <div class="retry-feedback-body">
            <div><strong>正确答案：</strong>{{ retryFeedback.correctAnswer }}</div>
            <div v-if="retryFeedback.reason"><strong>评分说明：</strong>{{ retryFeedback.reason }}</div>
            <div v-if="retryFeedback.analysis"><strong>解析：</strong>{{ retryFeedback.analysis }}</div>
          </div>
        </el-alert>
      </template>
      <template #footer>
        <el-button @click="retryVisible = false">关闭</el-button>
        <el-button v-if="!retryFeedback" type="primary" :loading="retrying" @click="submitRetry">提交答案</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.wrongbook-page {
  padding: 24px;
  max-width: 900px;
  margin: 0 auto;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 16px;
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

.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.filter-total {
  font-size: 12px;
  color: #94a3b8;
}

.empty-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 32px;
}

.wrong-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.wrong-item {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 14px 16px;
}

.wrong-main {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.wrong-type {
  flex-shrink: 0;
}

.wrong-title {
  font-size: 14px;
  color: #0f172a;
  font-weight: 500;
  cursor: pointer;
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wrong-title:hover {
  color: #3b82f6;
}

.wrong-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: #94a3b8;
  margin-bottom: 8px;
}

.wrong-point {
  color: #64748b;
}

.wrong-count {
  color: #ef4444;
}

.wrong-actions {
  display: flex;
  gap: 8px;
}

.pager {
  margin-top: 16px;
  display: flex;
  justify-content: center;
}

.retry-stem {
  font-size: 15px;
  color: #0f172a;
  line-height: 1.7;
  margin-bottom: 14px;
}

.retry-body {
  margin-bottom: 8px;
}

.retry-options {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
  width: 100%;
}

.retry-feedback {
  margin-top: 12px;
}

.retry-feedback-body {
  font-size: 13px;
  line-height: 1.8;
  margin-top: 6px;
}
</style>

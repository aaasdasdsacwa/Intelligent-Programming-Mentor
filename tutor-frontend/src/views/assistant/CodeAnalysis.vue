<script setup>
import { ref, computed, nextTick, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage, ElMessageBox } from 'element-plus'
import { marked } from 'marked'
import { DataLine, Delete, Refresh, DocumentCopy } from '@element-plus/icons-vue'
import { streamSse } from '../../utils/sse'

defineOptions({ name: 'CodeAnalysis' })

const router = useRouter()

const STATUS_MAP = {
  0: { text: '通过', type: 'success' },
  1: { text: '答案错误', type: 'danger' },
  2: { text: '编译错误', type: 'warning' },
  3: { text: '运行异常', type: 'danger' },
  4: { text: '运行超时', type: 'warning' }
}

const tab = ref('submissions')       // submissions 待诊断提交 / history 分析存档
const submissions = ref([])
const submitLoading = ref(true)
const records = ref([])
const selected = ref(null)           // 当前选中的提交
const report = ref('')
const reportMeta = ref(null)
const streaming = ref(false)
const viewingRecordId = ref(null)
const reportBody = ref(null)

const renderedReport = computed(() => (report.value ? marked.parse(report.value) : ''))

const statusOf = (status) => STATUS_MAP[status] || { text: '未知', type: 'info' }

const scrollReport = () => {
  nextTick(() => {
    if (reportBody.value) reportBody.value.scrollTop = reportBody.value.scrollHeight
  })
}

const loadSubmissions = async () => {
  submitLoading.value = true
  try {
    const res = await axios.post('/api/judge/list/page', { current: 1, pageSize: 20 })
    if (res.data.code === 0) submissions.value = res.data.data.records || []
  } catch (err) {
    ElMessage.error('提交记录加载失败，请确认后端已启动')
  } finally {
    submitLoading.value = false
  }
}

const loadRecords = async () => {
  try {
    const res = await axios.get('/api/analysis/records', { params: { limit: 30 } })
    if (res.data.code === 0) records.value = res.data.data || []
  } catch (err) {
    // 历史列表拉取失败不影响新建诊断
  }
}

const selectSubmission = (submit) => {
  if (streaming.value) return
  selected.value = submit
  viewingRecordId.value = null
  report.value = ''
  reportMeta.value = null
}

const analyze = async () => {
  if (!selected.value || streaming.value) return

  streaming.value = true
  viewingRecordId.value = null
  report.value = ''
  reportMeta.value = null

  try {
    await streamSse('/api/analysis/stream', { submissionId: selected.value.id }, {
      onToken: (token) => {
        report.value += token
        scrollReport()
      },
      onEvent: (name, payload) => {
        if (name === 'meta') reportMeta.value = payload
        if (name === 'complete') loadRecords()
        if (name === 'error') report.value += `\n\n❌ ${payload.message || 'AI 诊断服务异常'}`
      }
    })
  } catch (err) {
    report.value += `\n\n❌ ${err.message || '无法连接 AI 诊断服务'}`
    ElMessage.error(err.message || '无法连接 AI 诊断服务')
  } finally {
    streaming.value = false
  }
}

const openRecord = async (record) => {
  if (streaming.value) return
  try {
    const res = await axios.get('/api/analysis/record', { params: { id: record.id } })
    if (res.data.code === 0) {
      const detail = res.data.data
      report.value = detail.analysisContent || ''
      reportMeta.value = { problemTitle: detail.problemTitle, targetType: detail.targetType }
      viewingRecordId.value = detail.id
      selected.value = null
      nextTick(() => { if (reportBody.value) reportBody.value.scrollTop = 0 })
    }
  } catch (err) {
    ElMessage.error('分析详情加载失败')
  }
}

const removeRecord = async (record) => {
  try {
    await ElMessageBox.confirm('确定删除这条分析记录吗？', '删除记录', { type: 'warning' })
  } catch (err) {
    return
  }
  try {
    const res = await axios.post('/api/analysis/record/delete', { id: record.id })
    if (res.data.code === 0) {
      ElMessage.success('已删除')
      if (viewingRecordId.value === record.id) {
        report.value = ''
        reportMeta.value = null
        viewingRecordId.value = null
      }
      loadRecords()
    }
  } catch (err) {
    ElMessage.error('删除失败')
  }
}

const goProblem = (problemId) => router.push(`/problems/${problemId}`)

const refreshAll = () => {
  loadSubmissions()
  loadRecords()
}

onMounted(() => {
  refreshAll()
  axios.post('/api/session/start', { sessionType: 'assistant' }).catch(() => {})
})

onActivated(refreshAll)
</script>

<template>
  <div class="analysis-page">
    <!-- ═══ 左侧：选提交 / 看存档 ═══ -->
    <aside class="analysis-side">
      <div class="side-head">
        <el-radio-group v-model="tab" size="small">
          <el-radio-button value="submissions">待诊断提交</el-radio-button>
          <el-radio-button value="history">分析存档</el-radio-button>
        </el-radio-group>
        <el-button size="small" text :icon="Refresh" @click="refreshAll" />
      </div>

      <!-- 提交记录 -->
      <div v-show="tab === 'submissions'" class="side-list">
        <el-skeleton v-if="submitLoading" :rows="6" animated />
        <div v-else-if="!submissions.length" class="side-empty">
          还没有提交记录，先去编程题里写一道吧
        </div>
        <div
            v-for="submit in submissions"
            :key="submit.id"
            class="list-item"
            :class="{ 'list-item--active': selected && selected.id === submit.id }"
            @click="selectSubmission(submit)"
        >
          <div class="item-title">{{ submit.problemTitle || ('题目 #' + submit.problemId) }}</div>
          <div class="item-meta">
            <el-tag size="small" :type="statusOf(submit.status).type" effect="plain">
              {{ statusOf(submit.status).text }}
            </el-tag>
            <span class="meta-lang">{{ submit.language }}</span>
            <span class="meta-time">{{ submit.createTime }}</span>
          </div>
        </div>
      </div>

      <!-- 分析存档 -->
      <div v-show="tab === 'history'" class="side-list">
        <div v-if="!records.length" class="side-empty">还没有分析记录</div>
        <div
            v-for="record in records"
            :key="record.id"
            class="list-item"
            :class="{ 'list-item--active': viewingRecordId === record.id }"
            @click="openRecord(record)"
        >
          <div class="item-row">
            <div class="item-title">{{ record.problemTitle || ('题目 #' + record.problemId) }}</div>
            <el-icon class="item-del" @click.stop="removeRecord(record)"><Delete /></el-icon>
          </div>
          <div class="item-meta">
            <el-tag size="small" effect="plain" type="info">
              {{ record.targetType === 'submission' ? '提交诊断' : '现场诊断' }}
            </el-tag>
            <span class="meta-time">{{ record.createTime }}</span>
          </div>
        </div>
      </div>
    </aside>

    <!-- ═══ 右侧：报告区 ═══ -->
    <section class="analysis-main">
      <div class="main-head">
        <div class="head-info">
          <h3 class="head-title">
            {{ reportMeta ? reportMeta.problemTitle : (selected ? selected.problemTitle : 'AI 代码分析') }}
          </h3>
          <p class="head-desc" v-if="selected">
            <el-tag size="small" :type="statusOf(selected.status).type" effect="plain">
              {{ statusOf(selected.status).text }}
            </el-tag>
            <span class="head-lang">{{ selected.language }}</span>
            <span class="head-time">{{ selected.createTime }}</span>
          </p>
          <p class="head-desc" v-else-if="!reportMeta">
            选一条提交记录生成诊断报告；报告会结合判题结果、你在这题上的历史错误和相关知识点掌握度。
          </p>
        </div>
        <div class="head-actions">
          <el-button
              v-if="selected"
              :icon="DocumentCopy"
              @click="goProblem(selected.problemId)"
          >去改这道题</el-button>
          <el-button
              type="primary"
              :icon="DataLine"
              :loading="streaming"
              :disabled="!selected"
              @click="analyze"
          >{{ streaming ? '诊断中…' : '开始诊断' }}</el-button>
        </div>
      </div>

      <!-- 选中提交后的代码预览 -->
      <div class="code-preview" v-if="selected && !report">
        <div class="preview-label">提交的代码</div>
        <pre class="preview-code">{{ selected.code }}</pre>
        <div class="preview-error" v-if="selected.errorMsg">
          <div class="preview-label">报错信息</div>
          <pre class="preview-code preview-code--error">{{ selected.errorMsg }}</pre>
        </div>
      </div>

      <div ref="reportBody" class="report-body" v-else-if="report">
        <div class="markdown-body" v-html="renderedReport"></div>
        <div class="report-streaming" v-if="streaming">导师正在逐段生成报告…</div>
      </div>

      <div class="report-empty" v-else>
        <div class="empty-icon">🔍</div>
        <p>左侧选择一条提交记录，即可生成带学情上下文的诊断报告</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.analysis-page {
  display: flex;
  gap: 16px;
  padding: 20px;
  height: calc(100vh - 100px);
}

/* ── 左侧栏 ── */
.analysis-side {
  width: 300px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  overflow: hidden;
}

.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-bottom: 1px solid #f1f5f9;
  background: #f8fafc;
}

.side-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.side-empty {
  font-size: 12.5px;
  color: #cbd5e1;
  text-align: center;
  padding: 40px 16px;
  line-height: 1.7;
}

.list-item {
  padding: 10px 12px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s;
}

.list-item:hover {
  background: #f8fafc;
}

.list-item--active {
  background: #eff6ff;
}

.item-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.item-title {
  flex: 1;
  font-size: 13px;
  color: #334155;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.item-del {
  color: #cbd5e1;
  flex-shrink: 0;
}

.item-del:hover {
  color: #ef4444;
}

.item-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
}

.meta-lang {
  font-size: 11.5px;
  color: var(--tutor-muted);
  font-family: Consolas, Monaco, monospace;
}

.meta-time {
  font-size: 11px;
  color: #94a3b8;
  margin-left: auto;
}

/* ── 右侧主区 ── */
.analysis-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  overflow: hidden;
}

.main-head {
  display: flex;
  align-items: flex-start;
  gap: 16px;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
}

.head-info {
  flex: 1;
  min-width: 0;
}

.head-title {
  margin: 0 0 6px;
  font-size: 16px;
  color: var(--tutor-ink);
}

.head-desc {
  margin: 0;
  font-size: 12.5px;
  color: #94a3b8;
  display: flex;
  align-items: center;
  gap: 10px;
  line-height: 1.7;
}

.head-lang {
  font-family: Consolas, Monaco, monospace;
  color: var(--tutor-muted);
}

.head-actions {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

.code-preview {
  flex: 1;
  overflow-y: auto;
  padding: 18px 20px;
}

.preview-label {
  font-size: 12px;
  color: #94a3b8;
  margin-bottom: 6px;
}

.preview-code {
  background: #0f172a;
  color: #e2e8f0;
  border-radius: 8px;
  padding: 14px 16px;
  font-size: 12.5px;
  line-height: 1.7;
  font-family: Consolas, Monaco, 'Courier New', monospace;
  overflow-x: auto;
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

.preview-error {
  margin-top: 16px;
}

.preview-code--error {
  background: #fef2f2;
  color: #b91c1c;
  border: 1px solid #fecaca;
}

.report-body {
  flex: 1;
  overflow-y: auto;
  padding: 20px 24px;
}

.report-streaming {
  margin-top: 14px;
  font-size: 12px;
  color: #94a3b8;
}

.report-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #cbd5e1;
}

.empty-icon {
  font-size: 40px;
  margin-bottom: 10px;
}

.report-empty p {
  font-size: 13px;
  margin: 0;
}

/* ── Markdown 正文排版（marked 输出） ── */
.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  font-size: 15.5px;
  color: var(--tutor-ink);
  margin: 18px 0 8px;
}

.markdown-body :deep(p),
.markdown-body :deep(li) {
  font-size: 13.5px;
  color: #334155;
  line-height: 1.85;
  margin: 6px 0;
}

.markdown-body :deep(ol),
.markdown-body :deep(ul) {
  padding-left: 22px;
}

.markdown-body :deep(strong) {
  color: var(--tutor-ink);
}

.markdown-body :deep(code) {
  background: #eef2ff;
  color: #be185d;
  border-radius: 4px;
  padding: 2px 6px;
  font-size: 12.5px;
  font-family: Consolas, Monaco, 'Courier New', monospace;
}

.markdown-body :deep(pre) {
  background: #0f172a;
  border-radius: 8px;
  padding: 12px 14px;
  overflow: auto;
}

.markdown-body :deep(pre code) {
  background: transparent;
  color: #e2e8f0;
  padding: 0;
  font-size: 12.5px;
  line-height: 1.7;
}

.markdown-body :deep(blockquote) {
  margin: 10px 0;
  padding: 8px 14px;
  border-left: 3px solid #3b82f6;
  background: #f8fafc;
  border-radius: 0 8px 8px 0;
}

@media (max-width: 980px) {
  .analysis-page { flex-direction: column; height: auto; }
  .analysis-side { width: 100%; max-height: 330px; }
  .analysis-main { min-height: 460px; height: min(70dvh, 640px); }
}

</style>

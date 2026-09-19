<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import * as monaco from 'monaco-editor'
import { VideoPlay, CaretRight, Refresh } from '@element-plus/icons-vue'

// ── 题目选择 ──
const problems = ref([])
const problemLoading = ref(true)
const keyword = ref('')
const currentProblem = ref(null)

const loadProblems = async () => {
  problemLoading.value = true
  try {
    const res = await axios.post('/api/problem/list/page', {
      current: 1, pageSize: 50, title: keyword.value || undefined
    })
    if (res.data.code === 0) {
      problems.value = res.data.data.records || []
    } else {
      ElMessage.error(res.data.message || '题目列表加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接题目服务，请确认后端已启动')
  } finally {
    problemLoading.value = false
  }
}
onMounted(loadProblems)

const isSolved = (id) => localStorage.getItem(`solved_problem_${id}`) === '1'

const selectProblem = async (problem) => {
  currentProblem.value = problem
  judgeResult.value = null
  activeTab.value = 'judge'
  // 完整详情（描述含输入输出格式）
  try {
    const res = await axios.get(`/api/problem/get?id=${problem.id}`)
    if (res.data.code === 0) {
      currentProblem.value = res.data.data
    }
  } catch (err) { /* 列表数据已够用 */ }
  await nextTick()
  loadCodeIntoEditor()
}

// ── Monaco 编辑器 ──
const editorContainer = ref(null)
let editorInstance = null

const selectedLang = ref('java')
const langOptions = [
  { label: 'Java (JDK 17)', value: 'java' },
  { label: 'Python (Python 3)', value: 'python' },
  { label: 'C++ (G++ 17)', value: 'cpp' },
  { label: 'Go (Golang 1.20)', value: 'go' },
  { label: 'JavaScript (Node.js)', value: 'javascript' }
]

const defaultTemplates = {
  java: `import java.util.Scanner;\n\npublic class Main {\n    public static void main(String[] args) {\n        Scanner sc = new Scanner(System.in);\n        // 在此编写你的 Java 算法逻辑\n        \n    }\n}`,
  python: `# 在此编写你的 Python 3 算法逻辑\nimport sys\n\nfor line in sys.stdin:\n    # 处理标准输入流\n    pass`,
  cpp: `#include <iostream>\nusing namespace std;\n\nint main() {\n    // 在此编写你的 C++ 17 算法逻辑\n    \n    return 0;\n}`,
  go: `package main\n\nimport "fmt"\n\nfunc main() {\n    // 在此编写你的 Go 算法逻辑\n    \n}`,
  javascript: `const readline = require('readline');\nconst rl = readline.createInterface({\n    input: process.stdin,\n    output: process.stdout\n});\n\nrl.on('line', (line) => {\n    // 在此编写你的 JavaScript 算法逻辑\n    \n});`
}

const localCodeKey = computed(() => `code_editor_${currentProblem.value ? currentProblem.value.id : 0}_${selectedLang.value}`)

const initMonaco = () => {
  editorInstance = monaco.editor.create(editorContainer.value, {
    value: defaultTemplates[selectedLang.value],
    language: selectedLang.value,
    theme: 'vs-dark',
    automaticLayout: true,
    fontFamily: 'Consolas, "Fira Code", monospace',
    fontSize: 14,
    tabSize: 4,
    insertSpaces: true,
    minimap: { enabled: false }
  })
  editorInstance.onDidChangeModelContent(() => {
    if (currentProblem.value) {
      localStorage.setItem(localCodeKey.value, editorInstance.getValue())
    }
  })
}

const loadCodeIntoEditor = () => {
  if (!editorInstance) return
  const saved = localStorage.getItem(localCodeKey.value)
  editorInstance.setValue(saved || defaultTemplates[selectedLang.value])
}

const handleLangChange = (lang) => {
  if (!editorInstance) return
  monaco.editor.setModelLanguage(editorInstance.getModel(), lang)
  loadCodeIntoEditor()
}

onMounted(() => initMonaco())
onBeforeUnmount(() => { if (editorInstance) editorInstance.dispose() })

// ── 运行 / 提交 ──
const activeTab = ref('judge')
const customInput = ref('')
const runLoading = ref(false)
const submitLoading = ref(false)
const judgeResult = ref(null)

const statusText = (s) => ({ 0: '通过 AC', 1: '答案错误 WA', 2: '编译错误 CE', 3: '运行错误 RE', 4: '超时 TLE' })[s] || '未知'

const handleRunDebug = async () => {
  if (!editorInstance) return
  const userCode = editorInstance.getValue()
  if (!userCode.trim()) {
    ElMessage.warning('代码内容不能为空')
    return
  }
  runLoading.value = true
  judgeResult.value = null
  activeTab.value = 'judge'
  try {
    const res = await axios.post('/api/judge/run', {
      code: userCode, language: selectedLang.value, input: customInput.value
    })
    if (res.data.code === 0) {
      judgeResult.value = { ...res.data.data, isDebug: true }
      ElMessage.success('调试代码运行完成')
    } else {
      ElMessage.error(res.data.message || '运行失败')
    }
  } catch (err) {
    ElMessage.error('无法连接沙箱运行，请确保本地 Docker 正常启动且开启 2375 端口')
  } finally {
    runLoading.value = false
  }
}

const handleSubmitCode = async () => {
  if (!editorInstance || !currentProblem.value) return
  const userCode = editorInstance.getValue()
  if (!userCode.trim()) {
    ElMessage.warning('提交的代码内容不能为空')
    return
  }
  submitLoading.value = true
  judgeResult.value = null
  activeTab.value = 'judge'
  let res
  try {
    res = await axios.post('/api/judge/submit', {
      problemId: currentProblem.value.id, code: userCode, language: selectedLang.value
    })
  } catch (err) {
    ElMessage.error('评测超时，请确保本地 Docker 正常启动且开启了 2375 端口')
    submitLoading.value = false
    return
  }
  submitLoading.value = false
  if (res && res.data.code === 0) {
    judgeResult.value = res.data.data
    const isAccepted = judgeResult.value && judgeResult.value.status === 0
    ElMessage({
      message: isAccepted ? '🟢 恭喜你，测试点全部通过！' : '🔴 答案未通过，已自动收录到错题本。',
      type: isAccepted ? 'success' : 'warning'
    })
    if (isAccepted) {
      localStorage.setItem(`solved_problem_${currentProblem.value.id}`, '1')
    }
  } else {
    ElMessage.error(res.data.message || '提交失败')
  }
}

const diffTag = (d) => d === 'easy' ? 'success' : (d === 'hard' ? 'danger' : 'warning')

// 学习会话埋点
onMounted(() => {
  axios.post('/api/session/start', { sessionType: 'coding' }).catch(() => {})
})
</script>

<template>
  <div class="editor-page">
    <!-- 左栏：题目选择器 -->
    <div class="problem-panel">
      <div class="panel-head">
        <span class="panel-title">题目列表</span>
      </div>
      <el-input
          v-model="keyword"
          placeholder="搜索题目"
          clearable
          size="small"
          class="search-box"
          @keyup.enter="loadProblems"
          @clear="loadProblems"
      >
        <template #append>
          <el-button :icon="Refresh" @click="loadProblems" />
        </template>
      </el-input>
      <el-skeleton v-if="problemLoading" :rows="6" animated />
      <div v-else class="problem-list">
        <div
            v-for="p in problems"
            :key="p.id"
            class="problem-item"
            :class="{ 'problem-item--active': currentProblem && currentProblem.id === p.id }"
            @click="selectProblem(p)"
        >
          <div class="problem-row">
            <span class="problem-title">{{ p.id }}. {{ p.title }}</span>
            <span v-if="isSolved(p.id)" class="problem-solved">✓</span>
          </div>
          <el-tag size="small" :type="diffTag(p.difficulty)" effect="plain">{{ p.difficulty }}</el-tag>
        </div>
        <div v-if="!problems.length" class="panel-empty">暂无题目</div>
      </div>
    </div>

    <!-- 右栏：编辑器工作台 -->
    <div class="work-panel">
      <template v-if="currentProblem">
        <!-- 题目描述 -->
        <div class="desc-card">
          <div class="desc-head">
            <h3 class="desc-title">{{ currentProblem.title }}</h3>
            <el-tag size="small" :type="diffTag(currentProblem.difficulty)" effect="plain">{{ currentProblem.difficulty }}</el-tag>
            <span class="desc-stats">
              提交 {{ currentProblem.submitCount ?? 0 }} · 通过 {{ currentProblem.acceptedCount ?? 0 }}
            </span>
          </div>
          <pre class="desc-body">{{ currentProblem.description }}</pre>
        </div>

        <!-- 编辑器 -->
        <div class="editor-bar">
          <el-select v-model="selectedLang" size="small" style="width: 170px" @change="handleLangChange">
            <el-option v-for="opt in langOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
          </el-select>
          <el-input
              v-model="customInput"
              size="small"
              placeholder="自拟输入（调试用，如：3 5）"
              class="custom-input"
          />
          <el-button size="small" :icon="CaretRight" :loading="runLoading" @click="handleRunDebug">运行</el-button>
          <el-button size="small" type="primary" :icon="VideoPlay" :loading="submitLoading" @click="handleSubmitCode">提交</el-button>
        </div>
        <div ref="editorContainer" class="editor-container"></div>

        <!-- 结果面板 -->
        <div v-if="judgeResult" class="result-panel" :class="judgeResult.status === 0 ? 'result-panel--ok' : 'result-panel--bad'">
          <div class="result-head">
            <span class="result-status">{{ judgeResult.isDebug ? '调试运行' : statusText(judgeResult.status) }}</span>
            <span v-if="judgeResult.runTime != null" class="result-time">耗时 {{ judgeResult.runTime }} ms</span>
          </div>
          <div v-if="judgeResult.output != null" class="result-row">
            <span class="result-label">输出</span>
            <pre class="result-pre">{{ judgeResult.output }}</pre>
          </div>
          <div v-if="judgeResult.expectedOutput != null" class="result-row">
            <span class="result-label">期望</span>
            <pre class="result-pre">{{ judgeResult.expectedOutput }}</pre>
          </div>
          <div v-if="judgeResult.errorMsg" class="result-row">
            <span class="result-label">错误</span>
            <pre class="result-pre result-pre--error">{{ judgeResult.errorMsg }}</pre>
          </div>
        </div>
      </template>

      <!-- 未选题空态 -->
      <div v-else class="work-empty">
        <el-empty description="从左侧选择一道题目开始编写代码，或用「自拟输入」自由调试">
          <template #image>
            <el-icon :size="60" color="#cbd5e1"><VideoPlay /></el-icon>
          </template>
        </el-empty>
      </div>
    </div>
  </div>
</template>

<style scoped>
.editor-page {
  display: flex;
  height: calc(100vh - 64px);
  overflow: hidden;
}

/* 左栏 */
.problem-panel {
  width: 280px;
  flex-shrink: 0;
  border-right: 1px solid #e2e8f0;
  background: #fff;
  display: flex;
  flex-direction: column;
}

.panel-head {
  padding: 16px 16px 10px;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}

.search-box {
  padding: 0 16px 10px;
}

.problem-list {
  flex: 1;
  overflow-y: auto;
  padding: 0 8px 8px;
}

.problem-item {
  padding: 10px 12px;
  border-radius: 8px;
  cursor: pointer;
  border: 1px solid transparent;
  transition: all 0.15s ease;
}

.problem-item:hover {
  background: #f8fafc;
}

.problem-item--active {
  background: #eff6ff;
  border-color: #bfdbfe;
}

.problem-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}

.problem-title {
  font-size: 13px;
  color: #334155;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.problem-solved {
  color: #22c55e;
  font-weight: bold;
}

.panel-empty {
  text-align: center;
  font-size: 13px;
  color: #94a3b8;
  padding: 24px 0;
}

/* 右栏 */
.work-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
  background: #f8fafc;
  padding: 16px;
  gap: 12px;
  min-width: 0;
}

.desc-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px 16px;
  flex-shrink: 0;
}

.desc-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.desc-title {
  margin: 0;
  font-size: 16px;
  color: #0f172a;
}

.desc-stats {
  margin-left: auto;
  font-size: 12px;
  color: #94a3b8;
}

.desc-body {
  margin: 0;
  font-size: 13px;
  color: #334155;
  line-height: 1.7;
  font-family: inherit;
  white-space: pre-wrap;
  word-break: break-word;
}

.editor-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.custom-input {
  flex: 1;
}

.editor-container {
  height: 380px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  overflow: hidden;
  flex-shrink: 0;
}

.result-panel {
  background: #fff;
  border-radius: 10px;
  padding: 12px 16px;
  flex-shrink: 0;
}

.result-panel--ok {
  border: 1px solid #bbf7d0;
}

.result-panel--bad {
  border: 1px solid #fecaca;
}

.result-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 6px;
}

.result-status {
  font-size: 14px;
  font-weight: 600;
}

.result-panel--ok .result-status {
  color: #16a34a;
}

.result-panel--bad .result-status {
  color: #dc2626;
}

.result-time {
  font-size: 12px;
  color: #94a3b8;
}

.result-row {
  display: flex;
  gap: 10px;
  margin-top: 4px;
}

.result-label {
  font-size: 12px;
  color: #64748b;
  flex-shrink: 0;
  width: 30px;
}

.result-pre {
  margin: 0;
  font-size: 13px;
  color: #334155;
  white-space: pre-wrap;
  word-break: break-all;
  font-family: Consolas, monospace;
}

.result-pre--error {
  color: #dc2626;
}

.work-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
}
</style>

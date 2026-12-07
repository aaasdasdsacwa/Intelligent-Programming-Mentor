<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Star, StarFilled } from '@element-plus/icons-vue'
import { marked } from 'marked'
import axios from 'axios'
// 核心：引入 Monaco 编辑器
import * as monaco from 'monaco-editor'
import { streamSse } from '../../utils/sse'

const route = useRoute()
const router = useRouter()

const problem = ref(null)
const problemLoading = ref(true)
const problemError = ref('')
const submitLoading = ref(false)
const aiLoading = ref(false)

// 阶段7：收藏
const favored = ref(false)
const favoriteLoading = ref(false)

// 评测与 AI 选项卡控制
const activeTab = ref('judge') // 'judge' 评测台 / 'hint' 渐进式提示 / 'ai' AI 报告
const judgeResult = ref(null)
const aiReport = ref('')

// 渐进式提示（阶段6）：层级由后端按已发放条数推进，前端无法跳级索要答案
const hintInfo = ref(null)
const hintLoading = ref(false)

const renderedAiReport = computed(() => (aiReport.value ? marked.parse(aiReport.value) : ''))
const renderMarkdown = (text) => (text ? marked.parse(text) : '')

// 编辑器实例与 DOM 节点
const editorContainer = ref(null)
let editorInstance = null
// 自拟输入参数绑定
const customInput = ref('')
const runLoading = ref(false)

// 🌟 1. 新增：支持的多语言选项
const langOptions = [
  { label: 'Java (JDK 17)', value: 'java' },
  { label: 'Python (Python 3)', value: 'python' },
  { label: 'C++ (G++ 17)', value: 'cpp' },
  { label: 'Go (Golang 1.20)', value: 'go' },
  { label: 'JavaScript (Node.js)', value: 'javascript' }
]
const fromRoadmap = computed(() => route.query.from === 'roadmap')
const requestedLang = typeof route.query.language === 'string' ? route.query.language.toLowerCase() : ''
const routeLang = requestedLang === 'c++' ? 'cpp' : requestedLang
const selectedLang = ref(fromRoadmap.value && langOptions.some(lang => lang.value === routeLang) ? routeLang : 'java')
const exitPractice = () => router.push(fromRoadmap.value ? { name: 'Roadmap' } : { name: 'CodingProblems' })

// 🌟 2. 新增：多语言专属初始化代码模板
const defaultTemplates = {
  java: `import java.util.Scanner;\n\npublic class Main {\n    public static void main(String[] args) {\n        Scanner sc = new Scanner(System.in);\n        // 在此编写你的 Java 算法逻辑\n        \n    }\n}`,
  python: `# 在此编写你的 Python 3 算法逻辑\nimport sys\n\nfor line in sys.stdin:\n    # 处理标准输入流\n    pass`,
  cpp: `#include <iostream>\nusing namespace std;\n\nint main() {\n    // 在此编写你的 C++ 17 算法逻辑\n    \n    return 0;\n}`,
  go: `package main\n\nimport "fmt"\n\nfunc main() {\n    // 在此编写你的 Go 算法逻辑\n    \n}`,
  javascript: `const readline = require('readline');\nconst rl = readline.createInterface({\n    input: process.stdin,\n    output: process.stdout\n});\n\nrl.on('line', (line) => {\n    // 在此编写你的 JavaScript 算法逻辑\n    \n});`
}

// 🌟 3. 新增：切换语言时的动态处理函数 [1]
const handleLangChange = (newLang) => {
  if (!editorInstance) return

  // 动态切换 Monaco 的语法高亮 [1]
  const monacoLangMap = {
    java: 'java',
    python: 'python',
    cpp: 'cpp',
    go: 'go',
    javascript: 'javascript'
  }
  monaco.editor.setModelLanguage(editorInstance.getModel(), monacoLangMap[newLang])

  // 读取/保存对应语言的本地代码 [1]
  const localKey = `code_problem_${route.params.id}_${newLang}`
  const savedCode = localStorage.getItem(localKey)
  editorInstance.setValue(savedCode || defaultTemplates[newLang])
}

// 执行自拟运行（动态传入所选语言）
const handleRunDebug = async () => {
  if (!editorInstance) return
  const userCode = editorInstance.getValue()
  if (!userCode.trim()) {
    ElMessage.warning('代码内容不能为空')
    return
  }

  runLoading.value = true
  activeTab.value = 'judge'
  judgeResult.value = null // 清空上一次结果

  try {
    const res = await axios.post('/api/judge/run', {
      code: userCode,
      language: selectedLang.value, // 💡 动态传入所选语言
      input: customInput.value
    })
    if (res.data.code === 0) {
      judgeResult.value = {
        status: res.data.data.status !== undefined ? res.data.data.status : 0,
        output: res.data.data.output,
        errorMsg: res.data.data.errorMsg,
        runTime: res.data.data.runTime,
        isDebug: true
      }
      if (judgeResult.value.status === 0) {
        ElMessage.success('调试代码运行完成')
      } else {
        ElMessage.warning('调试未通过，请查看运行结果')
      }
    } else {
      ElMessage.error(res.data.message || '运行失败')
    }
  } catch (err) {
    ElMessage.error('无法连接沙箱运行，请确保本地 Docker 2375 或本地执行器可用')
  } finally {
    runLoading.value = false
  }
}

// 加载题目完整详情
const fetchProblem = async () => {
  problemLoading.value = true
  problemError.value = ''
  try {
    const res = await axios.get(`/api/problem/get?id=${route.params.id}`)
    if (res.data.code === 0) {
      problem.value = res.data.data
    } else {
      problemError.value = res.data.message || '获取题目数据失败'
    }
  } catch (err) {
    problemError.value = '无法连接题目服务，请稍后重试。'
  } finally {
    problemLoading.value = false
  }
}

// 阶段7：收藏状态回显与切换
const loadFavoriteStatus = async () => {
  try {
    const res = await axios.get('/api/favorite/status', {
      params: { targetType: 'problem', targetId: route.params.id }
    })
    if (res.data.code === 0) favored.value = !!res.data.data
  } catch (err) {
    // 收藏状态拿不到不影响做题，保持未收藏即可
  }
}

const toggleFavorite = async () => {
  favoriteLoading.value = true
  try {
    const res = await axios.post('/api/favorite/toggle', {
      targetType: 'problem',
      targetId: Number(route.params.id)
    })
    if (res.data.code === 0) {
      favored.value = res.data.data
      ElMessage.success(favored.value ? '已加入收藏' : '已取消收藏')
    } else {
      ElMessage.error(res.data.message || '收藏操作失败')
    }
  } catch (err) {
    ElMessage.error('收藏操作失败')
  } finally {
    favoriteLoading.value = false
  }
}

// 初始化 Monaco Editor
const initMonaco = () => {
  // 💡 优先读取本地对应语言缓存的代码，防止多语言覆盖 [1]
  const localKey = `code_problem_${route.params.id}_${selectedLang.value}`
  const savedCode = localStorage.getItem(localKey)

  monaco.editor.defineTheme('tutor-workbench', {
    base: 'vs-dark',
    inherit: true,
    rules: [],
    colors: {
      'editor.background': '#142438',
      'editor.foreground': '#E5EEF9',
      'editorLineNumber.foreground': '#8499B1',
      'editorLineNumber.activeForeground': '#E5EEF9',
      'editor.lineHighlightBackground': '#1B3048',
      'editor.selectionBackground': '#2F527B'
    }
  })
  editorInstance = monaco.editor.create(editorContainer.value, {
    value: savedCode || defaultTemplates[selectedLang.value],
    language: selectedLang.value,
    theme: 'tutor-workbench',
    automaticLayout: true,
    fontFamily: '"IBM Plex Mono", Consolas, monospace',
    fontSize: 14,
    lineHeight: 22,
    padding: { top: 12, bottom: 12 },
    tabSize: 4,
    insertSpaces: true,
    minimap: { enabled: false }, // 禁用缩略图，让出开发视窗
    scrollbar: {
      vertical: 'visible',
      horizontal: 'visible'
    }
  })

  // 监听并实时持久化保存当前所选语言的代码 [1]
  editorInstance.onDidChangeModelContent(() => {
    const currentCode = editorInstance.getValue()
    const currentKey = `code_problem_${route.params.id}_${selectedLang.value}`
    localStorage.setItem(currentKey, currentCode)
  })
}

// 提交代码进行 Docker 沙箱评测
// 提交代码进行 Docker 沙箱评测（🌟 完美隔离业务与网络报错版）
// 提交代码进行 Docker 沙箱评测（🌟 完整状态闭环 + 异常隔离版）
const handleSubmitCode = async () => {
  if (!editorInstance) return
  const userCode = editorInstance.getValue()
  if (!userCode.trim()) {
    ElMessage.warning('提交的代码内容不能为空')
    return
  }

  submitLoading.value = true
  activeTab.value = 'judge'
  judgeResult.value = null

  // 1. 仅让 try-catch 包裹网络请求本身，只捕获纯粹的网络超时或断连 [1]
  let res;
  try {
    res = await axios.post('/api/judge/submit', {
      problemId: Number(route.params.id),
      code: userCode,
      language: selectedLang.value
    })
  } catch (err) {
    ElMessage.error('评测超时，请确保本地 Docker 正常启动且开启了 2375 端口')
    submitLoading.value = false
    return
  }

  // 2. 处理 UI 提示与本地缓存状态（避开 try-catch，绝不误触超时提示） [1]
  if (res && res.data.code === 0) {
    judgeResult.value = res.data.data

    // 安全防空取值
    const status = judgeResult.value ? judgeResult.value.status : -1
    const isAccepted = status === 0

    ElMessage({
      message: isAccepted ? '🟢 恭喜你，测试点全部通过！' : '🔴 答案未通过，可发起 AI 辅助诊断。',
      type: isAccepted ? 'success' : 'warning'
    })

    // 🌟 核心：更新本地答题状态，写入缓存 [1]
    const cacheKey = `solved_problem_${route.params.id}`
    if (isAccepted) {
      // 一旦通过，强制在本地设为已通过（1） [1]
      localStorage.setItem(cacheKey, '1')
    } else {
      // 如果未通过，且该题目之前【从未通过】过，才将其设为未通过（2） [1]
      // 💡 这能防止之前通过了，这次手抖写错了又把状态覆盖回未通过 [1]
      const previouslySolved = localStorage.getItem(cacheKey) === '1'
      if (!previouslySolved) {
        localStorage.setItem(cacheKey, '2')
      }
    }

    // 智能联动进度（增加防空 null 判定）
    if (judgeResult.value && judgeResult.value.nodeUpdated) {
      ElMessage({
        message: `🎉 联动成功！已为你自动解锁并通关路线节点：【${judgeResult.value.updatedNodeName}】！`,
        type: 'success',
        duration: 6000
      })
    }
  } else {
    ElMessage.error(res ? (res.data.message || '评测失败') : '服务器无有效响应数据')
  }

  submitLoading.value = false
}

// 流式 AI 诊断：token 由后端 JSON 编码，交给统一的 SSE 解析器还原 Markdown 换行
const handleAiReviewStream = async () => {
  if (!editorInstance) return
  const userCode = editorInstance.getValue()

  aiLoading.value = true
  activeTab.value = 'ai'
  aiReport.value = ''

  try {
    await streamSse('/api/review/stream', {
      problemId: route.params.id,
      code: userCode,
      language: selectedLang.value,
      errorMsg: judgeResult.value ? judgeResult.value.errorMsg : ''
    }, {
      onToken: async (token) => {
        aiReport.value += token
        await nextTick()
        scrollAiPanelToBottom()
      },
      onEvent: (name, payload) => {
        if (name === 'error') {
          aiReport.value += `\n\n❌ ${payload.message || 'AI 诊断服务异常'}`
        }
      }
    })
  } catch (err) {
    aiReport.value += `\n\n❌ ${err.message || '无法建立连接或大模型握手中断'}`
    ElMessage.error(err.message || 'AI 诊断服务异常')
  } finally {
    aiLoading.value = false
  }
}

// ── 渐进式提示（阶段6）──
// 进入做题台时只回放已发放的提示，不消耗层级
const loadHintHistory = async () => {
  try {
    const res = await axios.get('/api/tutor/hint/history', { params: { problemId: route.params.id } })
    if (res.data.code === 0) hintInfo.value = res.data.data
  } catch (err) {
    // 提示是辅助功能，加载失败不打断做题
  }
}

const requestHint = async () => {
  if (hintLoading.value) return
  hintLoading.value = true
  activeTab.value = 'hint'
  try {
    const res = await axios.post('/api/tutor/hint', {
      problemId: Number(route.params.id),
      code: editorInstance ? editorInstance.getValue() : '',
      language: selectedLang.value,
      errorMsg: judgeResult.value ? judgeResult.value.errorMsg : ''
    })
    if (res.data.code === 0) {
      hintInfo.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '提示生成失败')
    }
  } catch (err) {
    ElMessage.error('无法连接 AI 导师服务')
  } finally {
    hintLoading.value = false
  }
}

const resetHints = async () => {
  try {
    const res = await axios.post('/api/tutor/hint/reset', { id: Number(route.params.id) })
    if (res.data.code === 0) {
      ElMessage.success('提示进度已重置')
      await loadHintHistory()
    }
  } catch (err) {
    ElMessage.error('重置失败')
  }
}

// 平滑滚动
const aiPanelDom = ref(null)
const scrollAiPanelToBottom = () => {
  if (aiPanelDom.value) {
    aiPanelDom.value.scrollTop = aiPanelDom.value.scrollHeight
  }
}

const loadWorkspace = async () => {
  await fetchProblem()
  if (!problem.value) return
  await nextTick()
  initMonaco()
  loadHintHistory()
  loadFavoriteStatus()
}
onMounted(loadWorkspace)

onBeforeUnmount(() => {
  // 必须主动销毁 Monaco 实例，释放浏览器内存，防止 OOM
  if (editorInstance) {
    editorInstance.dispose()
  }
})
</script>

<template>
  <div class="problem-detail-workspace" v-if="problem">
    <!-- 头部简洁工作台栏 -->
    <header class="work-header">
      <button type="button" class="header-left" @click="exitPractice">
        <el-icon><ArrowLeft /></el-icon>
        <span>{{ fromRoadmap ? '返回学习路线' : '返回编程题' }}</span>
      </button>
      <h1 class="problem-current-title">{{ problem.title }}</h1>
      <div class="header-right">
        <el-button
            size="small"
            :type="favored ? 'warning' : 'info'"
            :icon="favored ? StarFilled : Star"
            :loading="favoriteLoading"
            @click="toggleFavorite">
          {{ favored ? '已收藏' : '收藏本题' }}
        </el-button>
        <el-button v-if="!fromRoadmap" plain size="small" icon="Compass" @click="router.push('/workspace/roadmap')">
          学习路线
        </el-button>
      </div>
    </header>

    <!-- 主交互工作区 (左右分栏) -->
    <div class="work-body">
      <!-- 左侧：题目详情 -->
      <div class="left-desc-panel">
        <el-card class="desc-card" shadow="never">
          <div class="desc-header">
            <h2>题目说明</h2>
            <div class="difficulty-and-tags">
              <el-tag v-if="problem.difficulty === 'easy'" type="success" effect="dark" size="small">简单</el-tag>
              <el-tag v-else-if="problem.difficulty === 'medium'" type="warning" effect="dark" size="small">中等</el-tag>
              <el-tag v-else type="danger" effect="dark" size="small">困难</el-tag>

              <el-tag v-for="tag in (problem.tags ? problem.tags.split(',') : [])" :key="tag" type="info" size="small">
                {{ tag.trim() }}
              </el-tag>
            </div>
            <!-- 阶段7：判题参数从题目配置读取，不再是沙箱里的固定值 -->
            <div class="judge-limits">
              时间限制 <b>{{ problem.timeLimitMs || 5000 }} ms</b>
              · 内存限制 <b>{{ problem.memoryLimitMb || 128 }} MB</b>
            </div>
          </div>

          <div class="desc-body">
            <!-- 保留原始排版格式 -->
            <p class="description-text">{{ problem.description }}</p>

            <div class="case-panel" v-if="problem.inputCase">
              <h3 class="section-title">公开样例输入</h3>
              <pre class="case-box">{{ problem.inputCase }}</pre>
            </div>

            <div class="case-panel" v-if="problem.outputCase">
              <h3 class="section-title">公开样例输出</h3>
              <pre class="case-box">{{ problem.outputCase }}</pre>
            </div>
          </div>
        </el-card>
      </div>

      <!-- 右侧：编辑器 + 交互终端 -->
      <div class="right-develop-panel">
        <!-- 1. Monaco 代码编辑器部分 -->
        <div class="monaco-wrapper">
          <div class="editor-sub-header">
            <div class="lang-tag">
              <span>语言</span>
              <el-select
                  v-model="selectedLang"
                  placeholder="选择编程语言"
                  size="small"
                  class="language-select"
                  @change="handleLangChange"
              >
                <el-option
                    v-for="item in langOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                />
              </el-select>
            </div>
            <div class="btn-group">
              <!-- 调试调试运行按钮 -->
              <el-button plain size="small" icon="Cpu" :loading="runLoading" :disabled="submitLoading" @click="handleRunDebug">
                运行测试
              </el-button>
              <el-button type="primary" size="small" icon="VideoPlay" :loading="submitLoading" :disabled="runLoading" @click="handleSubmitCode">
                提交代码
              </el-button>
              <el-button plain size="small" icon="MagicStick" :loading="hintLoading" :disabled="submitLoading || runLoading" @click="requestHint">
                获取提示
              </el-button>
              <el-button plain size="small" icon="MagicPen" :disabled="submitLoading || runLoading" :loading="aiLoading" @click="handleAiReviewStream">
                AI 诊断
              </el-button>
            </div>
          </div>
          <!-- 编辑器挂载 DOM 容器 -->
          <div ref="editorContainer" class="monaco-container-box"></div>
        </div>

        <!-- 2. 评测控制台与 AI 报告 -->
        <div class="terminal-wrapper">
          <el-tabs v-model="activeTab" class="terminal-tabs">

            <!-- 评测结果控制台 -->
            <el-tab-pane label="评测结果" name="judge">
              <!-- 自拟输入测试参数输入栏 -->
              <div class="custom-input-section">
                <label for="judge-custom-input" class="custom-input-label">自定义测试输入</label>
                <el-input
                    id="judge-custom-input"
                    v-model="customInput"
                    placeholder="输入测试数据后选择运行测试"
                    clearable
                />
              </div>

              <div v-if="!judgeResult" class="empty-terminal">
                <el-empty description="运行测试或提交代码后，在这里查看结果。" :image-size="42" />
              </div>

              <div v-else class="terminal-success-or-error">
                <div class="terminal-status-header">
                  <!-- 自拟调试运行状态指示 -->
                  <template v-if="judgeResult.isDebug && judgeResult.status === 0">
                    <span class="stat-green">测试运行成功</span>
                  </template>
                  <template v-else>
                    <span v-if="judgeResult.status === 0" class="stat-green">全部测试点通过（AC）</span>
                    <span v-else-if="judgeResult.status === 1" class="stat-red">答案错误（WA）</span>
                    <span v-else-if="judgeResult.status === 2" class="stat-yellow">编译错误（CE）</span>
                    <span v-else-if="judgeResult.status === 3" class="stat-orange">运行异常（RE）</span>
                    <span v-else class="stat-red">运行超时（TLE）</span>
                  </template>

                  <span v-if="judgeResult.testcaseTotal" class="run-info-time">
                    通过 {{ judgeResult.testcasePassed }} / {{ judgeResult.testcaseTotal }} 个测试点
                  </span>
                  <span class="run-info-time" v-if="judgeResult.runTime != null">
                    {{ judgeResult.isDebug ? '运行时间' : '最长单点耗时' }} <b>{{ judgeResult.runTime }}</b> ms
                    <template v-if="judgeResult.timeLimitMs"> / 限制 {{ judgeResult.timeLimitMs }} ms</template>
                  </span>
                </div>

                <!-- 报错信息展示 (终端模拟黑底) -->
                <div v-if="judgeResult.errorMsg" class="compile-error-terminal">
                  <div class="terminal-title">Console Error Output:</div>
                  <pre>{{ judgeResult.errorMsg }}</pre>
                </div>

                <!-- 输出结果比对 -->
                <div v-if="judgeResult.output" class="cases-comparison">
                  <div class="compare-item">
                    <span class="label-name">{{ judgeResult.isDebug ? '你的实际输出 (stdout)' : '公开样例实际输出' }}</span>
                    <pre class="output-block">{{ judgeResult.output }}</pre>
                  </div>
                  <!-- 只有在非调试模式（正式提交评测）下，才展示预期答案比对框 -->
                  <div class="compare-item" v-if="!judgeResult.isDebug && judgeResult.expectedOutput">
                    <span class="label-name">公开样例预期输出</span>
                    <pre class="output-block expected-block">{{ judgeResult.expectedOutput }}</pre>
                  </div>
                </div>
              </div>
            </el-tab-pane>

            <!-- 渐进式提示：层级由后端推进，卡住时一级一级要，避免直接抄答案 -->
            <el-tab-pane label="渐进式提示" name="hint">
              <div class="hint-view">
                <div class="hint-head">
                  <div class="hint-progress">
                    <span
                        v-for="lv in (hintInfo ? hintInfo.maxLevel : 3)"
                        :key="lv"
                        class="hint-dot"
                        :class="{ 'hint-dot--on': hintInfo && hintInfo.level >= lv }"
                    >{{ lv }}</span>
                    <span class="hint-progress-text">
                      已用 {{ hintInfo ? hintInfo.level : 0 }} / {{ hintInfo ? hintInfo.maxLevel : 3 }} 级提示
                    </span>
                  </div>
                  <div class="hint-actions">
                    <el-button
                        v-if="hintInfo && hintInfo.level > 0"
                        size="small"
                        text
                        icon="RefreshLeft"
                        @click="resetHints"
                    >重置</el-button>
                    <el-button
                        type="primary"
                        size="small"
                        icon="MagicStick"
                        :loading="hintLoading"
                        :disabled="hintInfo && hintInfo.exhausted"
                        @click="requestHint"
                    >
                      {{ hintInfo && hintInfo.level > 0 ? '再要一级提示' : '给我一点提示' }}
                    </el-button>
                  </div>
                </div>

                <div class="hint-points" v-if="hintInfo && hintInfo.pointNames && hintInfo.pointNames.length">
                  <span class="hint-points-label">本题考察：</span>
                  <el-tag v-for="name in hintInfo.pointNames" :key="name" size="small" effect="plain">{{ name }}</el-tag>
                </div>

                <div class="hint-list" v-if="hintInfo && hintInfo.history && hintInfo.history.length">
                  <div v-for="item in hintInfo.history" :key="item.id" class="hint-card">
                    <div class="hint-card-head">第 {{ item.hintLevel }} 级提示</div>
                    <div class="hint-card-body markdown-dark" v-html="renderMarkdown(item.content)"></div>
                  </div>
                </div>

                <!-- 三级用尽后的收尾引导 -->
                <div class="hint-card hint-card--tip" v-if="hintInfo && hintInfo.exhausted">
                  三级提示已全部用完，再往下就是直接抄答案了 🙂
                  先按提示自己改一版；想要逐行的问题定位，去
                  <b>AI 助手 → 代码分析</b> 提交一次完整诊断。
                </div>

                <div class="hint-empty" v-if="!hintInfo || !hintInfo.level">
                  卡住了先别急着看答案 —— 提示分三级递进：<b>方向 → 思路 → 关键实现</b>，
                  每要一级都会记录下来，尽量用最少的提示做出来。
                </div>
              </div>
            </el-tab-pane>

            <!-- AI 导师报告 -->
            <el-tab-pane label="AI 诊断" name="ai">
              <div ref="aiPanelDom" class="ai-report-view">
                <div v-if="!aiReport && aiLoading" class="ai-placeholder">
                  🤖 编程导师正在结合你的判题结果与历史错误生成诊断报告…
                </div>
                <div v-else-if="aiReport" class="markdown-dark" v-html="renderedAiReport"></div>
                <div v-else class="ai-placeholder">
                  点击上方【智能 AI 导师诊断】，生成结合判题结果、历史错误与知识点掌握度的诊断报告。
                </div>
              </div>
            </el-tab-pane>
          </el-tabs>
        </div>
      </div>
    </div>
  </div>
  <main v-else class="problem-fallback">
    <el-skeleton v-if="problemLoading" :rows="6" animated />
    <el-empty v-else :description="problemError || '没有找到这道题。'">
      <el-button type="primary" @click="loadWorkspace">重新加载</el-button>
      <el-button @click="exitPractice">返回</el-button>
    </el-empty>
  </main>

</template>

<style scoped>
.problem-detail-workspace {
  display: flex;
  flex-direction: column;
  height: 100vh;
  height: 100dvh;
  background: var(--tutor-paper);
  overflow: hidden;
}

.work-header {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 16px;
  min-height: var(--tutor-header-height);
  padding: 0 clamp(14px, 2vw, 30px);
  background: var(--tutor-surface);
  border-bottom: 1px solid var(--tutor-border);
}

.header-left {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 9px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--tutor-primary);
  cursor: pointer;
}

.header-left:hover { background: var(--tutor-primary-soft); }
.header-right { min-width: 0; }

.problem-current-title {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  margin: 0;
  font-size: clamp(17px, 2vw, 23px);
  font-weight: 750;
  letter-spacing: -.025em;
  text-align: center;
}

.work-body {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(295px, .8fr) minmax(0, 1.3fr);
  gap: 14px;
  padding: 14px;
  box-sizing: border-box;
}

.left-desc-panel, .right-develop-panel { min-width: 0; min-height: 0; }

.right-develop-panel {
  display: grid;
  grid-template-rows: minmax(245px, 1.45fr) minmax(170px, 1fr);
  gap: 12px;
}

.desc-card {
  height: 100%;
  overflow-y: auto;
  border: 1px solid var(--tutor-border);
  border-radius: var(--tutor-radius);
  color: var(--tutor-ink);
}

.desc-card :deep(.el-card__body) { padding: clamp(14px, 2.1vw, 25px); }

.desc-header h2 {
  margin: 0 0 13px;
  font-size: 18px;
}

.difficulty-and-tags { display: flex; flex-wrap: wrap; gap: 6px; }

.judge-limits {
  margin-top: 11px;
  padding-bottom: 13px;
  border-bottom: 1px solid var(--tutor-border);
  color: var(--tutor-muted);
  font-size: 12px;
}

.judge-limits b { color: var(--tutor-ink); font-weight: 650; font-variant-numeric: tabular-nums; }

.section-title { margin: 16px 0 8px; color: var(--tutor-ink); font-size: 14px; }

.description-text {
  color: #354a60;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  font-size: 14px;
  line-height: 1.8;
}

.case-box {
  margin: 0;
  padding: 9px 11px;
  border: 1px solid var(--tutor-border);
  border-radius: 8px;
  background: var(--tutor-paper);
  font: 13px/1.65 var(--tutor-mono);
  color: var(--tutor-primary);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.monaco-wrapper, .terminal-wrapper {
  min-width: 0;
  min-height: 0;
  border: 1px solid #263b54;
  border-radius: 12px;
  background: #142438;
  color: #d6e5f8;
}

.monaco-wrapper {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.editor-sub-header {
  flex: 0 0 auto;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px 12px;
  padding: 9px 12px;
  border-bottom: 1px solid #263b54;
  background: #102036;
  color: #c1d2e8;
  font-size: 12px;
}

.lang-tag { display: flex; align-items: center; gap: 8px; }
.language-select { width: 135px; }

.editor-sub-header :deep(.el-select__wrapper) {
  --el-text-color-regular: #dbe8f9;
  background: #213652;
  box-shadow: 0 0 0 1px #3a5271 inset;
}

.btn-group { display: flex; flex-wrap: wrap; gap: 6px; }

.btn-group .el-button { margin-left: 0; }

.btn-group .el-button.is-plain {
  --el-button-bg-color: #203550;
  --el-button-border-color: #3b567a;
  --el-button-text-color: #e0ebfb;
  --el-button-hover-bg-color: #294364;
  --el-button-hover-border-color: #6b8cba;
  --el-button-hover-text-color: #ffffff;
}

.monaco-container-box { flex: 1; min-height: 0; }

.terminal-wrapper { padding: 0 14px 12px; overflow: auto; }

.terminal-tabs {
  --el-color-primary: #a9c7ff;
  --el-text-color-primary: #e4efff;
  --el-border-color-light: #2b405a;
}

.terminal-tabs :deep(.el-tabs__item) { color: #bccde2; }
.terminal-tabs :deep(.el-tabs__item.is-active) { color: #a9c7ff; }
.terminal-tabs :deep(.el-empty__description p) { color: #bccde2; }

.problem-fallback {
  display: grid;
  place-items: center;
  min-height: 65vh;
  max-width: 620px;
  padding: 24px;
  margin-inline: auto;
}


.empty-terminal {
  height: 100px;
  display: flex;
  justify-content: center;
  align-items: center;
}
.terminal-status-header {
  font-weight: bold;
  font-size: 15px;
  display: flex;
  justify-content: space-between;
  margin-bottom: 12px;
}
.stat-green { color: #10b981; }
.stat-red { color: #ef4444; }
.stat-yellow { color: #eab308; }
.stat-orange { color: #f97316; }
.run-info-time {
  font-size: 12px;
  color: #94a3b8;
}
.custom-input-section {
  margin-bottom: 12px;
  border-bottom: 1px dashed #1e293b;
  padding-bottom: 12px;
}
.custom-input-label {
  font-size: 12px;
  color: #94a3b8;
  font-weight: bold;
  display: block;
  margin-bottom: 6px;
}
:deep(.custom-input-section .el-input__wrapper) {
  background-color: #0f172a !important;
  box-shadow: 0 0 0 1px #1e293b inset !important;
}
:deep(.custom-input-section .el-input__inner) {
  color: #38bdf8 !important;
  font-family: monospace;
}
.compile-error-terminal {
  background-color: #0c0a09;
  border: 1px solid #1c1917;
  border-radius: 6px;
  padding: 10px;
  margin-bottom: 12px;
}
.compile-error-terminal .terminal-title {
  font-size: 12px;
  color: #b91c1c;
  font-weight: bold;
  margin-bottom: 4px;
}
.compile-error-terminal pre {
  margin: 0;
  color: #ef4444;
  font-family: monospace;
  font-size: 12px;
  white-space: pre-wrap;
}
.cases-comparison {
  display: flex;
  gap: 15px;
}
.compare-item {
  flex: 1;
}
.label-name {
  font-size: 12px;
  color: #94a3b8;
  font-weight: bold;
}
.output-block {
  background-color: #0f172a;
  border: 1px solid #1e293b;
  padding: 8px;
  border-radius: 6px;
  font-size: 12.5px;
  color: #38bdf8;
  margin-top: 4px;
  min-height: 35px;
}
.expected-block {
  color: #10b981;
}
.ai-report-view {
  height: 150px;
  overflow-y: auto;
  padding-right: 5px;
}
.ai-placeholder {
  font-size: 13px;
  color: #64748b;
  line-height: 1.8;
  padding: 18px 4px;
}

/* ── 渐进式提示面板 ── */
.hint-view {
  height: 150px;
  overflow-y: auto;
  padding-right: 5px;
}
.hint-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.hint-progress {
  display: flex;
  align-items: center;
  gap: 6px;
}
.hint-dot {
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: 1px solid #475569;
  color: #64748b;
  font-size: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.hint-dot--on {
  background: #f59e0b;
  border-color: #f59e0b;
  color: #0f172a;
  font-weight: bold;
}
.hint-progress-text {
  margin-left: 6px;
  font-size: 12px;
  color: #94a3b8;
}
.hint-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.hint-points {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
}
.hint-points-label {
  font-size: 12px;
  color: #64748b;
}
.hint-card {
  background: #0f172a;
  border: 1px solid #334155;
  border-left: 3px solid #f59e0b;
  border-radius: 8px;
  padding: 10px 14px;
  margin-bottom: 8px;
}
.hint-card--tip {
  border-left-color: #3b82f6;
  font-size: 12.5px;
  color: #94a3b8;
  line-height: 1.9;
}
.hint-card--tip b {
  color: #3b82f6;
}
.hint-card-head {
  font-size: 12px;
  color: #f59e0b;
  font-weight: bold;
  margin-bottom: 4px;
}
.hint-empty {
  font-size: 12.5px;
  color: #64748b;
  line-height: 1.9;
}
.hint-empty b {
  color: #f59e0b;
}

/* ── 暗色终端里的 Markdown 排版 ── */
.markdown-dark {
  font-size: 13.5px;
  line-height: 1.75;
  color: #e2e8f0;
}
.markdown-dark :deep(h1),
.markdown-dark :deep(h2),
.markdown-dark :deep(h3),
.markdown-dark :deep(h4) {
  font-size: 14px;
  color: #f1f5f9;
  margin: 12px 0 6px;
}
.markdown-dark :deep(p),
.markdown-dark :deep(li) {
  margin: 5px 0;
  color: #cbd5e1;
}
.markdown-dark :deep(ol),
.markdown-dark :deep(ul) {
  padding-left: 20px;
}
.markdown-dark :deep(strong) {
  color: #f1f5f9;
}
.markdown-dark :deep(code) {
  background: #0f172a;
  color: #fbbf24;
  border-radius: 3px;
  padding: 1px 5px;
  font-size: 12.5px;
  font-family: Consolas, Monaco, monospace;
}
.markdown-dark :deep(pre) {
  background: #0b1120;
  border: 1px solid #334155;
  border-radius: 6px;
  padding: 10px 12px;
  overflow-x: auto;
  margin: 8px 0;
}
.markdown-dark :deep(pre code) {
  background: transparent;
  color: #e2e8f0;
  padding: 0;
}
.markdown-dark :deep(blockquote) {
  margin: 8px 0;
  padding: 6px 12px;
  border-left: 3px solid #3b82f6;
  background: #0f172a;
  border-radius: 0 6px 6px 0;
}

@media (max-width: 940px), (max-height: 635px) {
  .problem-detail-workspace { min-height: 100dvh; height: auto; overflow: visible; }
  .work-body { grid-template-columns: minmax(0, 1fr); padding: 12px; gap: 12px; }
  .right-develop-panel { grid-template-rows: minmax(345px, auto) minmax(280px, auto); }
  .desc-card { height: auto; }
  .terminal-wrapper { min-height: 280px; overflow: visible; }
}

@media (max-width: 565px) {
  .work-header { grid-template-columns: minmax(0, 1fr) auto; gap: 3px 12px; padding-block: 8px; }
  .problem-current-title { grid-row: 2; grid-column: 1 / -1; text-align: left; white-space: normal; }
  .header-left { justify-self: start; padding-inline: 0; }
  .header-right { grid-row: 1; grid-column: 2; display: flex; gap: 4px; }
  .header-right .el-button + .el-button { margin-left: 0; }
  .editor-sub-header { padding-inline: 9px; }
  .right-develop-panel { grid-template-rows: minmax(345px, auto) minmax(260px, auto); }
}

</style>

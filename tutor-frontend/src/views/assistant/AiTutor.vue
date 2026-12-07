<script setup>
import { ref, computed, nextTick, onMounted, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage, ElMessageBox } from 'element-plus'
import { marked } from 'marked'
import { Promotion, Plus, Delete, ChatLineRound, Reading, Aim, VideoPlay } from '@element-plus/icons-vue'
import { streamSse } from '../../utils/sse'

defineOptions({ name: 'AiTutor' })

const router = useRouter()

// 三种教学模式：切换模式等于开一段新对话，避免同一会话里教学策略前后打架
const MODES = [
  { key: 'guide', label: '导师引导', icon: ChatLineRound, desc: '苏格拉底式追问，只点方向不给答案' },
  { key: 'explain', label: '概念讲解', icon: Reading, desc: '把概念讲透：定义、示例、常见误区' },
  { key: 'challenge', label: '出题挑战', icon: Aim, desc: '针对薄弱点出题，答完即时点评' }
]

const mode = ref('guide')
const context = ref(null)
const contextLoading = ref(true)
const sessions = ref([])
const sessionId = ref(null)
const messages = ref([])
const inputMsg = ref('')
const streaming = ref(false)
const chatBody = ref(null)

const currentMode = computed(() => MODES.find(m => m.key === mode.value) || MODES[0])

const renderMarkdown = (text) => (text ? marked.parse(text) : '')

const scrollToBottom = () => {
  nextTick(() => {
    if (chatBody.value) chatBody.value.scrollTop = chatBody.value.scrollHeight
  })
}

const loadContext = async () => {
  contextLoading.value = true
  try {
    const res = await axios.get('/api/tutor/context')
    if (res.data.code === 0) context.value = res.data.data
  } catch (err) {
    ElMessage.error('学情数据加载失败，请确认后端已启动')
  } finally {
    contextLoading.value = false
  }
}

const loadSessions = async () => {
  try {
    const res = await axios.get('/api/tutor/sessions', { params: { limit: 30 } })
    if (res.data.code === 0) sessions.value = res.data.data || []
  } catch (err) {
    // 会话列表拉取失败不影响提问，静默降级
  }
}

const openSession = async (session) => {
  if (streaming.value) return
  try {
    const res = await axios.get('/api/tutor/session/messages', { params: { sessionId: session.id } })
    if (res.data.code === 0) {
      sessionId.value = session.id
      mode.value = session.tutorMode || 'guide'
      messages.value = (res.data.data || []).map(m => ({ role: m.role, content: m.content }))
      scrollToBottom()
    }
  } catch (err) {
    ElMessage.error('会话加载失败')
  }
}

const newSession = () => {
  if (streaming.value) return
  sessionId.value = null
  messages.value = []
}

const switchMode = (key) => {
  if (streaming.value || mode.value === key) return
  mode.value = key
  // 模式变了就开新会话，旧会话仍在左侧列表里可以随时点回去
  sessionId.value = null
  messages.value = []
}

const removeSession = async (session) => {
  try {
    await ElMessageBox.confirm(`确定删除会话「${session.title}」吗？`, '删除会话', { type: 'warning' })
  } catch (err) {
    return
  }
  try {
    const res = await axios.post('/api/tutor/session/delete', { id: session.id })
    if (res.data.code === 0) {
      ElMessage.success('会话已删除')
      if (sessionId.value === session.id) newSession()
      loadSessions()
    } else {
      ElMessage.error(res.data.message || '删除失败')
    }
  } catch (err) {
    ElMessage.error('删除失败')
  }
}

const send = async () => {
  const text = inputMsg.value.trim()
  if (!text || streaming.value) return

  messages.value.push({ role: 'user', content: text })
  const aiIndex = messages.value.push({ role: 'assistant', content: '' }) - 1
  inputMsg.value = ''
  streaming.value = true
  scrollToBottom()

  try {
    await streamSse('/api/tutor/chat/stream',
        { sessionId: sessionId.value, message: text, mode: mode.value },
        {
          onToken: (token) => {
            messages.value[aiIndex].content += token
            scrollToBottom()
          },
          onEvent: (name, payload) => {
            // 握手事件先带回会话 id，中途断流也能续上下文
            if ((name === 'session' || name === 'complete') && payload && payload.sessionId) {
              sessionId.value = payload.sessionId
            }
            if (name === 'error') {
              messages.value[aiIndex].content += `\n\n❌ ${payload.message || 'AI 导师服务异常'}`
            }
          }
        })
  } catch (err) {
    messages.value[aiIndex].content += `\n\n❌ ${err.message || '无法连接 AI 导师服务'}`
    ElMessage.error(err.message || '无法连接 AI 导师服务')
  } finally {
    streaming.value = false
    loadSessions()
    scrollToBottom()
  }
}

const askWeakPoint = (weak) => {
  if (streaming.value) return
  inputMsg.value = `我在「${weak.name}」上掌握得不好（${weak.masteryLevel} 分），帮我理一理这块该怎么补。`
}

const goAssessment = () => router.push('/workspace/ability/assessment')

onMounted(() => {
  loadContext()
  loadSessions()
  axios.post('/api/session/start', { sessionType: 'assistant' }).catch(() => {})
})

onActivated(() => {
  loadContext()
  loadSessions()
})
</script>

<template>
  <div class="tutor-page">
    <!-- ═══ 左侧：学情 + 历史会话 ═══ -->
    <aside class="tutor-side">
      <div class="side-card">
        <h3 class="side-title">我的学情</h3>
        <el-skeleton v-if="contextLoading" :rows="4" animated />
        <template v-else-if="context">
          <div class="profile-rows">
            <div class="profile-row">
              <span class="row-label">目标方向</span>
              <span class="row-value">{{ context.targetDirection || '未填写' }}</span>
            </div>
            <div class="profile-row">
              <span class="row-label">偏好语言</span>
              <span class="row-value">{{ context.preferredLanguage || '未填写' }}</span>
            </div>
            <div class="profile-row">
              <span class="row-label">平均掌握度</span>
              <span class="row-value">{{ context.hasAssessment ? context.averageMastery + ' 分' : '暂无' }}</span>
            </div>
            <div class="profile-row">
              <span class="row-label">未掌握错题</span>
              <span class="row-value">{{ context.wrongUnmasteredCount }} 道</span>
            </div>
          </div>

          <template v-if="context.hasAssessment">
            <div class="weak-block" v-if="context.weakPoints.length">
              <div class="weak-title">薄弱知识点（点一下直接问）</div>
              <div class="weak-chips">
                <span
                    v-for="weak in context.weakPoints"
                    :key="weak.pointId"
                    class="weak-chip"
                    @click="askWeakPoint(weak)"
                >
                  {{ weak.name }} · {{ weak.masteryLevel }}
                </span>
              </div>
            </div>
            <div class="weak-block weak-block--ok" v-else>
              掌握度均在 40 分以上，暂无薄弱点 🎉
            </div>
          </template>
          <div class="weak-block weak-block--cta" v-else>
            尚未完成能力测评，导师只能按初学者给建议。
            <el-button type="primary" size="small" :icon="VideoPlay" @click="goAssessment">去测评</el-button>
          </div>
        </template>
      </div>

      <div class="side-card side-card--flex">
        <div class="side-head">
          <h3 class="side-title">历史会话</h3>
          <el-button size="small" text :icon="Plus" :disabled="streaming" @click="newSession">新对话</el-button>
        </div>
        <div class="session-list">
          <div v-if="!sessions.length" class="session-empty">还没有对话记录</div>
          <div
              v-for="session in sessions"
              :key="session.id"
              class="session-item"
              :class="{ 'session-item--active': session.id === sessionId }"
              @click="openSession(session)"
          >
            <div class="session-main">
              <div class="session-title">{{ session.title }}</div>
              <div class="session-meta">{{ session.messageCount }} 条 · {{ session.lastActiveTime }}</div>
            </div>
            <el-icon class="session-del" @click.stop="removeSession(session)"><Delete /></el-icon>
          </div>
        </div>
      </div>
    </aside>

    <!-- ═══ 右侧：对话主区 ═══ -->
    <section class="tutor-main">
      <div class="mode-bar">
        <div
            v-for="item in MODES"
            :key="item.key"
            class="mode-tab"
            :class="{ 'mode-tab--active': mode === item.key }"
            @click="switchMode(item.key)"
        >
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
        </div>
        <span class="mode-desc">{{ currentMode.desc }}</span>
      </div>

      <div ref="chatBody" class="chat-body">
        <div v-if="!messages.length" class="chat-welcome">
          <div class="welcome-icon">🤖</div>
          <h3>{{ currentMode.label }}模式</h3>
          <p>{{ currentMode.desc }}</p>
          <p class="welcome-hint">
            导师能看到你的画像、知识点掌握度和错题情况，回答会按你的实际水平调整深浅。
          </p>
        </div>

        <div
            v-for="(msg, idx) in messages"
            :key="idx"
            class="msg-row"
            :class="msg.role === 'user' ? 'msg-row--user' : 'msg-row--ai'"
        >
          <div class="msg-avatar">{{ msg.role === 'user' ? 'ME' : 'AI' }}</div>
          <div class="msg-bubble">
            <div v-if="msg.role === 'user'" class="msg-plain">{{ msg.content }}</div>
            <div v-else-if="msg.content" class="markdown-body" v-html="renderMarkdown(msg.content)"></div>
            <div v-else class="msg-thinking">导师正在思考<span class="dots">…</span></div>
          </div>
        </div>
      </div>

      <div class="chat-input">
        <el-input
            v-model="inputMsg"
            type="textarea"
            :rows="3"
            resize="none"
            :disabled="streaming"
            placeholder="描述你的问题或贴上代码片段，Ctrl + Enter 发送"
            @keyup.ctrl.enter="send"
        />
        <div class="input-actions">
          <span class="input-tip">导师不会直接给完整答案，会带你一步步想明白</span>
          <el-button type="primary" :icon="Promotion" :loading="streaming" @click="send">发送</el-button>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.tutor-page {
  display: flex;
  gap: 16px;
  padding: 20px;
  height: calc(100vh - 100px);
}

/* ── 左侧栏 ── */
.tutor-side {
  width: 280px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.side-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 16px 18px;
}

.side-card--flex {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.side-title {
  margin: 0 0 12px;
  font-size: 14px;
  color: var(--tutor-ink);
}

.side-head .side-title {
  margin-bottom: 0;
}

.profile-rows {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.profile-row {
  display: flex;
  justify-content: space-between;
  font-size: 12.5px;
}

.row-label {
  color: #94a3b8;
}

.row-value {
  color: #334155;
  font-weight: 500;
}

.weak-block {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid #f1f5f9;
  font-size: 12.5px;
  color: var(--tutor-muted);
}

.weak-block--ok {
  color: #16a34a;
}

.weak-block--cta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
}

.weak-title {
  color: #94a3b8;
  margin-bottom: 8px;
}

.weak-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.weak-chip {
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
  border-radius: 999px;
  padding: 3px 10px;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.15s;
}

.weak-chip:hover {
  background: #fee2e2;
}

.session-list {
  flex: 1;
  overflow-y: auto;
  margin-top: 10px;
}

.session-empty {
  font-size: 12.5px;
  color: #cbd5e1;
  text-align: center;
  padding: 24px 0;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s;
}

.session-item:hover {
  background: #f8fafc;
}

.session-item--active {
  background: #eff6ff;
}

.session-main {
  flex: 1;
  min-width: 0;
}

.session-title {
  font-size: 13px;
  color: #334155;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.session-meta {
  font-size: 11px;
  color: #94a3b8;
  margin-top: 2px;
}

.session-del {
  color: #cbd5e1;
  flex-shrink: 0;
}

.session-del:hover {
  color: #ef4444;
}

/* ── 右侧主区 ── */
.tutor-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  overflow: hidden;
}

.mode-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 18px;
  border-bottom: 1px solid #f1f5f9;
  background: #f8fafc;
}

.mode-tab {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  border-radius: 999px;
  font-size: 13px;
  color: var(--tutor-muted);
  cursor: pointer;
  border: 1px solid transparent;
  transition: all 0.15s;
}

.mode-tab:hover {
  color: #2563eb;
}

.mode-tab--active {
  background: #fff;
  border-color: #bfdbfe;
  color: #2563eb;
  font-weight: 600;
}

.mode-desc {
  margin-left: auto;
  font-size: 12px;
  color: #94a3b8;
}

.chat-body {
  flex: 1;
  overflow-y: auto;
  padding: 20px 24px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.chat-welcome {
  margin: auto;
  text-align: center;
  color: #94a3b8;
  max-width: 420px;
}

.welcome-icon {
  font-size: 40px;
}

.chat-welcome h3 {
  margin: 10px 0 6px;
  font-size: 16px;
  color: var(--tutor-ink);
}

.chat-welcome p {
  margin: 4px 0;
  font-size: 13px;
}

.welcome-hint {
  margin-top: 14px !important;
  font-size: 12px !important;
  color: #cbd5e1;
}

.msg-row {
  display: flex;
  gap: 12px;
  max-width: 86%;
}

.msg-row--ai {
  align-self: flex-start;
}

.msg-row--user {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.msg-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: bold;
  flex-shrink: 0;
}

.msg-row--ai .msg-avatar {
  background: #eff6ff;
  color: #2563eb;
  border: 1px solid #bfdbfe;
}

.msg-row--user .msg-avatar {
  background: #0f172a;
  color: #fff;
}

.msg-bubble {
  padding: 10px 16px;
  border-radius: 12px;
  min-width: 0;
}

.msg-row--ai .msg-bubble {
  background: #f8fafc;
  border: 1px solid var(--tutor-border);
  border-top-left-radius: 2px;
}

.msg-row--user .msg-bubble {
  background: #2563eb;
  color: #fff;
  border-top-right-radius: 2px;
}

.msg-plain {
  font-size: 13.5px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.msg-thinking {
  font-size: 13px;
  color: #94a3b8;
}

.dots {
  animation: blink 1.2s infinite;
}

@keyframes blink {
  0%, 100% { opacity: 0.3; }
  50% { opacity: 1; }
}

.chat-input {
  border-top: 1px solid #f1f5f9;
  padding: 12px 18px 14px;
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
}

.input-tip {
  font-size: 12px;
  color: #cbd5e1;
}

/* ── Markdown 正文排版（marked 输出） ── */
.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  font-size: 15px;
  color: var(--tutor-ink);
  margin: 14px 0 8px;
}

.markdown-body :deep(p),
.markdown-body :deep(li) {
  font-size: 13.5px;
  color: #334155;
  line-height: 1.8;
  margin: 6px 0;
}

.markdown-body :deep(ol),
.markdown-body :deep(ul) {
  padding-left: 22px;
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
  background: #f1f5f9;
  border-radius: 0 8px 8px 0;
}

@media (max-width: 980px) {
  .tutor-page { flex-direction: column; height: auto; }
  .tutor-side {
    width: 100%;
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(100%, 240px), 1fr));
    gap: 12px;
  }
  .side-card--flex { max-height: 315px; }
  .tutor-main { min-height: 500px; height: min(70dvh, 640px); }
}

</style>

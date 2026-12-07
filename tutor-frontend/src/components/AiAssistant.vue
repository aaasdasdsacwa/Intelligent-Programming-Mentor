<script setup>
import { ref, nextTick } from 'vue'
import { ChatDotRound, Promotion, Close, Headset, Refresh } from '@element-plus/icons-vue'
import { marked } from 'marked'
import axios from 'axios'

const WELCOME = '你好！我是你的 AI 编程导师。无论是路线中的概念、还是写代码遇到的 Bug，都可以随时问我！'

const visible = ref(false)
const inputMsg = ref('')
const loading = ref(false)
const chatList = ref([{ sender: 'ai', text: WELCOME }])

// 会话 id 由后端在首次提问时创建并回传，后续提问带上即可续接多轮上下文（阶段6 起落库）
const sessionId = ref(null)

const chatContainer = ref(null)

const renderMarkdown = (text) => (text ? marked.parse(text) : '')

const resetChat = () => {
  if (loading.value) return
  sessionId.value = null
  chatList.value = [{ sender: 'ai', text: WELCOME }]
}

const toggleChat = () => {
  visible.value = !visible.value
  if (visible.value) {
    scrollToBottom()
  }
}

// 发送消息，调用后端的 QaController 接口
const handleSend = async () => {
  if (!inputMsg.value.trim() || loading.value) return

  const userText = inputMsg.value
  chatList.value.push({ sender: 'user', text: userText })
  inputMsg.value = ''
  loading.value = true
  scrollToBottom()

  // 临时放入一个 AI 占位对象
  const aiMsgIndex = chatList.value.push({ sender: 'ai', text: '导师正在思考中...' }) - 1

  try {
    // POST /api/qa/chat：带上 sessionId 即在同一会话内续接上下文，返回体带回会话 id
    const res = await axios.post('/api/qa/chat', { question: userText, sessionId: sessionId.value })
    if (res.data.code === 0) {
      sessionId.value = res.data.data.sessionId
      chatList.value[aiMsgIndex].text = res.data.data.answer
    } else {
      chatList.value[aiMsgIndex].text = '❌ 导师开小差了，请稍后再试：' + res.data.message
    }
  } catch (err) {
    chatList.value[aiMsgIndex].text = '❌ 无法连接到问答服务器，请检查后端 QaService 是否正常启动。'
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

const scrollToBottom = () => {
  nextTick(() => {
    if (chatContainer.value) {
      chatContainer.value.scrollTop = chatContainer.value.scrollHeight
    }
  })
}
</script>

<template>
  <div class="ai-assistant-wrapper" @keydown.esc="visible = false">
    <!-- 悬浮触发气泡 -->
    <button type="button" class="assistant-trigger-btn" :class="{ 'active': visible }" @click="toggleChat"
            :aria-label="visible ? '关闭 AI 答疑' : '打开 AI 答疑'" :aria-expanded="visible"
            aria-controls="quick-assistant-panel">
      <el-icon size="21" v-if="!visible"><ChatDotRound /></el-icon>
      <el-icon size="21" v-else><Close /></el-icon>
    </button>

    <!-- 侧边对话弹窗 -->
    <transition name="el-zoom-in-bottom">
      <section id="quick-assistant-panel" class="chat-window-panel" v-if="visible" aria-label="AI 快速答疑">
        <div class="chat-header">
          <div class="header-title">
            <el-icon color="#3b82f6"><Headset /></el-icon>
            <span>AI 快速答疑</span>
          </div>
          <div class="header-right">
            <button type="button" class="reset-btn" @click="resetChat">
              <el-icon><Refresh /></el-icon> 新对话
            </button>
          </div>
        </div>

        <div ref="chatContainer" class="chat-body">
          <div
              v-for="(msg, idx) in chatList"
              :key="idx"
              class="chat-bubble-row"
              :class="msg.sender === 'user' ? 'row-user' : 'row-ai'"
          >
            <div class="avatar-box">
              {{ msg.sender === 'user' ? '我' : 'AI' }}
            </div>
            <div v-if="msg.sender === 'user'" class="bubble-content">
              {{ msg.text }}
            </div>
            <div v-else class="bubble-content markdown-mini" v-html="renderMarkdown(msg.text)"></div>
          </div>
        </div>

        <div class="chat-footer">
          <el-input
              v-model="inputMsg"
              placeholder="输入编程问题"
              :disabled="loading"
              @keyup.enter="handleSend"
          >
            <template #append>
              <el-button :icon="Promotion" @click="handleSend" :loading="loading" aria-label="发送问题" />
            </template>
          </el-input>
        </div>
      </section>
    </transition>
  </div>
</template>

<style scoped>
.ai-assistant-wrapper {
  position: fixed;
  bottom: max(16px, env(safe-area-inset-bottom));
  right: 19px;
  z-index: 1500;
}

.assistant-trigger-btn {
  width: 46px;
  height: 46px;
  border: 1px solid rgb(255 255 255 / 52%);
  background: var(--tutor-primary);
  border-radius: 13px;
  color: #fff;
  display: flex;
  justify-content: center;
  align-items: center;
  cursor: pointer;
  box-shadow: 0 5px 15px rgb(18 52 109 / 24%);
  position: relative;
  transition: background .15s;
}

.assistant-trigger-btn:hover {
  background: var(--tutor-primary-hover);
}

.assistant-trigger-btn.active {
  background: var(--tutor-navy);
}

/* 对话框主体 */
.chat-window-panel {
  position: absolute;
  bottom: 56px;
  right: 0;
  width: min(370px, calc(100vw - 36px));
  height: min(480px, calc(100dvh - 90px));
  background-color: #fff;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.1), 0 10px 10px -5px rgba(0, 0, 0, 0.04);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.chat-header {
  height: 50px;
  background-color: #f8fafc;
  border-bottom: 1px solid #edf2f7;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 16px;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: bold;
  color: #0f172a;
  font-size: 14.5px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.reset-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 6px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--tutor-muted);
  cursor: pointer;
  font-size: 12px;
}

.reset-btn:hover {
  color: #2563eb;
}

.chat-body {
  flex: 1;
  padding: 16px;
  overflow-y: auto;
  background-color: #f8fafc;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chat-bubble-row {
  display: flex;
  gap: 10px;
  max-width: 85%;
}

.row-ai {
  align-self: flex-start;
}

.row-user {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.avatar-box {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: flex;
  justify-content: center;
  align-items: center;
  font-size: 11px;
  font-weight: bold;
  flex-shrink: 0;
}

.row-ai .avatar-box {
  background-color: #eff6ff;
  color: #2563eb;
  border: 1px solid #bfdbfe;
}

.row-user .avatar-box {
  background-color: #0f172a;
  color: #fff;
}

.bubble-content {
  padding: 10px 14px;
  border-radius: 12px;
  font-size: 13px;
  line-height: 1.5;
  word-break: break-word;
}

/* AI 气泡内的 Markdown 精简排版 */
.markdown-mini :deep(p),
.markdown-mini :deep(li) {
  margin: 4px 0;
  line-height: 1.7;
}

.markdown-mini :deep(ol),
.markdown-mini :deep(ul) {
  padding-left: 18px;
  margin: 4px 0;
}

.markdown-mini :deep(code) {
  background: #eef2ff;
  color: #be185d;
  border-radius: 3px;
  padding: 1px 5px;
  font-size: 12px;
  font-family: Consolas, Monaco, monospace;
}

.markdown-mini :deep(pre) {
  background: #0f172a;
  border-radius: 6px;
  padding: 10px 12px;
  overflow-x: auto;
  margin: 6px 0;
}

.markdown-mini :deep(pre code) {
  background: transparent;
  color: #e2e8f0;
  padding: 0;
  font-size: 12px;
}

.row-ai .bubble-content {
  background-color: #fff;
  color: #1e293b;
  border: 1px solid #e2e8f0;
  border-top-left-radius: 2px;
}

.row-user .bubble-content {
  background-color: var(--tutor-primary);
  color: #fff;
  border-top-right-radius: 2px;
}

.chat-footer {
  padding: 12px;
  background-color: #fff;
  border-top: 1px solid #edf2f7;
}

</style>

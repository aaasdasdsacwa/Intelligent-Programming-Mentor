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
  <div class="ai-assistant-wrapper">
    <!-- 悬浮触发气泡 -->
    <div class="assistant-trigger-btn" @click="toggleChat" :class="{ 'active': visible }">
      <el-icon size="24" v-if="!visible"><ChatDotRound /></el-icon>
      <el-icon size="24" v-else><Close /></el-icon>
      <span class="pulse-ring"></span>
    </div>

    <!-- 侧边对话弹窗 -->
    <transition name="el-zoom-in-bottom">
      <div class="chat-window-panel" v-if="visible">
        <div class="chat-header">
          <div class="header-title">
            <el-icon color="#3b82f6"><Headset /></el-icon>
            <span>AI 编程私教答疑</span>
          </div>
          <div class="header-right">
            <el-icon class="reset-btn" title="开始新对话" @click="resetChat"><Refresh /></el-icon>
            <span class="status-online">在线</span>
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
              {{ msg.sender === 'user' ? 'ME' : 'AI' }}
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
              placeholder="提问编程概念、算法、报错等..."
              :disabled="loading"
              @keyup.enter="handleSend"
          >
            <template #append>
              <el-button :icon="Promotion" @click="handleSend" :loading="loading" />
            </template>
          </el-input>
        </div>
      </div>
    </transition>
  </div>
</template>

<style scoped>
.ai-assistant-wrapper {
  position: fixed;
  bottom: 30px;
  right: 30px;
  z-index: 2000;
  font-family: system-ui, -apple-system, sans-serif;
}

/* 呼吸灯悬浮按钮 */
.assistant-trigger-btn {
  width: 56px;
  height: 56px;
  background: linear-gradient(135deg, #2563eb 0%, #1d4ed8 100%);
  border-radius: 50%;
  color: #fff;
  display: flex;
  justify-content: center;
  align-items: center;
  cursor: pointer;
  box-shadow: 0 10px 25px -5px rgba(37, 99, 235, 0.4);
  position: relative;
  transition: transform 0.2s, background 0.2s;
}

.assistant-trigger-btn:hover {
  transform: scale(1.05);
}

.assistant-trigger-btn.active {
  background: #0f172a;
}

.pulse-ring {
  position: absolute;
  width: 100%;
  height: 100%;
  border-radius: 50%;
  border: 2px solid #2563eb;
  animation: ripple 1.8s infinite ease-out;
  pointer-events: none;
}

/* 对话框主体 */
.chat-window-panel {
  position: absolute;
  bottom: 70px;
  right: 0;
  width: 360px;
  height: 480px;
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
  color: #94a3b8;
  cursor: pointer;
  font-size: 15px;
}

.reset-btn:hover {
  color: #2563eb;
}

.status-online {
  font-size: 11px;
  color: #10b981;
  background-color: #d1fae5;
  padding: 2px 8px;
  border-radius: 12px;
  font-weight: bold;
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
  background-color: #2563eb;
  color: #fff;
  border-top-right-radius: 2px;
}

.chat-footer {
  padding: 12px;
  background-color: #fff;
  border-top: 1px solid #edf2f7;
}

@keyframes ripple {
  0% { transform: scale(1); opacity: 0.8; }
  100% { transform: scale(1.4); opacity: 0; }
}
</style>
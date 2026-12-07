<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import axios from 'axios'
import workspaceArt from '../../assets/learning-workspace.jpg'

const router = useRouter()
const isLoginMode = ref(true)
const submitting = ref(false)
const loginForm = ref({ username: '', password: '' })
const registerForm = ref({ username: '', password: '', checkPassword: '' })

async function handleLogin() {
  if (submitting.value) return
  if (!loginForm.value.username || !loginForm.value.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  submitting.value = true
  try {
    const res = await axios.post('/api/user/login', loginForm.value)
    if (res.data.code === 0) {
      await router.push('/workspace/home')
    } else {
      ElMessage.error(res.data.message || '登录失败')
    }
  } catch {
    ElMessage.error('无法连接登录服务，请稍后重试')
  } finally {
    submitting.value = false
  }
}

async function handleRegister() {
  if (submitting.value) return
  const { username, password, checkPassword } = registerForm.value
  if (!username || !password || !checkPassword) {
    ElMessage.warning('请填写完整的注册信息')
    return
  }
  if (password !== checkPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  submitting.value = true
  try {
    const res = await axios.post('/api/user/register', registerForm.value)
    if (res.data.code === 0) {
      ElMessage.success('账号已创建，请登录')
      loginForm.value.username = username
      isLoginMode.value = true
    } else {
      ElMessage.error(res.data.message || '注册失败')
    }
  } catch {
    ElMessage.error('无法连接注册服务，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="auth-page">
    <section class="auth-intro" aria-labelledby="intro-title">
      <img :src="workspaceArt" alt="" width="1536" height="1024" fetchpriority="high" class="intro-image" />
      <div class="intro-content">
        <div class="intro-brand">
          <span class="intro-mark" aria-hidden="true">&lt;/&gt;</span>
          <span>智能编程导师</span>
        </div>
        <div class="intro-message">
          <h1 id="intro-title">按路线学编程</h1>
          <p>测评定位薄弱知识点，沿路线学习，用练习检验进步。</p>
        </div>
      </div>
    </section>

    <section class="auth-form-section" aria-labelledby="auth-title">
      <div class="auth-form-width">
        <h2 id="auth-title">{{ isLoginMode ? '登录工作台' : '创建账号' }}</h2>
        <el-form v-if="isLoginMode" :model="loginForm" label-position="top" size="large" @submit.prevent="handleLogin">
          <el-form-item label="账号">
            <el-input v-model="loginForm.username" name="username" autocomplete="username" placeholder="输入账号" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="loginForm.password" name="password" type="password" autocomplete="current-password" show-password placeholder="输入密码" />
          </el-form-item>
          <el-button type="primary" native-type="submit" :loading="submitting" :icon="ArrowRight" class="auth-submit">
            登录
          </el-button>
        </el-form>

        <el-form v-else :model="registerForm" label-position="top" size="large" @submit.prevent="handleRegister">
          <el-form-item label="设置账号">
            <el-input v-model="registerForm.username" name="username" autocomplete="username" placeholder="输入账号" />
          </el-form-item>
          <el-form-item label="设置密码">
            <el-input v-model="registerForm.password" name="password" type="password" autocomplete="new-password" show-password placeholder="输入密码" />
          </el-form-item>
          <el-form-item label="确认密码">
            <el-input v-model="registerForm.checkPassword" name="checkPassword" type="password" autocomplete="new-password" show-password placeholder="再次输入密码" />
          </el-form-item>
          <el-button type="primary" native-type="submit" :loading="submitting" class="auth-submit">注册</el-button>
        </el-form>

        <p class="auth-switch">
          {{ isLoginMode ? '还没有账号？' : '已有账号？' }}
          <button type="button" :disabled="submitting" @click="isLoginMode = !isLoginMode">
            {{ isLoginMode ? '创建账号' : '返回登录' }}
          </button>
        </p>
      </div>
    </section>
  </main>
</template>

<style scoped>
.auth-page {
  display: grid;
  grid-template-columns: minmax(0, 1.24fr) minmax(360px, .76fr);
  min-height: 100dvh;
  max-width: 1670px;
  padding: clamp(16px, 2vw, 30px);
  box-sizing: border-box;
  margin-inline: auto;
  background: var(--tutor-paper);
}

.auth-intro {
  position: relative;
  isolation: isolate;
  min-height: min(720px, calc(100dvh - 60px));
  overflow: hidden;
  border-radius: 22px;
  background: #0c203a;
  color: #ffffff;
}

.intro-image {
  position: absolute;
  z-index: -1;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 49% 50%;
}

.intro-content {
  padding: clamp(26px, 4vw, 64px);
}

.intro-brand, .intro-mark { display: flex; align-items: center; }
.intro-brand { gap: 10px; font-size: 15px; font-weight: 700; }
.intro-mark {
  justify-content: center;
  width: 37px;
  height: 37px;
  border: 1px solid rgb(255 255 255 / 35%);
  border-radius: 10px;
  font: 700 14px var(--tutor-mono);
}

.intro-message {
  width: fit-content;
  max-width: 100%;
  margin-top: clamp(36px, 8.8vh, 92px);
}

.intro-message h1 {
  margin: 0 0 14px;
  font-size: clamp(34px, 4vw, 62px);
  font-weight: 760;
  letter-spacing: -.05em;
  line-height: 1.14;
}

.intro-message p {
  max-width: 26em;
  margin: 0;
  color: #dce8f7;
  font-size: 15px;
  line-height: 1.7;
}

.auth-form-section {
  display: grid;
  place-items: center;
  padding: clamp(24px, 4vw, 54px);
}

.auth-form-width { width: min(100%, 362px); }

.auth-form-width h2 {
  margin: 0 0 28px;
  color: var(--tutor-ink);
  font-size: clamp(24px, 2.9vw, 34px);
  font-weight: 750;
  line-height: 1.2;
  letter-spacing: -.035em;
}

.auth-form-width :deep(.el-form-item__label) {
  color: var(--tutor-ink);
  font-weight: 650;
}

.auth-form-width :deep(.el-input__wrapper) {
  min-height: 46px;
  box-sizing: border-box;
}

.auth-submit {
  width: 100%;
  height: 46px;
  margin-top: 6px;
}

.auth-switch {
  margin: 24px 0 0;
  color: var(--tutor-muted);
  font-size: 14px;
}

.auth-switch button {
  padding: 2px 4px;
  border: 0;
  border-radius: 4px;
  background: transparent;
  color: var(--tutor-primary);
  font-weight: 700;
  cursor: pointer;
}

.auth-switch button:hover { text-decoration: underline; }

@media (max-width: 820px) {
  .auth-page { grid-template-columns: minmax(0, 1fr); align-content: start; }
  .auth-intro { min-height: 224px; border-radius: 16px; }
  .intro-image {
    object-position: center 45%;
    opacity: .42;
    mask-image: linear-gradient(to right, transparent, #000 60%);
  }
  .intro-content { padding: 23px; }
  .intro-message {
    margin-top: 26px;
    padding-right: 16px;
  }
  .intro-message h1 { font-size: 32px; margin-bottom: 9px; }
  .intro-message p { max-width: 17em; font-size: 13px; }
}

@media (max-width: 440px) {
  .auth-page { padding: 12px; }
  .auth-form-section { padding: 32px 12px; }
  .auth-intro { min-height: 205px; }
  .auth-form-width h2 { margin-bottom: 23px; }
}
</style>

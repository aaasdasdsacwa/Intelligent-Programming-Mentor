<script setup>
import { ref, computed, onMounted } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'

const emit = defineEmits(['saved'])

const formRef = ref(null)
const saving = ref(false)

const directionOptions = ['后端开发', '前端开发', '大数据', '云计算', '人工智能']
const languageOptions = ['Java', 'Python', 'C++', 'Go', 'JavaScript']

// 测评题量提示随所选语言变化：Java 8 主题 32 题，其余 4 主题 16 题
const quizTip = computed(() => {
  const themeCount = form.value.preferredLanguage === 'Java' ? 8 : 4
  return `提交后将进入 ${themeCount * 4} 题自适应测评（${themeCount} 大主题 × 选择/判断/简答）。`
})

// 进入表单时加载已有画像预填（新一轮测评修改信息场景）
const fetchProfile = async () => {
  try {
    const res = await axios.get('/api/profile')
    if (res.data.code === 0 && res.data.data) {
      const p = res.data.data
      form.value = {
        targetDirection: p.targetDirection || '',
        preferredLanguage: p.preferredLanguage || 'Java',
        currentLevel: p.currentLevel || 'beginner',
        learningGoal: p.learningGoal || '',
        weeklyStudyHours: p.weeklyStudyHours || 10,
        bio: p.bio || ''
      }
    }
  } catch (err) {
    // 加载失败时保持默认值，用户可手动填写
  }
}
onMounted(fetchProfile)

const form = ref({
  targetDirection: '',
  preferredLanguage: 'Java',
  currentLevel: 'beginner',
  learningGoal: '',
  weeklyStudyHours: 10,
  bio: ''
})

const rules = {
  targetDirection: [{ required: true, message: '请选择目标方向', trigger: 'change' }],
  preferredLanguage: [{ required: true, message: '请选择偏好语言', trigger: 'change' }],
  currentLevel: [{ required: true, message: '请选择当前水平', trigger: 'change' }],
  learningGoal: [{ required: true, message: '请填写学习目标', trigger: 'blur' }]
}

const handleSubmit = () => {
  if (!formRef.value) return
  formRef.value.validate(async (valid) => {
    if (!valid) return
    saving.value = true
    try {
      const res = await axios.post('/api/profile/save', form.value)
      if (res.data.code === 0) {
        ElMessage.success('学习信息已保存，即将开始测评')
        emit('saved')
      } else {
        ElMessage.error(res.data.message || '保存失败')
      }
    } catch (err) {
      ElMessage.error('无法连接测评服务，请确认后端已启动')
    } finally {
      saving.value = false
    }
  })
}
</script>

<template>
  <div class="profile-form-step">
    <div class="step-tip">
      <p>为了让系统为你生成准确的初始能力画像，请先完善以下学习信息。</p>
      <p class="step-tip-sub">{{ quizTip }}</p>
    </div>

    <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-width="100px"
        class="profile-form"
    >
      <el-form-item label="目标方向" prop="targetDirection">
        <el-select v-model="form.targetDirection" placeholder="请选择目标方向" filterable allow-create style="width: 280px">
          <el-option v-for="d in directionOptions" :key="d" :label="d" :value="d" />
        </el-select>
      </el-form-item>

      <el-form-item label="偏好语言" prop="preferredLanguage">
        <el-select v-model="form.preferredLanguage" placeholder="请选择偏好语言" style="width: 280px">
          <el-option v-for="l in languageOptions" :key="l" :label="l" :value="l" />
        </el-select>
      </el-form-item>

      <el-form-item label="当前水平" prop="currentLevel">
        <el-radio-group v-model="form.currentLevel">
          <el-radio-button value="beginner">入门</el-radio-button>
          <el-radio-button value="intermediate">进阶</el-radio-button>
          <el-radio-button value="advanced">高级</el-radio-button>
        </el-radio-group>
        <div class="level-hint">
          起始难度将按此调整：入门→简单 / 进阶→中等 / 高级→困难
        </div>
      </el-form-item>

      <el-form-item label="学习目标" prop="learningGoal">
        <el-input
            v-model="form.learningGoal"
            type="textarea"
            :rows="2"
            maxlength="100"
            show-word-limit
            placeholder="例如：准备校招面试 / 转行后端开发 / 夯实基础"
            style="max-width: 480px"
        />
      </el-form-item>

      <el-form-item label="每周时长">
        <el-input-number v-model="form.weeklyStudyHours" :min="1" :max="60" />
        <span class="unit-text">小时</span>
      </el-form-item>

      <el-form-item label="个人简介">
        <el-input
            v-model="form.bio"
            type="textarea"
            :rows="2"
            maxlength="200"
            show-word-limit
            placeholder="选填"
            style="max-width: 480px"
        />
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="saving" @click="handleSubmit">
          保存并开始测评
        </el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<style scoped>
.profile-form-step {
  max-width: 640px;
  margin: 0 auto;
}

.step-tip {
  background: #f0f7ff;
  border: 1px solid #dbeafe;
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 24px;
}

.step-tip p {
  margin: 0;
  font-size: 14px;
  color: #1e40af;
}

.step-tip-sub {
  margin-top: 4px !important;
  font-size: 12px;
  color: var(--tutor-primary);
}

.profile-form {
  padding: 8px 0;
}

.level-hint {
  font-size: 12px;
  color: #94a3b8;
  margin-top: 4px;
}

.unit-text {
  margin-left: 8px;
  font-size: 13px;
  color: var(--tutor-muted);
}

@media (max-width: 530px) {
  .profile-form-step :deep(.el-form-item) { display: block; }
  .profile-form-step :deep(.el-form-item__label) { justify-content: flex-start; padding-bottom: 4px; }
  .profile-form-step :deep(.el-select), .profile-form-step :deep(.el-input) { max-width: 100%; }
  .profile-form-step :deep(.el-radio-group) { flex-wrap: wrap; }
}

</style>

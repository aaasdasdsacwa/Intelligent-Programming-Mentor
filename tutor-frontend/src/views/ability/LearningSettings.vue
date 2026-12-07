<script setup>
import { computed, onMounted, ref } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'

const languages = ['Java', 'Python', 'C++', 'Go', 'JavaScript']
const directions = ['后端开发', '前端开发', '数据分析', '大数据', '云计算', '人工智能']
const loading = ref(true)
const saving = ref(false)
const loadError = ref(false)
const targetLanguage = ref('Java')
const targetDirection = ref('')
const targets = ref([])
const activeKey = ref('')
const form = ref({ currentLevel: 'beginner', learningGoal: '', weeklyStudyHours: 10, bio: '' })

const keyOf = (target) => JSON.stringify([target.language, target.direction])
const activeTarget = computed(() => targets.value.find(target => keyOf(target) === activeKey.value))

const loadSettings = async () => {
  loading.value = true
  loadError.value = false
  try {
    const { data } = await axios.get('/api/profile')
    if (data.code !== 0) throw new Error(data.message)
    const profile = data.data
    if (!profile) return
    targets.value = profile.learningTargets || []
    activeKey.value = keyOf({ language: profile.preferredLanguage, direction: profile.targetDirection })
    if (!activeTarget.value && targets.value.length) activeKey.value = keyOf(targets.value[0])
    form.value = {
      currentLevel: profile.currentLevel || 'beginner',
      learningGoal: profile.learningGoal || '',
      weeklyStudyHours: profile.weeklyStudyHours ?? 10,
      bio: profile.bio || ''
    }
  } catch {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

const addTarget = () => {
  const direction = targetDirection.value.trim()
  if (!direction || direction.length > 50 || !targetLanguage.value) {
    ElMessage.warning('请选择语言，并填写 1 到 50 个字符的方向')
    return
  }
  const target = { language: targetLanguage.value, direction }
  const key = keyOf(target)
  if (targets.value.some(item => keyOf(item) === key)) {
    ElMessage.info('这个学习目标已添加')
    return
  }
  targets.value.push(target)
  if (!activeTarget.value) activeKey.value = key
  targetDirection.value = ''
}

const removeTarget = (target) => {
  const key = keyOf(target)
  targets.value = targets.value.filter(item => keyOf(item) !== key)
  if (activeKey.value === key) {
    activeKey.value = targets.value.length ? keyOf(targets.value[0]) : ''
  }
}

const saveSettings = async () => {
  if (saving.value) return
  if (!activeTarget.value) {
    ElMessage.warning('请添加学习目标，并选择当前目标')
    return
  }
  saving.value = true
  try {
    const { data } = await axios.post('/api/profile/save', {
      ...form.value,
      preferredLanguage: activeTarget.value.language,
      targetDirection: activeTarget.value.direction,
      learningTargets: targets.value
    })
    if (data.code !== 0 || !data.data) {
      ElMessage.error(data.message || '保存学习设置失败')
      return
    }
    ElMessage.success('学习设置已保存')
  } catch {
    ElMessage.error('无法保存学习设置，请稍后重试')
  } finally {
    saving.value = false
  }
}

onMounted(loadSettings)
</script>

<template>
  <div class="learning-settings">
    <header class="settings-header">
      <h2>学习设置</h2>
      <p>保存多个语言和方向的组合，选择你当前想推进的目标。</p>
    </header>

    <el-skeleton v-if="loading" :rows="7" animated />
    <el-empty v-else-if="loadError" description="学习设置加载失败">
      <el-button @click="loadSettings">重新加载</el-button>
    </el-empty>

    <el-form v-else label-position="top" :model="form" :disabled="saving" @submit.prevent="saveSettings">
      <section class="settings-section" aria-labelledby="targets-heading">
        <h3 id="targets-heading">学习目标</h3>
        <div class="target-editor">
          <el-form-item label="编程语言">
            <el-select v-model="targetLanguage">
              <el-option v-for="item in languages" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
          <el-form-item label="学习方向">
            <el-select v-model="targetDirection" filterable allow-create default-first-option placeholder="选择或输入方向">
              <el-option v-for="item in directions" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
          <el-button @click="addTarget">添加目标</el-button>
        </div>

        <el-radio-group v-if="targets.length" v-model="activeKey" class="target-list" aria-label="当前学习目标">
          <div v-for="target in targets" :key="keyOf(target)" class="target-row"
               :class="{ 'target-row--active': activeKey === keyOf(target) }">
            <el-radio :value="keyOf(target)">{{ target.language }} · {{ target.direction }}</el-radio>
            <span v-if="activeKey === keyOf(target)" class="current-label">当前目标</span>
            <el-button text @click="removeTarget(target)">移除</el-button>
          </div>
        </el-radio-group>
      </section>

      <section class="settings-section" aria-labelledby="schedule-heading">
        <h3 id="schedule-heading">学习安排</h3>
        <div class="schedule-grid">
          <el-form-item label="自评水平">
            <el-radio-group v-model="form.currentLevel">
              <el-radio-button value="beginner">入门</el-radio-button>
              <el-radio-button value="intermediate">进阶</el-radio-button>
              <el-radio-button value="advanced">高级</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="每周学习时长（小时）">
            <el-input-number v-model="form.weeklyStudyHours" :min="1" :max="60" />
          </el-form-item>
        </div>
        <el-form-item label="近期目标">
          <el-input v-model="form.learningGoal" type="textarea" :rows="2" maxlength="255" show-word-limit />
        </el-form-item>
        <el-form-item label="个人简介">
          <el-input v-model="form.bio" type="textarea" :rows="2" maxlength="500" show-word-limit />
        </el-form-item>
      </section>

      <div class="settings-actions">
        <el-button type="primary" native-type="submit" :loading="saving">保存设置</el-button>
        <el-button text tag="router-link" :to="{ name: 'Assessment' }">查看能力评估</el-button>
      </div>
    </el-form>
  </div>
</template>

<style scoped>
.learning-settings { max-width: 880px; margin: 0 auto; }
.settings-header { margin-bottom: 20px; }
.settings-header h2 { margin: 0 0 6px; font-size: 24px; }
.settings-header p { margin: 0; color: var(--tutor-muted); }
.settings-section {
  margin-bottom: 16px;
  padding: clamp(15px, 3vw, 24px);
  border: 1px solid var(--tutor-border);
  border-radius: var(--tutor-radius);
  background: var(--tutor-surface);
}
.settings-section h3 { font-size: 17px; margin: 0 0 15px; }
.target-editor { display: grid; grid-template-columns: minmax(110px, 1fr) minmax(140px, 1.5fr) auto; align-items: end; gap: 10px; }
.target-editor .el-select { width: 100%; }
.target-editor > .el-button { margin-bottom: 18px; }
.target-list { display: grid; gap: 7px; }
.target-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px 8px;
  padding: 3px 8px 3px 12px;
  border: 1px solid var(--tutor-border);
  border-radius: 8px;
}
.target-row--active { background: var(--tutor-primary-soft); }
.target-row :deep(.el-radio) { margin-right: 0; min-width: 0; height: auto; white-space: normal; overflow-wrap: anywhere; }
.target-row :deep(.el-button) { margin-left: auto; }
.current-label { color: var(--tutor-primary); font-size: 12px; }
.schedule-grid { display: flex; flex-wrap: wrap; gap: 0 30px; }
.settings-actions { display: flex; gap: 10px; flex-wrap: wrap; }
.settings-actions :deep(.el-button + .el-button) { margin-left: 0; }
@media (max-width: 560px) {
  .target-editor { grid-template-columns: minmax(0, 1fr); gap: 0; }
  .target-editor > .el-button { justify-self: start; }
}
</style>

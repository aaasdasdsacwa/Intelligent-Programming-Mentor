<script setup>
import { ref, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'

const router = useRouter()

// 总览：{hasAssessment, latestAssessmentLanguage, languages: [{tag,name,themes:[...]}]}
const overview = ref(null)
const loading = ref(true)
const activeTab = ref('')

const load = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/mastery/overview')
    if (res.data.code === 0) {
      overview.value = res.data.data
      const ov = overview.value
      if (ov && ov.languages && ov.languages.length) {
        // 默认激活最近一次测评语言（无匹配则第一个）
        const preferred = ov.languages.find(l => l.tag === ov.latestAssessmentLanguage)
        activeTab.value = (preferred || ov.languages[0]).tag
      }
    } else {
      ElMessage.error(res.data.message || '掌握度数据加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接掌握度服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}
onActivated(load)

const hasData = () => overview.value && overview.value.hasAssessment && overview.value.languages.length > 0

const currentLanguage = () => (overview.value?.languages || []).find(l => l.tag === activeTab.value)

// 热力图色阶（掌握度单色渐进：浅→深）
const cellClass = (mastery) => {
  if (mastery >= 70) return 'cell cell--high'
  if (mastery >= 40) return 'cell cell--mid'
  return 'cell cell--low'
}

const levelText = (level) => level === 'L3' ? '熟练' : (level === 'L2' ? '进阶' : '入门')
const levelType = (level) => level === 'L3' ? 'success' : (level === 'L2' ? 'primary' : 'info')

const formatTime = (t) => t ? String(t).replace('T', ' ').slice(0, 16) : '—'

// 明细表数据（当前语言下全部知识点拍平）
const tableRows = () => {
  const lang = currentLanguage()
  if (!lang) return []
  return lang.themes.flatMap(t => t.points.map(p => ({ ...p, themeName: t.categoryName })))
}

const goPoint = (id) => router.push(`/workspace/study/point/${id}`)
const goAssessment = () => router.push('/workspace/ability/assessment')
</script>

<template>
  <div class="mastery-page">
    <div class="page-head">
      <h2 class="page-title">知识点掌握度</h2>
      <p class="page-desc">
        掌握度来自最近一次能力测评的逐题折算（按知识点加权计分），后续将随练习与编程行为动态更新。
      </p>
    </div>

    <el-skeleton v-if="loading" :rows="8" animated />

    <!-- 空态：未测评 -->
    <div v-else-if="!hasData()" class="empty-card">
      <el-empty description="完成能力测评后，系统将按知识点自动生成掌握度数据" />
      <div class="empty-actions">
        <el-button type="primary" @click="goAssessment">去完成能力测评</el-button>
      </div>
    </div>

    <template v-else>
      <!-- 语言 tab -->
      <el-tabs v-model="activeTab" class="lang-tabs">
        <el-tab-pane
            v-for="lang in overview.languages"
            :key="lang.tag"
            :label="lang.name"
            :name="lang.tag"
        >
          <!-- 主题分组：热力图 -->
          <div class="theme-section" v-for="theme in lang.themes" :key="theme.categoryId">
            <div class="theme-header">
              <h3 class="theme-name">{{ theme.categoryName }}</h3>
              <div class="theme-stats">
                <span class="theme-avg">均值 {{ theme.avgMastery }}</span>
                <el-tag size="small" :type="theme.masteredCount === theme.pointCount ? 'success' : 'primary'" effect="plain">
                  已熟练 {{ theme.masteredCount }} / {{ theme.pointCount }}
                </el-tag>
              </div>
            </div>
            <div class="heat-grid">
              <el-tooltip
                  v-for="p in theme.points"
                  :key="p.pointId"
                  placement="top"
                  :show-after="200"
              >
                <template #content>
                  <div class="tip-line"><b>{{ p.name }}</b></div>
                  <div class="tip-line">{{ p.tag }}</div>
                  <div class="tip-line">掌握度 {{ p.masteryLevel }}（{{ levelText(p.level) }}）</div>
                  <div class="tip-line">答对 {{ p.correctCount }} · 答错 {{ p.wrongCount }}</div>
                  <div class="tip-line">最近练习：{{ formatTime(p.lastPracticeTime) }}</div>
                </template>
                <div :class="cellClass(p.masteryLevel)" @click="goPoint(p.pointId)">
                  <span class="cell-name">{{ p.name }}</span>
                  <span class="cell-value">{{ p.masteryLevel }}</span>
                </div>
              </el-tooltip>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>

      <!-- 明细表 -->
      <div class="table-card">
        <h3 class="table-title">掌握度明细</h3>
        <el-table :data="tableRows()" stripe style="width: 100%" @row-click="(row) => goPoint(row.pointId)">
          <el-table-column prop="name" label="知识点" min-width="140" />
          <el-table-column prop="themeName" label="所属主题" min-width="130" />
          <el-table-column label="掌握度" min-width="200">
            <template #default="{ row }">
              <div class="progress-cell">
                <el-progress
                    :percentage="row.masteryLevel"
                    :stroke-width="8"
                    :color="row.masteryLevel >= 70 ? '#22c55e' : (row.masteryLevel >= 40 ? '#3b82f6' : '#f59e0b')"
                    style="flex: 1"
                />
                <el-tag size="small" :type="levelType(row.level)" effect="plain">{{ levelText(row.level) }}</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="correctCount" label="答对" width="70" align="center" />
          <el-table-column prop="wrongCount" label="答错" width="70" align="center" />
          <el-table-column label="最近练习" width="150">
            <template #default="{ row }">
              <span class="time-text">{{ formatTime(row.lastPracticeTime) }}</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-hint">点击行或热力图色块可进入知识点详情</div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.mastery-page {
  padding: 24px;
  max-width: 1000px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 20px;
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

.empty-card {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 32px;
}

.empty-actions {
  display: flex;
  justify-content: center;
}

.lang-tabs {
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 8px 20px 20px;
}

.theme-section {
  margin-bottom: 24px;
}

.theme-section:last-child {
  margin-bottom: 4px;
}

.theme-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.theme-name {
  margin: 0;
  font-size: 15px;
  color: #0f172a;
}

.theme-stats {
  display: flex;
  align-items: center;
  gap: 12px;
}

.theme-avg {
  font-size: 13px;
  color: #64748b;
}

/* 热力图网格 */
.heat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(72px, 1fr));
  gap: 8px;
}

.cell {
  border-radius: 8px;
  padding: 10px 6px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  transition: transform 0.12s ease, box-shadow 0.12s ease;
  min-height: 52px;
  justify-content: center;
}

.cell:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 10px rgba(15, 23, 42, 0.1);
}

.cell--low {
  background: #dbeafe;
  color: #1e40af;
}

.cell--mid {
  background: #93c5fd;
  color: #1e3a8a;
}

.cell--high {
  background: #3b82f6;
  color: #ffffff;
}

.cell-name {
  font-size: 12px;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cell-value {
  font-size: 16px;
  font-weight: bold;
  line-height: 1;
}

.tip-line {
  font-size: 12px;
  line-height: 1.6;
}

.table-card {
  margin-top: 16px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 20px;
}

.table-title {
  margin: 0 0 14px;
  font-size: 16px;
  color: #0f172a;
}

.progress-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.time-text {
  font-size: 12px;
  color: #64748b;
}

.table-hint {
  margin-top: 10px;
  font-size: 12px;
  color: #94a3b8;
  text-align: right;
}
</style>

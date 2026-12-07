<script setup>
import { ref, computed, nextTick, onActivated } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { marked } from 'marked'
import {
  Calendar, Trophy, Timer, Promotion, Aim, TrendCharts, MagicStick, Refresh
} from '@element-plus/icons-vue'
import EChart from '../../components/EChart.vue'
import { streamSse } from '../../utils/sse'

defineOptions({ name: 'LearningReport' })

const loading = ref(true)
const report = ref(null)
const summary = ref('')
const streaming = ref(false)
const summaryBody = ref(null)

const stats = computed(() => report.value?.stats || {})
const renderedSummary = computed(() => (summary.value ? marked.parse(summary.value) : ''))

/** 没有任何学习行为时，图表画出来全是空轴，不如直接给空态引导 */
const isEmpty = computed(() =>
    !loading.value && report.value && !stats.value.studyDays && !stats.value.submitCount)

const statCards = computed(() => [
  { key: 'days', label: '学习天数', value: stats.value.studyDays || 0, unit: '天', icon: Calendar, color: '#3b82f6' },
  { key: 'streak', label: '当前连续', value: stats.value.currentStreak || 0, unit: '天', icon: Trophy, color: '#f59e0b',
    extra: `最长 ${stats.value.maxStreak || 0} 天` },
  { key: 'duration', label: '累计时长', value: stats.value.totalDurationMin || 0, unit: '分钟', icon: Timer, color: '#8b5cf6' },
  { key: 'submit', label: '代码提交', value: stats.value.submitCount || 0, unit: '次', icon: Promotion, color: '#0ea5e9',
    extra: `通过率 ${stats.value.acceptRate || 0}%` },
  { key: 'solved', label: '解出题目', value: stats.value.solvedProblemCount || 0, unit: '道', icon: Aim, color: '#10b981' },
  { key: 'mastery', label: '平均掌握度', value: stats.value.avgMastery || 0, unit: '分', icon: TrendCharts, color: '#ef4444',
    extra: `达标 ${stats.value.masteredPointCount || 0}/${stats.value.testedPointCount || 0}` }
])

// ──────────────── 图表配置 ────────────────

const radarOption = computed(() => {
  const radar = report.value?.radar || []
  if (radar.length < 3) return {}   // 少于 3 维画不成雷达
  return {
    tooltip: {
      trigger: 'item',
      formatter: () => radar.map(i => `${i.name}：${i.value} 分（${i.pointCount} 个知识点）`).join('<br/>')
    },
    radar: {
      indicator: radar.map(i => ({ name: i.name, max: 100 })),
      axisName: { color: '#64748b', fontSize: 12 },
      splitLine: { lineStyle: { color: '#e2e8f0' } },
      splitArea: { areaStyle: { color: ['#f8fafc', '#f1f5f9'] } },
      axisLine: { lineStyle: { color: '#e2e8f0' } }
    },
    series: [{
      type: 'radar',
      data: [{ value: radar.map(i => i.value), name: '主题掌握度' }],
      symbol: 'circle',
      symbolSize: 5,
      itemStyle: { color: '#3b82f6', borderColor: '#fff', borderWidth: 2 },
      lineStyle: { color: '#3b82f6', width: 2 },
      areaStyle: { color: 'rgba(59, 130, 246, 0.22)' }
    }]
  }
})

const heatmapOption = computed(() => {
  const heatmap = report.value?.heatmap || []
  if (!heatmap.length) return {}

  const max = Math.max(...heatmap.map(i => i.count), 4)
  const end = new Date()
  const start = new Date()
  start.setMonth(start.getMonth() - 5)   // 近半年，一屏放得下且格子够大

  const toRange = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

  return {
    tooltip: { formatter: (params) => `${params.value[0]}<br/>学习行为 ${params.value[1]} 次` },
    visualMap: {
      min: 0,
      max,
      calculable: false,
      orient: 'horizontal',
      left: 'center',
      bottom: 0,
      itemWidth: 12,
      itemHeight: 90,
      textStyle: { color: '#94a3b8', fontSize: 11 },
      inRange: { color: ['#eef2f7', '#bfdbfe', '#60a5fa', '#2563eb', '#1e40af'] }
    },
    calendar: {
      top: 30,
      left: 40,
      right: 20,
      cellSize: ['auto', 16],
      range: [toRange(start), toRange(end)],
      itemStyle: { color: '#f8fafc', borderWidth: 2, borderColor: '#fff' },
      splitLine: { show: false },
      yearLabel: { show: false },
      monthLabel: { color: '#64748b', fontSize: 11, nameMap: 'cn' },
      dayLabel: { color: '#94a3b8', fontSize: 11, nameMap: 'cn', firstDay: 1 }
    },
    series: [{
      type: 'heatmap',
      coordinateSystem: 'calendar',
      data: heatmap.map(i => [i.date, i.count])
    }]
  }
})

const trendOption = computed(() => {
  const trend = report.value?.trend || []
  if (!trend.length) return {}
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['提交', '通过'], right: 0, top: 0, textStyle: { color: '#64748b' } },
    grid: { left: 36, right: 16, top: 40, bottom: 28 },
    xAxis: {
      type: 'category',
      data: trend.map(i => i.date),
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisLabel: { color: '#94a3b8', fontSize: 11, interval: 4 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLine: { show: false },
      splitLine: { lineStyle: { color: '#f1f5f9' } },
      axisLabel: { color: '#94a3b8', fontSize: 11 }
    },
    series: [
      {
        name: '提交', type: 'line', smooth: true, symbolSize: 4,
        data: trend.map(i => i.submitCount),
        itemStyle: { color: '#3b82f6' },
        areaStyle: { color: 'rgba(59, 130, 246, 0.12)' }
      },
      {
        name: '通过', type: 'line', smooth: true, symbolSize: 4,
        data: trend.map(i => i.acceptedCount),
        itemStyle: { color: '#10b981' },
        areaStyle: { color: 'rgba(16, 185, 129, 0.12)' }
      }
    ]
  }
})

const behaviorOption = computed(() => {
  const items = report.value?.behaviorDistribution || []
  if (!items.length) return {}
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c} 次（{d}%）' },
    legend: { bottom: 0, textStyle: { color: '#64748b', fontSize: 12 } },
    color: ['#3b82f6', '#10b981', '#f59e0b', '#8b5cf6'],
    series: [{
      type: 'pie',
      radius: ['42%', '66%'],
      center: ['50%', '44%'],
      avoidLabelOverlap: true,
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      label: { color: '#475569', fontSize: 12 },
      data: items.map(i => ({ name: i.name, value: i.value }))
    }]
  }
})

const difficultyOption = computed(() => {
  const items = report.value?.difficultyStats || []
  if (!items.length) return {}
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { data: ['提交', '通过'], right: 0, top: 0, textStyle: { color: '#64748b' } },
    grid: { left: 36, right: 16, top: 40, bottom: 28 },
    xAxis: {
      type: 'category',
      data: items.map(i => i.difficulty),
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisLabel: { color: '#64748b', fontSize: 12 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLine: { show: false },
      splitLine: { lineStyle: { color: '#f1f5f9' } },
      axisLabel: { color: '#94a3b8', fontSize: 11 }
    },
    series: [
      { name: '提交', type: 'bar', barWidth: 22, data: items.map(i => i.submitCount), itemStyle: { color: '#93c5fd', borderRadius: [4, 4, 0, 0] } },
      { name: '通过', type: 'bar', barWidth: 22, data: items.map(i => i.acceptedCount), itemStyle: { color: '#10b981', borderRadius: [4, 4, 0, 0] } }
    ]
  }
})

// ──────────────── 数据加载 ────────────────

const loadReport = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/report/overview')
    if (res.data.code === 0) {
      report.value = res.data.data
    } else {
      ElMessage.error(res.data.message || '学习报告加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接报告服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}

const generateSummary = async () => {
  if (streaming.value) return
  streaming.value = true
  summary.value = ''
  try {
    await streamSse('/api/report/ai-summary/stream', {}, {
      onToken: (token) => {
        summary.value += token
        nextTick(() => {
          if (summaryBody.value) summaryBody.value.scrollTop = summaryBody.value.scrollHeight
        })
      },
      onEvent: (name, payload) => {
        if (name === 'error') summary.value += `\n\n❌ ${payload.message || 'AI 总结服务异常'}`
      }
    })
  } catch (err) {
    summary.value += `\n\n❌ ${err.message || '无法连接 AI 总结服务'}`
    ElMessage.error(err.message || '无法连接 AI 总结服务')
  } finally {
    streaming.value = false
  }
}

const masteryTagType = (level) => {
  if (level >= 80) return 'success'
  if (level >= 60) return 'warning'
  return 'danger'
}

onActivated(loadReport)
</script>

<template>
  <div class="report-page" v-loading="loading">
    <div class="report-container">

      <!-- 顶部操作条 -->
      <div class="page-toolbar">
        <div class="toolbar-title">
          <h2>学习报告</h2>
          <p v-if="stats.activePathName">
            当前路线：<b>{{ stats.activePathName }}</b>
            <el-progress
                :percentage="stats.activePathProgress || 0"
                :stroke-width="6"
                class="path-progress" />
          </p>
          <p v-else>还没有进行中的学习路线，去学习路线页生成一条吧</p>
        </div>
        <el-button :icon="Refresh" @click="loadReport" :disabled="loading">刷新数据</el-button>
      </div>

      <!-- 空态 -->
      <el-empty
          v-if="isEmpty"
          description="还没有学习数据，先去做一道编程题或完成一次能力测评吧" />

      <template v-else-if="report">
        <!-- 统计卡片 -->
        <div class="stat-grid">
          <div v-for="card in statCards" :key="card.key" class="stat-card">
            <div class="stat-icon" :style="{ background: card.color + '1a', color: card.color }">
              <el-icon><component :is="card.icon" /></el-icon>
            </div>
            <div class="stat-body">
              <div class="stat-label">{{ card.label }}</div>
              <div class="stat-value">
                {{ card.value }}<span class="stat-unit">{{ card.unit }}</span>
              </div>
              <div class="stat-extra" v-if="card.extra">{{ card.extra }}</div>
            </div>
          </div>
        </div>

        <!-- 雷达 + 热力图 -->
        <div class="chart-row">
          <el-card class="chart-card" shadow="never">
            <template #header><span class="card-title">能力雷达（按知识主题）</span></template>
            <EChart v-if="Object.keys(radarOption).length" :option="radarOption" height="340px" />
            <el-empty v-else :image-size="70" description="已测知识主题不足 3 个，先完成一次能力测评" />
          </el-card>

          <el-card class="chart-card" shadow="never">
            <template #header><span class="card-title">学习热力图（近半年）</span></template>
            <EChart v-if="Object.keys(heatmapOption).length" :option="heatmapOption" height="340px" />
            <el-empty v-else :image-size="70" description="暂无学习行为记录" />
          </el-card>
        </div>

        <!-- 趋势 + 行为分布 -->
        <div class="chart-row">
          <el-card class="chart-card chart-card-wide" shadow="never">
            <template #header><span class="card-title">近 30 日提交趋势</span></template>
            <EChart v-if="Object.keys(trendOption).length" :option="trendOption" height="300px" />
            <el-empty v-else :image-size="70" description="暂无提交记录" />
          </el-card>

          <el-card class="chart-card" shadow="never">
            <template #header><span class="card-title">学习行为分布</span></template>
            <EChart v-if="Object.keys(behaviorOption).length" :option="behaviorOption" height="300px" />
            <el-empty v-else :image-size="70" description="暂无学习行为记录" />
          </el-card>
        </div>

        <!-- 难度分布 + 强弱项 -->
        <div class="chart-row">
          <el-card class="chart-card" shadow="never">
            <template #header><span class="card-title">编程题难度分布</span></template>
            <EChart v-if="Object.keys(difficultyOption).length" :option="difficultyOption" height="280px" />
            <el-empty v-else :image-size="70" description="暂无提交记录" />
          </el-card>

          <el-card class="chart-card" shadow="never">
            <template #header><span class="card-title">知识点强弱项</span></template>
            <div class="point-columns">
              <div class="point-col">
                <div class="point-col-title strong">掌握最好</div>
                <div v-if="!report.strongPoints.length" class="point-empty">暂无数据</div>
                <div v-for="p in report.strongPoints" :key="'s' + p.pointId" class="point-item">
                  <span class="point-name">{{ p.name }}</span>
                  <el-tag size="small" :type="masteryTagType(p.masteryLevel)" effect="plain">
                    {{ p.masteryLevel }}
                  </el-tag>
                </div>
              </div>
              <div class="point-col">
                <div class="point-col-title weak">最需要补</div>
                <div v-if="!report.weakPoints.length" class="point-empty">暂无数据</div>
                <div v-for="p in report.weakPoints" :key="'w' + p.pointId" class="point-item">
                  <span class="point-name">{{ p.name }}</span>
                  <el-tag size="small" :type="masteryTagType(p.masteryLevel)" effect="plain">
                    {{ p.masteryLevel }}
                  </el-tag>
                </div>
              </div>
            </div>
          </el-card>
        </div>

        <!-- AI 学习建议 -->
        <el-card class="summary-card" shadow="never">
          <template #header>
            <div class="summary-header">
              <span class="card-title">
                <el-icon class="summary-icon"><MagicStick /></el-icon>
                AI 学习总结与建议
              </span>
              <el-button
                  type="primary"
                  :icon="MagicStick"
                  :loading="streaming"
                  @click="generateSummary">
                {{ summary ? '重新生成' : '生成报告' }}
              </el-button>
            </div>
          </template>

          <div v-if="!summary && !streaming" class="summary-placeholder">
            点击「生成报告」，AI 会结合上面所有数据给出阶段性总结与下一步的行动清单。
          </div>
          <div v-else ref="summaryBody" class="summary-body markdown-body" v-html="renderedSummary"></div>
        </el-card>
      </template>
    </div>
  </div>
</template>

<style scoped>
.report-page {
  padding: 24px;
  min-height: 100%;
}

.report-container {
  max-width: 1280px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

/* 顶部工具条 */
.page-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}

.toolbar-title h2 {
  margin: 0 0 6px;
  font-size: 20px;
  color: var(--tutor-ink);
}

.toolbar-title p {
  margin: 0;
  font-size: 13px;
  color: var(--tutor-muted);
  display: flex;
  align-items: center;
  gap: 10px;
}

.toolbar-title b {
  color: #1e293b;
}

.path-progress {
  width: 180px;
}

/* 统计卡片 */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 14px;
}

.stat-card {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 14px;
  padding: 16px;
  display: flex;
  align-items: center;
  gap: 12px;
}

.stat-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}

.stat-body {
  min-width: 0;
}

.stat-label {
  font-size: 12.5px;
  color: var(--tutor-muted);
}

.stat-value {
  font-size: 22px;
  font-weight: bold;
  color: var(--tutor-ink);
  line-height: 1.3;
}

.stat-unit {
  font-size: 12px;
  font-weight: normal;
  color: #94a3b8;
  margin-left: 3px;
}

.stat-extra {
  font-size: 11.5px;
  color: #94a3b8;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 图表行 */
.chart-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
}

.chart-card {
  border-radius: 16px;
  border: 1px solid var(--tutor-border);
}

.chart-card-wide {
  grid-column: span 1;
}

.card-title {
  font-size: 14.5px;
  font-weight: bold;
  color: #1e293b;
  display: flex;
  align-items: center;
  gap: 6px;
}

/* 强弱项 */
.point-columns {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 20px;
  min-height: 280px;
}

.point-col-title {
  font-size: 13px;
  font-weight: bold;
  margin-bottom: 10px;
  padding-bottom: 8px;
  border-bottom: 1px dashed #e2e8f0;
}

.point-col-title.strong {
  color: #10b981;
}

.point-col-title.weak {
  color: #ef4444;
}

.point-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px solid #f8fafc;
}

.point-name {
  font-size: 13px;
  color: #475569;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.point-empty {
  font-size: 13px;
  color: #94a3b8;
  padding: 10px 0;
}

/* AI 总结 */
.summary-card {
  border-radius: 16px;
  border: 1px solid var(--tutor-border);
}

.summary-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.summary-icon {
  color: #8b5cf6;
}

.summary-placeholder {
  font-size: 13.5px;
  color: #94a3b8;
  padding: 28px 0;
  text-align: center;
}

.summary-body {
  max-height: 520px;
  overflow-y: auto;
  padding-right: 8px;
}

/* Markdown 渲染 */
.markdown-body {
  font-size: 14px;
  line-height: 1.75;
  color: #334155;
}

.markdown-body :deep(h2) {
  font-size: 15.5px;
  color: var(--tutor-ink);
  margin: 20px 0 10px;
  padding-left: 10px;
  border-left: 3px solid #3b82f6;
}

.markdown-body :deep(h3) {
  font-size: 14.5px;
  color: #1e293b;
  margin: 16px 0 8px;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  padding-left: 22px;
}

.markdown-body :deep(li) {
  margin: 5px 0;
}

.markdown-body :deep(strong) {
  color: var(--tutor-ink);
}

.markdown-body :deep(code) {
  background: #f1f5f9;
  color: #db2777;
  padding: 1px 5px;
  border-radius: 4px;
  font-family: Consolas, "Fira Code", monospace;
  font-size: 13px;
}

.markdown-body :deep(pre) {
  background: #1e293b;
  color: #e2e8f0;
  padding: 14px;
  border-radius: 8px;
  overflow-x: auto;
}

.markdown-body :deep(pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
}

@media (max-width: 1200px) {
  .stat-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .chart-row {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .page-toolbar, .toolbar-title p { flex-wrap: wrap; gap: 12px; }
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; }
  .stat-card { padding: 12px 9px; gap: 8px; }
  .stat-icon { width: 30px; height: 30px; border-radius: 7px; font-size: 16px; }
  .chart-card { min-width: 0; }
  .path-progress { width: min(100%, 180px); }
}

</style>

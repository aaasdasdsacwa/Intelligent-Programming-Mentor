<script setup>
import { ref, onMounted, onBeforeUnmount, watch } from 'vue'
import * as echarts from 'echarts/core'
import { RadarChart } from 'echarts/charts'
import { TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

// 按需引入：仅雷达图 + tooltip
echarts.use([RadarChart, TooltipComponent, CanvasRenderer])

const props = defineProps({
  // [{ name, value }] 8 维能力数据
  radar: { type: Array, default: () => [] },
  height: { type: String, default: '360px' }
})

const chartEl = ref(null)
let chart = null

const render = () => {
  if (!chartEl.value || !props.radar.length) return
  if (!chart) {
    chart = echarts.init(chartEl.value)
  }
  chart.setOption({
    tooltip: { trigger: 'item' },
    radar: {
      indicator: props.radar.map(i => ({ name: i.name, max: 100 })),
      // 文字用墨色 token，网格退让
      axisName: { color: '#64748b', fontSize: 12 },
      splitLine: { lineStyle: { color: '#e2e8f0' } },
      splitArea: { areaStyle: { color: ['#f8fafc', '#f1f5f9'] } },
      axisLine: { lineStyle: { color: '#e2e8f0' } }
    },
    series: [
      {
        type: 'radar',
        data: [{ value: props.radar.map(i => i.value), name: '能力值' }],
        symbol: 'circle',
        symbolSize: 5,
        // 单一强调色 + 白色表面环
        itemStyle: { color: '#3b82f6', borderColor: '#ffffff', borderWidth: 2 },
        lineStyle: { color: '#3b82f6', width: 2 },
        areaStyle: { color: 'rgba(59, 130, 246, 0.22)' }
      }
    ]
  })
}

const resize = () => {
  if (chart) chart.resize()
}

watch(() => props.radar, render, { deep: true })
onMounted(() => {
  render()
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<template>
  <div ref="chartEl" :style="{ width: '100%', height }"></div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import * as echarts from 'echarts/core'
import { RadarChart, LineChart, PieChart, BarChart, HeatmapChart } from 'echarts/charts'
import {
  TooltipComponent,
  GridComponent,
  LegendComponent,
  CalendarComponent,
  VisualMapComponent,
  TitleComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

// 按需注册：报告页用到的图表与组件一次性登记，避免每个页面各注册一遍
echarts.use([
  RadarChart, LineChart, PieChart, BarChart, HeatmapChart,
  TooltipComponent, GridComponent, LegendComponent, CalendarComponent, VisualMapComponent, TitleComponent,
  CanvasRenderer
])

const props = defineProps({
  option: { type: Object, default: () => ({}) },
  height: { type: String, default: '320px' }
})

const chartEl = ref(null)
let chart = null

const render = async () => {
  if (!props.option || !Object.keys(props.option).length) return
  await nextTick()
  if (!chartEl.value) return
  if (!chart) {
    chart = echarts.init(chartEl.value)
  }
  // notMerge：维度数量变化时旧的 series 不能残留
  chart.setOption(props.option, true)
}

const resize = () => chart && chart.resize()

watch(() => props.option, render, { deep: true })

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

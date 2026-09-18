<script setup>
import { ref, onMounted, onBeforeUnmount, watch } from 'vue'
import * as echarts from 'echarts/core'
import { GraphChart } from 'echarts/charts'
import { TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

// 按需引入：仅关系图 + tooltip
echarts.use([GraphChart, TooltipComponent, CanvasRenderer])

const props = defineProps({
  // [{id, name, category}] category: current 当前点 / prereq 前置 / next 后继 / related 相关
  nodes: { type: Array, default: () => [] },
  // [{source, target, relationType}] relationType: prerequisite / related
  links: { type: Array, default: () => [] },
  height: { type: String, default: '340px' }
})

const chartEl = ref(null)
let chart = null

const CATEGORY_TEXT = {
  current: '当前知识点',
  prereq: '前置',
  next: '后继',
  related: '相关'
}
const RELATION_TEXT = {
  prerequisite: '前置依赖',
  related: '相关'
}

const render = () => {
  if (!chartEl.value || !props.nodes.length) return
  if (!chart) {
    chart = echarts.init(chartEl.value)
  }
  chart.setOption({
    tooltip: {
      trigger: 'item',
      formatter: (p) => {
        if (p.dataType === 'edge') {
          return `${p.data.sourceName} → ${p.data.targetName}<br/>${RELATION_TEXT[p.data.relationType] || p.data.relationType}`
        }
        return `${p.data.name}<br/><span style="color:#94a3b8">${CATEGORY_TEXT[p.data.category] || ''}</span>`
      }
    },
    series: [
      {
        type: 'graph',
        layout: 'force',
        // 力导向布局：围绕当前点展开
        force: { repulsion: 320, edgeLength: [90, 160], gravity: 0.08 },
        roam: true,
        label: { show: true, fontSize: 12, color: '#334155', position: 'bottom' },
        emphasis: { focus: 'adjacency', label: { fontWeight: 'bold' } },
        categories: [
          {
            name: 'current',
            itemStyle: { color: '#3b82f6', borderColor: '#ffffff', borderWidth: 2 },
            label: { color: '#0f172a', fontWeight: 'bold' }
          },
          { name: 'prereq', itemStyle: { color: '#93c5fd', borderColor: '#ffffff', borderWidth: 1 } },
          { name: 'next', itemStyle: { color: '#60a5fa', borderColor: '#ffffff', borderWidth: 1 } },
          { name: 'related', itemStyle: { color: '#f59e0b', borderColor: '#ffffff', borderWidth: 1 } }
        ],
        data: props.nodes.map(n => ({
          id: String(n.id),
          name: n.name,
          category: n.category || 'next',
          symbolSize: n.category === 'current' ? 62 : 42,
          symbol: 'circle'
        })),
        links: props.links.map(l => ({
          source: String(l.source),
          target: String(l.target),
          relationType: l.relationType,
          sourceName: (props.nodes.find(n => n.id === l.source) || {}).name,
          targetName: (props.nodes.find(n => n.id === l.target) || {}).name,
          lineStyle: {
            color: l.relationType === 'related' ? '#f59e0b' : '#94a3b8',
            width: l.relationType === 'related' ? 1.5 : 1.5,
            type: l.relationType === 'related' ? 'dashed' : 'solid',
            opacity: 0.7
          }
        })),
        edgeSymbol: ['none', 'arrow'],
        edgeSymbolSize: 7,
        // 边颜色取每条的 lineStyle
        lineStyle: { color: '#94a3b8', curveness: 0.1 }
      }
    ]
  })
}

const resize = () => {
  if (chart) chart.resize()
}

watch(() => [props.nodes, props.links], render, { deep: true })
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

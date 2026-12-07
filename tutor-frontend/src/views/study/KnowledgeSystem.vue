<script setup>
import { ref, computed, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import { ElMessage } from 'element-plus'

const router = useRouter()

// 知识树数据（5 语言 → 24 主题 → 108 知识点）
const tree = ref([])
const loading = ref(true)
// 右栏当前选中的主题
const selectedTheme = ref(null)
const selectedLanguage = ref(null)

const loadTree = async () => {
  loading.value = true
  try {
    const res = await axios.get('/api/knowledge/tree')
    if (res.data.code === 0) {
      tree.value = res.data.data || []
    } else {
      ElMessage.error(res.data.message || '知识体系加载失败')
    }
  } catch (err) {
    ElMessage.error('无法连接知识体系服务，请确认后端已启动')
  } finally {
    loading.value = false
  }
}
onActivated(loadTree)

// el-tree 数据：语言 → 主题 → 知识点
const treeData = computed(() => tree.value.map(l => ({
  id: `lang-${l.id}`,
  label: `${l.icon ? l.icon + ' ' : ''}${l.name}`,
  type: 'language',
  children: l.children.map(t => ({
    id: `theme-${t.id}`,
    label: t.name,
    type: 'theme',
    theme: t,
    children: t.points.map(p => ({
      id: `point-${p.id}`,
      label: p.name,
      type: 'point',
      point: p
    }))
  }))
})))

// 统计条
const stats = computed(() => {
  const languageCount = tree.value.length
  const themeCount = tree.value.reduce((s, l) => s + l.children.length, 0)
  const pointCount = tree.value.reduce((s, l) => s + l.children.reduce((t, c) => t + c.points.length, 0), 0)
  return { languageCount, themeCount, pointCount }
})

const handleNodeClick = (data, node) => {
  if (data.type === 'point') {
    router.push(`/workspace/study/point/${data.point.id}`)
    return
  }
  if (data.type === 'theme') {
    // 选中主题：右栏展示其知识点卡片
    selectedLanguage.value = tree.value.find(l => l.children.some(t => t.id === data.theme.id))
    selectedTheme.value = data.theme
    // 保证主题节点展开
    node.expanded = true
  }
}

const difficultyType = (d) => d === 'easy' ? 'success' : (d === 'hard' ? 'danger' : 'warning')
const difficultyText = (d) => d === 'easy' ? '入门' : (d === 'hard' ? '困难' : '中等')

const goPoint = (id) => router.push(`/workspace/study/point/${id}`)
</script>

<template>
  <div class="knowledge-page">
    <div class="page-head">
      <h2 class="page-title">知识体系</h2>
      <p class="page-desc">树形知识分类与知识点依赖关系浏览——点击左侧知识点进入详情，查看前置/后继依赖、学习资源与关联课程。</p>
    </div>

    <el-skeleton v-if="loading" :rows="8" animated />

    <div v-else class="layout">
      <!-- 左栏：分类树 -->
      <div class="tree-panel">
        <el-tree
            :data="treeData"
            :props="{ label: 'label', children: 'children' }"
            node-key="id"
            default-expand-all
            highlight-current
            @node-click="handleNodeClick"
        >
          <template #default="{ data }">
            <span class="tree-node" :class="`tree-node--${data.type}`">
              <span class="tree-node-label">{{ data.label }}</span>
              <el-tag v-if="data.type === 'point'" size="small" :type="difficultyType(data.point.difficulty)" effect="plain">
                {{ difficultyText(data.point.difficulty) }}
              </el-tag>
            </span>
          </template>
        </el-tree>
      </div>

      <!-- 右栏：统计 + 选中主题的知识点 -->
      <div class="detail-panel">
        <div class="stats-bar">
          <div class="stat-item">
            <span class="stat-num">{{ stats.languageCount }}</span>
            <span class="stat-label">编程语言</span>
          </div>
          <div class="stat-item">
            <span class="stat-num">{{ stats.themeCount }}</span>
            <span class="stat-label">知识主题</span>
          </div>
          <div class="stat-item">
            <span class="stat-num">{{ stats.pointCount }}</span>
            <span class="stat-label">知识点</span>
          </div>
        </div>

        <template v-if="selectedTheme">
          <div class="theme-head">
            <h3 class="theme-title">
              {{ selectedLanguage?.name }} / {{ selectedTheme.name }}
            </h3>
            <span class="theme-count">{{ selectedTheme.points.length }} 个知识点</span>
          </div>
          <div class="point-grid">
            <div
                v-for="p in selectedTheme.points"
                :key="p.id"
                class="point-card"
                @click="goPoint(p.id)"
            >
              <div class="point-card-name">{{ p.name }}</div>
              <div class="point-card-meta">
                <el-tag size="small" :type="difficultyType(p.difficulty)" effect="plain">
                  {{ difficultyText(p.difficulty) }}
                </el-tag>
                <span class="point-card-tag">{{ p.tag }}</span>
              </div>
            </div>
          </div>
        </template>
        <el-empty v-else description="点击左侧主题查看其知识点，或直接点击知识点进入详情" :image-size="90" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.knowledge-page {
  padding: 24px;
  max-width: 1200px;
  margin: 0 auto;
}

.page-head {
  margin-bottom: 20px;
}

.page-title {
  margin: 0 0 6px;
  font-size: 20px;
  color: var(--tutor-ink);
}

.page-desc {
  margin: 0;
  font-size: 13px;
  color: var(--tutor-muted);
}

.layout {
  display: grid;
  grid-template-columns: minmax(200px, 265px) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.tree-panel {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 16px 12px;
  max-height: 72vh;
  overflow: auto;
}

.tree-node {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}

.tree-node--point .tree-node-label {
  color: #334155;
}

.detail-panel {
  background: #fff;
  border: 1px solid var(--tutor-border);
  border-radius: 12px;
  padding: 20px;
  min-height: 420px;
}

.stats-bar {
  display: flex;
  gap: 16px;
  margin-bottom: 20px;
  padding-bottom: 16px;
  border-bottom: 1px solid #f1f5f9;
}

.stat-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  background: #f8fafc;
  border-radius: 8px;
  padding: 12px 0;
}

.stat-num {
  font-size: 24px;
  font-weight: bold;
  color: var(--tutor-primary);
}

.stat-label {
  font-size: 12px;
  color: var(--tutor-muted);
}

.theme-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 14px;
}

.theme-title {
  margin: 0;
  font-size: 16px;
  color: var(--tutor-ink);
}

.theme-count {
  font-size: 12px;
  color: #94a3b8;
}

.point-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 180px), 1fr));
  gap: 12px;
}

.point-card {
  border: 1px solid var(--tutor-border);
  border-radius: 10px;
  padding: 14px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.point-card:hover {
  border-color: var(--tutor-primary);
  box-shadow: 0 2px 8px rgba(59, 130, 246, 0.12);
}

.point-card-name {
  font-size: 14px;
  color: var(--tutor-ink);
  font-weight: 500;
  margin-bottom: 10px;
}

.point-card-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.point-card-tag {
  font-size: 11px;
  color: #94a3b8;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 1030px) {
  .layout { grid-template-columns: minmax(0, 1fr); gap: 14px; }
  .tree-panel { max-height: min(43dvh, 360px); }
  .detail-panel { min-height: 0; }
}

@media (max-width: 520px) {
  .detail-panel { padding: 15px; }
  .point-grid { grid-template-columns: 1fr; }
  .stats-bar { gap: 8px; }
}

</style>

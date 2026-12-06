<script setup>
import { ref, onMounted, onActivated, computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import axios from 'axios'

const router = useRouter()
const route = useRoute()
const loading = ref(false)

// 联合筛选与分页表单
const queryForm = ref({
  current: 1,
  pageSize: 10,
  title: '',
  difficulty: '',
  tags: ''
})

const total = ref(0)
const problems = ref([])

// 计算属性：当前是否处于路线图关卡锁定过滤模式
const isFilterMode = computed(() => {
  return !!route.query.tag
})

// 🌟 核心优化 1：新增探测函数，用于感知本地 localStorage 是否通过了该题目 [1]
// 🌟 高健壮性探测函数：自动清洗后端可能残留的双引号、单引号与首尾空格
// 🌟 核心改进：读取本地题目的答题历史状态：'1'-已通过，'2'-未通过，'0'-未开始 [1]
const getLocalProblemStatus = (id) => {
  if (id === null || id === undefined) return '0'
  const cleanId = String(id).trim().replace(/^["']|["']$/g, '')
  const val = localStorage.getItem(`solved_problem_${cleanId}`)
  if (val === '1') return '1'
  if (val === '2') return '2'
  return '0'
}

// 分页与条件加载列表
const fetchProblemList = async () => {
  loading.value = true
  try {
    const res = await axios.post('/api/problem/list/page', queryForm.value)
    if (res.data.code === 0) {
      problems.value = res.data.data.records
      total.value = res.data.data.total
    } else {
      ElMessage.error(res.data.message || '加载编程题列表失败')
    }
  } catch (err) {
    ElMessage.error('无法连接后端服务，请检查网络或后端是否开启')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (route.query.tag) {
    queryForm.value.tags = String(route.query.tag)
  }
  axios.post('/api/session/start', { sessionType: 'coding' }).catch(() => {})
})

onActivated(() => {
  if (route.query.tag) {
    queryForm.value.tags = String(route.query.tag)
  }
  fetchProblemList()
})

const handleReset = () => {
  queryForm.value = {
    current: 1,
    pageSize: 10,
    title: '',
    difficulty: '',
    tags: ''
  }
  if (route.query.tag) {
    router.push('/workspace/coding/problems')
  } else {
    fetchProblemList()
  }
}

const handleClearTagFilter = () => {
  queryForm.value.tags = ''
  router.push('/workspace/coding/problems')
}

const handleGoPractice = (problemId) => {
  router.push(`/problems/${problemId}`)
}

const handleQuickSearchTag = (tag) => {
  queryForm.value.tags = tag
  queryForm.value.current = 1
  fetchProblemList()
}
</script>

<template>
  <div class="problems-page">
    <div class="problems-container">
      <header class="problem-list-heading">
        <div>
          <h2 class="page-title">编程题库</h2>
          <p class="page-desc">按标题、难度或标签筛选题目，进入做题台编写和提交代码。</p>
        </div>
        <span v-if="total" class="problem-list-count">{{ total }} 道题</span>
      </header>

      <!-- 路线通关模式联动提示 -->
      <transition name="el-zoom-in-top">
        <div class="active-filter-ribbon" v-if="isFilterMode">
          <div class="ribbon-left">
            <el-icon size="18"><Aim /></el-icon>
            <span>正在查看路线关联的题目 <code>{{ queryForm.tags }}</code></span>
          </div>
          <el-button type="warning" size="small" icon="CircleClose" @click="handleClearTagFilter">
            清除路线筛选
          </el-button>
        </div>
      </transition>

      <el-card class="table-card" shadow="never">
        <!-- 筛选过滤器工具栏 -->
        <div class="filter-wrapper">
          <div class="input-group">
            <el-input
                v-model="queryForm.title"
                placeholder="搜索题目标题"
                aria-label="题目标题"
                style="width: 200px"
                clearable
                prefix-icon="Search"
                @keyup.enter="fetchProblemList"
                @clear="fetchProblemList"
            />

            <el-select
                v-model="queryForm.difficulty"
                placeholder="难度"
                aria-label="题目难度"
                style="width: 140px"
                clearable
                @change="fetchProblemList"
            >
              <el-option label="简单 (Easy)" value="easy" />
              <el-option label="中等 (Medium)" value="medium" />
              <el-option label="困难 (Hard)" value="hard" />
            </el-select>

            <el-input
                v-model="queryForm.tags"
                placeholder="技术标签"
                aria-label="技术标签"
                style="width: 160px"
                clearable
                prefix-icon="PriceTag"
                @keyup.enter="fetchProblemList"
                @clear="fetchProblemList"
            />
          </div>

          <div class="btn-group">
            <el-button type="primary" icon="Search" @click="fetchProblemList">查询</el-button>
            <el-button icon="Refresh" @click="handleReset">重置</el-button>
          </div>
        </div>

        <!-- 核心题目数据表格 -->
        <el-table
            v-loading="loading"
            :data="problems"
            style="width: 100%"
            stripe
            class="custom-table"
        >
          <!-- 编号 -->
          <el-table-column prop="id" label="编号" width="90" align="center" />

          <!-- 题目标题 -->
          <el-table-column prop="title" label="题目标题" min-width="180">
            <template #default="scope">
              <span class="problem-title-click" @click="handleGoPractice(scope.row.id)">
                {{ scope.row.title }}
              </span>
            </template>
          </el-table-column>

          <!-- 难度等级 -->
          <el-table-column prop="difficulty" label="难度等级" width="110" align="center">
            <template #default="scope">
              <div class="difficulty-indicator">
                <span
                    class="indicator-dot"
                    :class="{
                    'dot-easy': scope.row.difficulty === 'easy',
                    'dot-medium': scope.row.difficulty === 'medium',
                    'dot-hard': scope.row.difficulty === 'hard'
                  }"
                ></span>
                <span class="difficulty-text">
                  {{ scope.row.difficulty === 'easy' ? '简单' : (scope.row.difficulty === 'medium' ? '中等' : '困难') }}
                </span>
              </div>
            </template>
          </el-table-column>

          <!-- 匹配知识标签 -->
          <el-table-column prop="tags" label="匹配知识标签" min-width="150">
            <template #default="scope">
              <div class="tags-wrapper">
                <el-tag
                    v-for="tag in (scope.row.tags ? scope.row.tags.split(',') : [])"
                    :key="tag"
                    size="small"
                    class="interactive-tag"
                    @click="handleQuickSearchTag(tag.trim())"
                >
                  {{ tag.trim() }}
                </el-tag>
              </div>
            </template>
          </el-table-column>

          <!-- 🌟 核心优化 2：独立的【评测状态】展示列，支持读取本地持久化通关标记 [2] -->

          <el-table-column label="评测状态" width="130" align="center">
            <template #default="scope">
              <!-- 💡 优先检测本地状态，再检测后端状态 [2] -->
              <el-tag v-if="scope.row.judgeStatus === 1 || getLocalProblemStatus(scope.row.id) === '1'" type="success" effect="plain" round>
                <el-icon style="vertical-align: middle; margin-right: 4px;"><CircleCheck /></el-icon>
                <span>已通过</span>
              </el-tag>
              <el-tag v-else-if="scope.row.judgeStatus === 2 || getLocalProblemStatus(scope.row.id) === '2'" type="danger" effect="plain" round>
                <el-icon style="vertical-align: middle; margin-right: 4px;"><CircleClose /></el-icon>
                <span>未通过</span>
              </el-tag>
              <el-tag v-else type="info" effect="plain" round>
                <span>未开始</span>
              </el-tag>
            </template>
          </el-table-column>

          <!-- 🌟 核心优化 3：独立的【操作】按钮列，根据本地通关状态实现“绿色重新挑战”与“蓝色开始练习”的自动转换 -->
          <el-table-column label="操作" width="140" align="center">
            <template #default="scope">
              <el-button
                  :type="scope.row.judgeStatus === 1 || getLocalProblemStatus(scope.row.id) === '1' ? 'success' : 'primary'"
                  size="small"
                  :icon="scope.row.judgeStatus === 1 || getLocalProblemStatus(scope.row.id) === '1' ? 'RefreshLeft' : 'Edit'"
                  class="challenge-btn"
                  @click="handleGoPractice(scope.row.id)"
              >
                {{ scope.row.judgeStatus === 1 || getLocalProblemStatus(scope.row.id) === '1' ? '重新挑战' : '开始练习' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-footer">
          <div class="total-summary">
            共检索到 <b>{{ total }}</b> 道符合条件的题目
          </div>
          <el-pagination
              v-model:current-page="queryForm.current"
              v-model:page-size="queryForm.pageSize"
              :total="total"
              layout="prev, pager, next"
              background
              @current-change="fetchProblemList"
          />
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.problems-page { padding: 24px; }
.problems-container { max-width: 1200px; margin: 0 auto; display: flex; flex-direction: column; gap: 20px; }
.problem-list-heading { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px; }
.problem-list-heading h2 { margin: 0 0 5px; }
.problem-list-heading p { margin: 0; }
.problem-list-count { padding: 4px 10px; border: 1px solid var(--tutor-border); border-radius: 20px; color: var(--tutor-muted); background: var(--tutor-surface); font-size: 12px; }
.active-filter-ribbon { background: #fff4e1; color: #754814; border: 1px solid #f0d9ac; border-radius: 10px; padding: 12px 15px; display: flex; flex-wrap: wrap; gap: 10px; justify-content: space-between; align-items: center; }
.ribbon-left { display: flex; align-items: center; gap: 8px; font-size: 13px; }
.ribbon-left code { padding: 2px 6px; border-radius: 4px; background: rgb(255 255 255 / 65%); }
.table-card { border-radius: var(--tutor-radius); border: 1px solid var(--tutor-border); }
.filter-wrapper { display: flex; flex-wrap: wrap; gap: 10px; justify-content: space-between; align-items: center; margin-bottom: 16px; border-bottom: 1px solid var(--tutor-border); padding-bottom: 14px; }
.input-group { display: flex; flex-wrap: wrap; gap: 8px; }
.input-group :is(.el-select, .el-input) { max-width: 100%; }
.btn-group { display: flex; gap: 8px; }
.btn-group .el-button + .el-button { margin-left: 0; }
.custom-table { border-radius: 8px; overflow: hidden; }
.problem-title-click { font-weight: 650; color: var(--tutor-primary); cursor: pointer; }
.problem-title-click:hover { text-decoration: underline; }
.difficulty-indicator { display: inline-flex; align-items: center; gap: 8px; }
.indicator-dot { width: 8px; height: 8px; border-radius: 50%; display: inline-block; }
.dot-easy { background-color: var(--tutor-success); }
.dot-medium { background-color: var(--el-color-warning); }
.dot-hard { background-color: var(--el-color-danger); }
.difficulty-text { font-size: 13.5px; color: #334155; }
.tags-wrapper { display: flex; flex-wrap: wrap; gap: 6px; }
.interactive-tag { cursor: pointer; }
.interactive-tag:hover { background-color: var(--tutor-primary-soft); color: var(--tutor-primary); }
.pagination-footer { display: flex; flex-wrap: wrap; gap: 10px; justify-content: space-between; align-items: center; margin-top: 16px; padding-top: 14px; border-top: 1px solid var(--tutor-border); }
.total-summary { font-size: 13px; color: var(--tutor-muted); }
.total-summary b { color: var(--tutor-ink); }
</style>

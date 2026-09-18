<script setup>
// 占位页统一组件：后续阶段实现正式页面时直接替换引用即可
// 规范见 docs/02-page-tree-and-routes.md 第 5 节
defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  phase: { type: String, default: '后续阶段' }
})
</script>

<template>
  <div class="page-placeholder">
    <el-card class="placeholder-card" shadow="never">
      <div class="placeholder-header">
        <span class="placeholder-title">{{ title }}</span>
        <el-tag size="small" type="primary" effect="plain">计划 {{ phase }} 上线</el-tag>
      </div>
      <el-empty :description="description || '该模块正在建设中，敬请期待'" />
    </el-card>
  </div>
</template>

<style scoped>
.page-placeholder {
  padding: 24px;
  height: 100%;
}

.placeholder-card {
  max-width: 860px;
  margin: 0 auto;
  border-radius: 12px;
}

.placeholder-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 12px;
  border-bottom: 1px solid #e2e8f0;
}

.placeholder-title {
  font-size: 18px;
  font-weight: bold;
  color: #0f172a;
}
</style>

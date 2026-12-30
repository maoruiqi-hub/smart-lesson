<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue'

defineProps<{ stats: { open: number; answered: number; scheduled: number } }>()
const emit = defineEmits<{ refresh: [] }>()
</script>

<template>
  <header class="qa-dashboard modern-card">
    <h1 class="page-title">互动答疑</h1>
    <div class="summary-counts">
      <span>待回复 <strong>{{ stats.open }}</strong></span>
      <span>已回复 <strong>{{ stats.answered }}</strong></span>
      <span>预约会议 <strong>{{ stats.scheduled }}</strong></span>
    </div>
    <button class="action-btn ghost" type="button" @click="emit('refresh')">
      <el-icon><Refresh /></el-icon> 刷新
    </button>
  </header>
</template>

<style scoped>
.qa-dashboard { background: white; border: 1px solid #e1ebe9; border-radius: 10px }
.qa-dashboard {
  padding: 16px 24px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px 20px;
  flex-shrink: 0;
  min-height: 34px;
}
.page-title {
  margin: 0 auto 0 0;
  font-size: 22px;
  font-weight: 650;
  color: #20363e;
}
.summary-counts {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px 20px;
  font-size: 14px;
  color: #4e5969;
}
.summary-counts strong { margin-left: 4px; font-size: 16px; color: var(--text-main); }

.action-btn {
  background: white; color: var(--el-color-primary); border: 1px solid #dce5ff;
  padding: 8px 16px; border-radius: 10px; font-size: 13px; font-weight: 600;
  cursor: pointer; display: flex; align-items: center; gap: 6px;
  transition: background-color .3s, border-color .3s;
}
.action-btn:hover { background: #f0f4ff; border-color: var(--el-color-primary) }
@media (max-width:760px) { .page-title { font-size:19px } }
</style>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import SegmentedControl from '../shared/SegmentedControl.vue'

defineProps<{ active: 'manual' | 'auto' }>()
const router = useRouter()
const modes = [{id:'manual', label:'手动组卷'}, {id:'auto', label:'自动组卷'}] as const
</script>

<template>
  <nav class="paper-compose-nav" aria-label="试卷组卷页面导航">
    <el-button link :icon="ArrowLeft" @click="router.push({ path:'/teacher/exams', query:{ tab:'papers' } })">返回题库组卷</el-button>
    <SegmentedControl label="组卷方式" :model-value="active" :options="modes"
      @update:model-value="router.push($event === 'manual' ? '/teacher/exams/compose' : '/teacher/exams/compose/auto')" />
  </nav>
</template>

<style scoped>
.paper-compose-nav { display:flex; align-items:center; gap:16px; flex-wrap:wrap }
.paper-compose-nav .el-button { color:#4e5969; font-weight:500 }
.paper-compose-nav .el-button:hover { color:var(--el-color-primary) }
@media(max-width:760px) {
  .paper-compose-nav { gap:8px; width:100% }
  .paper-compose-nav :deep(.segment-btn) { flex:1 }
}
</style>

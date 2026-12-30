<script setup lang="ts">
import { ref, useId } from 'vue'
import { Filter } from '@element-plus/icons-vue'

defineProps<{ label: string; active: number; compact?: boolean }>()
const expanded = ref(false)
const filterId = useId()
</script>

<template>
  <div class="record-toolbar" :class="{ compact }">
    <div class="table-toolbar">
      <slot />
      <el-button class="show-filters" :icon="Filter" :aria-expanded="expanded" :aria-controls="filterId"
        @click="expanded = !expanded">
        {{ expanded ? '收起筛选' : '筛选' }}{{ active ? ' (' + active + ')' : '' }}
      </el-button>
      <slot name="actions" />
    </div>
    <div :id="filterId" class="record-filters" :class="{ expanded }" role="search" :aria-label="label">
      <slot name="filters" />
    </div>
  </div>
</template>

<style scoped>
.record-toolbar { display:flex; flex-direction:column-reverse; flex:none }
.table-toolbar .show-filters { display:none }
@media (max-height:600px), (max-width:760px) {
  .record-toolbar { flex-direction:column }
  .table-toolbar .show-filters { display:inline-flex; margin-left:auto }
  .record-toolbar .record-filters:not(.expanded) { display:none }
  .record-toolbar .record-filters.expanded {
    display:grid;
    grid-template-columns:repeat(2,minmax(0,1fr)) auto;
    padding-block:8px;
    border-bottom:1px solid #edf0f5;
  }
  .record-filters :deep(.el-select__wrapper) { min-height:36px }
}
@media (max-width: 620px) {
  .record-toolbar .table-toolbar, .record-toolbar .record-filters.expanded {
    display:grid;
    grid-template-columns:repeat(2,minmax(0,1fr));
  }
  .record-toolbar .table-toolbar :deep(.el-button) { margin:0; min-width:0; padding-inline:6px }
  .table-toolbar .show-filters:last-child:nth-child(odd) { grid-column:1/-1 }
  .record-filters :slotted(.filter-actions) { grid-column:1/-1; margin-left:0 }
  .record-filters :deep(.filter-actions .el-button) { flex:1 }
}
.compact { flex-direction:column; gap:12px }
.compact .table-toolbar,.compact .record-filters.expanded {
  display:flex; align-items:center; flex-wrap:wrap; gap:10px;
}
.compact .show-filters { display:inline-flex; margin-left:auto }
.compact .show-filters[aria-expanded=true] { background:#eff9f6; color:var(--el-color-primary); border-color:#bdded6 }
.compact .record-filters:not(.expanded) { display:none }
.compact .record-filters.expanded { padding:12px; background:#f6f8fa; border:0; border-radius:9px }
.compact :deep(.el-button) { margin-block:0 }
.compact .record-filters :slotted(.el-button) { flex:none; margin-left:auto }
.compact .table-toolbar :slotted(.el-select),.compact .table-toolbar :slotted(.el-input) { width:auto; flex:1 1 180px; max-width:310px }
@container(max-width:650px) {
  .compact .table-toolbar :slotted(.el-select),.compact .table-toolbar :slotted(.el-input) { max-width:none; flex-basis:45% }
  .compact .show-filters { margin-left:0 }
}
@container(max-width:475px) {
  .compact .table-toolbar :slotted(.el-select),.compact .table-toolbar :slotted(.el-input) { flex-basis:100% }
}
</style>

<script setup lang="ts">
const page = defineModel<number>('currentPage', { required: true })
const size = defineModel<number>('pageSize', { required: true })
withDefaults(defineProps<{
  total: number
  unit?: string
  pageSizes?: number[]
  disabled?: boolean
  compact?: boolean
}>(), {
  unit: '条',
  pageSizes: () => [5, 10, 20, 50],
})
const emit = defineEmits<{ change: [page: number, size: number] }>()

function resize(next: number) {
  if (next === size.value) return
  size.value = next
  page.value = 1
  emit('change', 1, next)
}
function go(next: number) {
  if (next === page.value) return
  page.value = next
  emit('change', next, size.value)
}
</script>

<template>
  <div class="table-pagination" role="group" :class="{ 'is-compact': compact }">
    <span class="total-text"><slot name="total">共 {{ total }} {{ unit }}</slot></span>
    <el-pagination
      background :current-page="page" :page-size="size" :total="total" :page-sizes="pageSizes"
      :disabled="disabled" :pager-count="5" :size="compact ? 'small' : 'default'"
      :layout="compact ? 'sizes, prev, slot, next' : 'sizes, prev, pager, next, jumper'"
      @update:current-page="go" @update:page-size="resize"
    >
      <span v-if="compact" class="position">{{ page }} / {{ Math.max(1, Math.ceil(total / size)) }}</span>
    </el-pagination>
  </div>
</template>

<style scoped>
.table-pagination {
  container-type: inline-size;
  flex: none;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 14px;
  padding-top: 14px;
  min-width: 0;
  font-size: 14px;
  color: var(--el-text-color-regular);
}
.total-text, .position { white-space: nowrap; font-variant-numeric: tabular-nums; }
.table-pagination.list-footer { padding-block: 10px; }
.analysis-records > .table-pagination:not(.is-compact) { padding: 10px 16px; }
.table-pagination .el-pagination {
  margin: 0 0 0 auto;
  max-width: 100%;
  justify-content: flex-end;
  flex-wrap: wrap;
  row-gap: 8px;
}
.table-pagination :deep(.el-pagination__sizes .el-select) { width: 112px; }
.table-pagination :deep(.el-pagination__jump) { margin-left: 12px; }
.table-pagination.is-compact { padding: 10px; font-size: 13px; border-top: 1px solid var(--el-border-color-lighter); }
.table-pagination.is-compact .el-pagination { width: 100%; }
.table-pagination.is-compact :deep(.el-pagination__sizes) { margin: 0 auto 0 0; }
.table-pagination.is-compact :deep(.el-pagination__sizes .el-select) { width: 88px; }
.position { padding: 0 2px; }
@media (max-height: 850px) {
  .table-pagination { padding-top: 8px; }
  .analysis-records > .table-pagination:not(.is-compact) { padding-block: 7px; }
}
@container (max-width: 700px) {
  .table-pagination :deep(.el-pagination__sizes .el-select) { width: 100px; }
  .table-pagination :deep(.el-pagination__sizes) { margin-right: 6px; }
  .table-pagination :deep(.el-pagination__jump) { margin-left: 6px; }
  .table-pagination :deep(.el-pagination.is-background .btn-prev),
  .table-pagination :deep(.el-pagination.is-background .btn-next),
  .table-pagination :deep(.el-pagination.is-background .el-pager li) { margin-inline: 2px; min-width: 26px; }
}
@container (min-width: 461px) and (max-width: 575px) {
  .table-pagination :deep(.el-pagination.is-background .el-pager li) { margin-inline: 1px; min-width: 24px; }
  .table-pagination :deep(.el-pagination__jump .el-input) { width: 46px; }
  .table-pagination :deep(.el-pagination__sizes .el-select__wrapper) { padding-inline: 6px; }
}
@container (max-width: 460px) {
  .table-pagination:not(.is-compact) .el-pagination { width: 100%; justify-content: center; }
}
</style>

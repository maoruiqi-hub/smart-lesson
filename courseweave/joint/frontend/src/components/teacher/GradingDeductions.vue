<script setup lang="ts">
import { computed } from 'vue'
import { ArrowRight } from '@element-plus/icons-vue'
import { axes, type Dimension } from '../../api/grading'
import { useContentWidth } from '../../composables/useContentWidth'

const props = defineProps<{ items: Dimension[]; max: number }>()
const width = useContentWidth('host')
const compact = computed(() => width.value > 0 && width.value < 400)
const columns = computed(() => {
  if (width.value && width.value < 310) return { axis: 94, score: 46, weight: 34, lost: 46 }
  if (compact.value) return { axis: 106, score: 58, weight: 46, lost: 58 }
  if (width.value && width.value < 560) return { axis: 108, score: 84, weight: 50, lost: 64 }
  return { axis: 126, score: 100, weight: 66, lost: 80 }
})
const rows = computed(() => props.items.map(d => ({
  ...d,
  title: axes[d.dimensionCode],
  detail: d.issues?.trim() || d.reason?.trim(),
  // Convert hundredths of the percentage score to points on this assignment.
  lost: Math.round(Math.round(props.max * 100) * d.weight * (10000 - Math.round(d.score * 100)) / 1000000) / 100,
})))
</script>

<template>
  <div ref="host" class="deduction-table">
    <el-table :data="rows" row-key="dimensionCode" row-class-name="deduction" aria-label="扣分明细">
      <el-table-column label="评分维度" :width="columns.axis">
        <template #default="{ row }">
          <el-tag effect="light" disable-transitions>{{ row.title }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="详情" min-width="34" :align="compact ? 'center' : 'left'">
        <template #default="{ row }">
          <el-popover v-if="row.detail" trigger="click" placement="bottom-start"
            width="min(360px, calc(100vw - 32px))" :show-arrow="false">
            <template #reference>
              <el-button class="detail-trigger" link type="primary" :aria-label="'查看' + row.title + '扣分详情'">
                <span class="excerpt">{{ compact ? '查看' : row.detail }}</span>
                <el-icon v-if="!compact"><ArrowRight /></el-icon>
              </el-button>
            </template>
            <div class="deduction-detail">
              <header><strong>{{ row.title }}</strong><b class="lost">扣 {{ row.lost }} 分</b></header>
              <p v-if="compact" class="scale">维度分 {{ row.score }} / 100　权重 {{ row.weight }}%</p>
              <p>{{ row.detail }}</p>
              <p v-if="row.improvement && row.improvement !== row.detail"><strong>改进建议</strong>{{ row.improvement }}</p>
            </div>
          </el-popover>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="维度分" :width="columns.score" align="right">
        <template #default="{ row }">
          {{ row.score }}<span class="scale" :class="{ 'sr-only': compact }"> / 100</span>
        </template>
      </el-table-column>
      <el-table-column label="权重" :width="columns.weight" align="right">
        <template #default="{ row }">{{ row.weight }}%</template>
      </el-table-column>
      <el-table-column label="扣分" :width="columns.lost" align="right">
        <template #default="{ row }"><b class="lost">{{ row.lost }}<span v-if="!compact"> 分</span></b></template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style scoped>
.deduction-table { font-variant-numeric:tabular-nums; }
.deduction-table .el-table {
  --el-table-header-bg-color:#f3f7f7;
  --el-table-header-text-color:#466067;
  --el-table-text-color:#2d454d;
  --el-table-border-color:#e5eceb;
  --el-table-row-hover-bg-color:#f6faf9;
}
.deduction-table :deep(.el-table__inner-wrapper::before) { display:none; }
.deduction-table :deep(tr:last-child td) { border-bottom:0; }
.deduction-table :deep(.cell) { white-space:nowrap; padding-inline:10px; }
.deduction-table :deep(td.el-table__cell) { padding-block:9px; }
.deduction-table .el-tag { border:0; font-size:14px; color:#146a60; background:#eaf5f2; }
.detail-trigger { width:100%; padding:0; min-height:26px; color:#3b565e; justify-content:flex-start; }
.detail-trigger :deep(> span) { min-width:0; gap:4px; }
.detail-trigger .el-icon { color:#779893; flex:none; }
.detail-trigger:hover,.detail-trigger:focus-visible { color:var(--el-color-primary); }
.excerpt { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.scale { color:#697f84; }
.sr-only { position:absolute; width:1px; height:1px; overflow:hidden; clip-path:inset(50%); }
.lost { color:#a55510; font-weight:600; }
.deduction-detail { overflow-wrap:anywhere; max-height:50vh; overflow:auto; color:#354d55; line-height:1.7; }
.deduction-detail header { display:flex; justify-content:space-between; gap:8px; color:#1b383f; }
.deduction-detail p { white-space:pre-wrap; margin:8px 0 0; }
.deduction-detail p strong { color:#146a60; margin-right:10px; }
@container (min-width:400px) {
  .detail-trigger :deep(> span) { flex:1; justify-content:space-between; }
}
@container (max-width:559px) {
  .deduction-table :deep(.cell) { padding-inline:5px; }
  .deduction-table .el-tag { padding-inline:6px; }
}
@container (max-width:399px) {
  .deduction-table :deep(.cell) { padding-inline:2px; font-size:13px; }
  .deduction-table .el-tag { font-size:13px; padding-inline:4px; }
  .detail-trigger { justify-content:center; color:var(--el-color-primary); font-size:13px; }
}
@media (min-width:1151px) and (max-height:850px) {
  .deduction-table :deep(.el-table th.el-table__cell),
  .deduction-table :deep(.el-table td.el-table__cell) { padding-block:5px; }
}
</style>

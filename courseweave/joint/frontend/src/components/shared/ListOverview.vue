<script setup lang="ts">
import StatsGrid, { type OverviewStat } from './StatsGrid.vue'

defineProps<{
  title: string
  inline?: boolean
  compact?: boolean
  analytics?: boolean
  stats: readonly OverviewStat[]
}>()
</script>

<template>
  <header class="list-overview" :class="{ inline, analytics, compact }">
    <div class="title-area">
      <h1 class="page-title">{{ title }}</h1>
      <slot />
    </div>
    <StatsGrid :stats="stats" :compact="compact" :analytics="analytics" />
  </header>
</template>

<style scoped>
.list-overview {
  display: flex; align-items: center; flex-wrap: wrap; gap: 12px 20px; flex-shrink: 0;
  background: white; border: 1px solid #edf0f5; border-radius: 20px;
  padding: 18px 24px; box-shadow: 0 4px 18px rgb(25 40 74 / 4%);
}
.title-area { flex:none }
.list-overview > .stats-grid { flex:1 1 auto; min-width:0 }
.list-overview:not(.inline,.analytics,.compact) .title-area { margin-right:auto }
.list-overview:not(.inline,.analytics,.compact) > .stats-grid { flex:0 1 auto }
.list-overview > .stats-grid:deep(.stat-card) { flex:1 0 auto; justify-content:center }
@media(min-width:761px) {
  .list-overview:not(.analytics) > .stats-grid { flex:0 1 auto }
  .list-overview:is(.compact,.inline):not(.analytics) > .stats-grid:deep(.stat-card) { flex:0 0 auto; min-width:clamp(116px, 12vw, 166px) }
  .list-overview.analytics > .stats-grid { max-width:920px }
}
@media(max-width:760px) {
  .list-overview > .stats-grid { flex-basis:100% }
  .list-overview.compact { gap:8px; padding:12px }
  .compact > .stats-grid { display:grid; grid-template-columns:repeat(2,minmax(0,166px)); max-width:340px }
  .compact > .stats-grid:deep(.stat-info) { flex-wrap:wrap; justify-content:center; text-align:center; gap:4px }
  .compact > .stats-grid:deep(.note) { display:block; white-space:normal }
}
.page-title { margin: 0; font-size: 22px; font-weight: 650; color: #20363e }
@media (max-width: 1120px), (max-height: 720px) {
  .list-overview { padding: 14px 18px }
}
@media (max-width: 760px) {
  .page-title { font-size: 19px }
}
/* 分析页面始终保留标题与五项指标，换查询时不按数值长度临时换行。 */
@container (min-width:770px) {
  .list-overview.analytics { flex-wrap:nowrap; gap:14px }
  .analytics .title-area { flex:none }
}
@container (min-width:666px) and (max-width:769px) {
  .list-overview.analytics { gap:8px; padding:10px 14px }
}
@container (max-width:665px) {
  .list-overview.analytics { padding:12px; gap:8px }
}
@media (max-height:600px) {
  .list-overview.analytics { padding:8px 12px; gap:8px }
}
@media (max-height:600px) and (min-width:761px) {
  .list-overview.compact { padding-block:7px }
  .compact .title-area { display:flex; align-items:center; gap:12px }
}
</style>

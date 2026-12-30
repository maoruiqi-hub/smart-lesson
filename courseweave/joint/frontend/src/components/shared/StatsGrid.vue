<script setup lang="ts">
import type { Component } from 'vue'

export interface OverviewStat {
  label: string
  value: number | string
  unit?: string
  second?: { label: string; value: number }
  note?: string
  noteTitle?: string
  icon: Component
  tone: 'folder' | 'blue' | 'primary' | 'warning' | 'success' | 'danger'
}

defineProps<{ stats: readonly OverviewStat[]; analytics?: boolean; compact?: boolean }>()
</script>

<template>
  <div class="stats-grid" :class="{ analytics, compact }">
    <div v-for="stat in stats" :key="stat.label" class="stat-card">
      <div class="stat-icon" :class="stat.tone" aria-hidden="true"><el-icon><component :is="stat.icon" /></el-icon></div>
      <div v-if="stat.second" class="stat-info pair">
        <span>{{stat.label}} <b>{{stat.value}} 份</b></span>
        <span>{{stat.second.label}} <b>{{stat.second.value}} 份</b></span>
      </div>
      <div v-else class="stat-info">
        <span class="stat-val">{{ stat.value }}<small v-if="stat.unit">{{ stat.unit }}</small></span>
        <span class="stat-lbl">{{ stat.label }}<span v-if="stat.note" class="note" :title="stat.noteTitle"> · {{ stat.note }}</span></span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.stats-grid { display: flex; flex-wrap: wrap; gap: 12px }
.stat-card {
  display: flex; align-items: center; gap: 12px; min-width: 126px;
  padding: 10px 16px; background: #f7f8fa; border-radius: 14px;
}
.stat-icon {
  display: grid; place-items: center; width: 38px; height: 38px;
  border-radius: 12px; font-size: 20px;
}
.folder { background: #edf2ff; color: var(--el-color-primary) }
.blue { background: #e5f3ff; color: #166ee9 }
.primary { background: var(--el-color-primary-light-9); color: var(--el-color-primary) }
.warning { background: #fff3dc; color: #d36d08 }
.success { background: #dcfaef; color: #078661 }
.danger { background: #ffe7e8; color: #f53f3f }
.stat-info { font-variant-numeric:tabular-nums; display: flex; flex-direction: column; gap: 3px }
.pair span {display:flex;gap:10px;justify-content:space-between;font-size:12px;color:#637083}
.pair b {color:#1d333c;font-size:13px}
.stat-val { color: #1d2129; font-size: 22px; font-weight: 700; line-height: 1.1 }
.stat-val small { margin-left: 3px; font-size: 13px; font-weight: 500; color: #637083 }
.note { white-space: nowrap }
.stat-lbl { color: #637083; font-size: 13px }
@media (max-width: 1120px), (max-height: 720px) {
  .stats-grid { gap: 8px }
  .stat-card { min-width: 0; padding: 6px 10px; gap: 8px }
  .stat-icon { width: 32px; height: 32px; font-size: 18px }
  .stat-val { font-size: 18px }
}
@media (max-width: 768px) {
  .stat-info { flex-direction: row-reverse; align-items: center; gap: 6px }
  .stat-icon { display: none }
}
/* 成绩与学习分析有五项指标，窄屏将带分母的两项放在首行。 */
@container (max-width:1080px) {
  .analytics .stat-card { min-width:0; padding:8px 10px; gap:8px }
  .analytics .stat-icon { width:30px; height:30px; font-size:17px }
  .analytics .stat-val { font-size:19px }
  .stats-grid.analytics { gap:8px }
}
@container (min-width:666px) {
  .stats-grid.analytics { flex-wrap:nowrap; min-width:0 }
  .analytics .stat-card { min-width:0; white-space:nowrap }
  .analytics .stat-info { flex-direction:column; align-items:start }
}
@container (min-width:666px) and (max-width:769px) {
  .stats-grid.analytics { width:100% }
  .analytics .stat-card { flex:auto }
}
@container (max-width:950px) {
  .analytics .stat-icon { display:none }
}
@container (min-width:666px) and (max-width:855px) {
  .analytics .stat-card { padding-inline:6px }
  .analytics .stat-lbl { font-size:12px }
}
@container (max-width:665px) {
  .stats-grid.analytics { display:grid; grid-template-columns:repeat(6,minmax(0,1fr)); width:100%; gap:6px }
  .analytics .stat-card { grid-column:span 2; padding:6px 4px; justify-content:center }
  .analytics .stat-card:first-child,.analytics .stat-card:last-child { grid-column:span 3; grid-row:1 }
  .analytics .stat-info { flex-direction:column; align-items:center; gap:3px }
  .analytics .stat-lbl { font-size:12px }
}
@container (min-width:770px) and (max-width:950px) {
  .analytics .stat-card { padding-inline:8px }
}
@media (max-height:600px) {
  .analytics .stat-card { padding:4px 8px }
  .analytics .stat-val { font-size:16px }
}
@media (max-height:600px) and (min-width:761px) {
  .compact .stat-info { flex-direction:row-reverse; gap:6px; align-items:baseline }
  .compact .stat-card { padding:6px 8px }
  .compact .stat-icon { display:none }
  .analytics .stat-info { flex-direction:column; align-items:start; gap:1px }
}
</style>

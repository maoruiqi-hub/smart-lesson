<script setup lang="ts">
defineProps<{ suggested?: number | null; final?: number | null; max: number; label: string; dirty?: boolean }>()
</script>

<template>
  <div class="score-pair" aria-live="polite">
    <div v-if="suggested != null">
      <span>AI 建议分</span>
      <div class="value"><strong>{{ suggested }}</strong><small> / {{ max }}</small></div>
    </div>
    <div>
      <span>{{ label }} <small v-if="dirty">· 未保存</small></span>
      <div class="value"><slot><strong>{{ final ?? '—' }}</strong></slot><small> / {{ max }}</small></div>
    </div>
  </div>
</template>

<style scoped>
.score-pair { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,1.2fr); gap:8px; font-variant-numeric:tabular-nums }
.score-pair > div { background:#f7f8fa; padding:9px 12px; border-radius:12px; min-width:0; color:#637083; font-size:13px }
.score-pair > div:last-child { background:#e8f7f3; color:#166650 }
.value { display:flex; align-items:baseline; gap:5px; flex-wrap:wrap; margin-top:3px; line-height:1.3 }
strong { font-size:22px; color:#1d2129; overflow-wrap:anywhere }
.score-pair > div:last-child strong { color:var(--el-color-primary) }
small { font-size:12px; color:#637083 }
.value :slotted(.el-input-number) { width:86px; max-width:100% }
.value :deep(input) { font-size:16px; font-weight:600; color:var(--el-color-primary) }
@media (max-width:540px), (max-height:740px) {
  .score-pair > div { padding:6px 9px }
  strong { font-size:19px }
}
.score-pair > div:only-child {
  grid-column:1/-1; display:flex; align-items:center; justify-content:space-between;
  flex-wrap:wrap; gap:4px; padding-block:7px;
}
.score-pair > div:only-child .value { margin:0 }
</style>

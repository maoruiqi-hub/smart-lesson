<script setup lang="ts">
import { InfoFilled } from '@element-plus/icons-vue'
</script>

<template>
  <div class="context-note">
    <el-icon aria-hidden="true"><InfoFilled /></el-icon>
    <div><slot /></div>
    <slot name="action" />
  </div>
</template>

<style scoped>
.context-note {
  display:grid; grid-template-columns:auto minmax(0,1fr) auto; gap:8px; align-items:center;
  padding:10px 14px; border-radius:9px; background:#f0f7f6; color:#3d605e;
  font-size:13px; line-height:1.6; overflow-wrap:anywhere;
}
.el-icon { color:var(--el-color-primary); font-size:16px }
.context-note :slotted(strong) { color:#1b4845 }
@media(max-width:600px) {
  .context-note { grid-template-columns:auto minmax(0,1fr) }
  .context-note :slotted(.el-button) { grid-column:1/-1 }
}
</style>

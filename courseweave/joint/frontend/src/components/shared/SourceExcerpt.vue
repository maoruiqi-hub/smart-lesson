<script setup lang="ts">
import { Document } from '@element-plus/icons-vue'
defineProps<{ label?: string; text?: string }>()
</script>

<template>
  <blockquote v-if="text" class="source-excerpt">
    <cite><el-icon aria-hidden="true"><Document /></el-icon>{{ label || '课件摘录' }}</cite>
    {{ text }}
  </blockquote>
</template>

<style scoped>
.source-excerpt { margin:4px 0; color:#536676; font-size:13px; line-height:1.75; overflow-wrap:anywhere; white-space:pre-wrap }
cite { display:inline-flex; gap:5px; align-items:center; vertical-align:middle; padding:2px 8px; max-width:100%;
  margin-right:9px; border-radius:8px; background:#e9f5f2; font-size:12px; font-weight:500; line-height:1.6; font-style:normal; color:#11695e }
</style>

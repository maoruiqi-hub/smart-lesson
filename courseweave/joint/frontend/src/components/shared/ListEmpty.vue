<script setup lang="ts">
defineProps<{ title: string; rounded?: boolean }>()
</script>

<template>
  <div class="empty-state" :class="{ rounded }">
    <el-empty :image-size="70" description=" " aria-hidden="true" />
    <h3>{{ title }}</h3>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex; flex: 1; flex-direction: column; align-items: center; justify-content: center;
  min-height: 260px; border: 1px solid #edf0f5; border-radius: 10px; background: white;
}
.rounded { border-radius: 16px }
.el-empty { padding: 0; --el-empty-description-margin-top: 0 }
h3 { margin: 0 0 8px; font-size: 16px; color: #1d2129 }
</style>

<script setup lang="ts">
defineProps<{ title: string }>()
</script>

<template>
  <header class="lesson-header">
    <h1>{{ title }}</h1>
    <slot />
  </header>
</template>

<style scoped>
.lesson-header {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  min-width: 0;
  padding: 18px 24px;
  background: white;
  border: 1px solid #e1ebe9;
  border-radius: 10px;
}
h1 { margin: 0; color: #1d2129; font-size: 22px; font-weight: 600; line-height: normal }
@media (max-width: 768px) {
  .lesson-header { padding: 14px 18px }
}
</style>

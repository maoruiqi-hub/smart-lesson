<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const title = computed(() => String(route.meta.title ?? '学生端模块'))
</script>

<template>
  <section class="module-placeholder">
    <p>{{ title }}</p>
    <h1>该模块会在后续迭代中继续完善</h1>
  </section>
</template>

<style scoped>
.module-placeholder {
  flex: 1;
  width: 100%;
  max-width: 1400px;
  margin: 0 auto;
  display: grid;
  place-content: center;
  gap: 10px;
  text-align: center;
  border-radius: 16px;
  background: var(--bg-white);
  box-shadow: var(--card-shadow);
}

.module-placeholder p {
  margin: 0;
  color: var(--primary-color);
  font-size: 15px;
  font-weight: 800;
}

.module-placeholder h1 {
  margin: 0;
  color: var(--text-secondary);
  font-size: 18px;
  font-weight: 600;
}
</style>

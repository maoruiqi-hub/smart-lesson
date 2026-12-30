<script setup lang="ts">
import { Search } from '@element-plus/icons-vue'

defineProps<{ placeholder: string; searchLabel?: string; searchFirst?: boolean }>()
const search = defineModel<string>({ required: true })
defineEmits<{ submit: [] }>()
</script>

<template>
  <div class="list-toolbar" :class="{ grouped:searchFirst }">
    <slot v-if="!searchFirst" />
    <el-input v-model="search" class="capsule-search" :placeholder="placeholder"
      :aria-label="searchLabel || placeholder" clearable @keyup.enter="$emit('submit')">
      <template #prefix><el-icon><Search /></el-icon></template>
    </el-input>
    <slot v-if="searchFirst" />
  </div>
</template>

<style scoped>
.list-toolbar {
  display: flex; flex: none; justify-content: space-between;
  align-items: center; gap: 16px; min-width: 0;
}
.list-toolbar.grouped { gap:10px; justify-content:flex-start }
.grouped .capsule-search { flex:1 1 360px; min-width:0 }
@media(max-width:768px){ .grouped .capsule-search { flex:auto } }
.capsule-search { width: 280px; flex-shrink: 0; max-width: 100% }
.capsule-search :deep(.el-input__wrapper) {
  border-radius: 10px; background-color: white; box-shadow: none;
  border: 1px solid #edf0f5; height: 40px; padding: 0 16px;
  transition: box-shadow .3s, border-color .3s;
}
.capsule-search :deep(.el-input__wrapper.is-focus) {
  border-color: var(--el-color-primary); box-shadow: 0 0 0 3px rgb(59 108 255 / 10%);
}
@media (min-width: 769px) and (max-width: 1120px) {
  .capsule-search { width: 220px }
}
@media (max-width: 768px) {
  .list-toolbar { flex-direction: column; align-items: stretch }
  .capsule-search { width: 100% }
}
</style>

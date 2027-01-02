<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(defineProps<{
  items: readonly string[]
  limit?: number
}>(), { limit: 2 })

const labels = computed(() => props.items.filter(name => typeof name === 'string' && name.trim()))
const visible = computed(() => labels.value.slice(0, props.limit))
const more = computed(() => labels.value.slice(props.limit))
</script>

<template>
  <span v-if="labels.length" class="knowledge-tags">
    <el-tag v-for="(name, index) in visible" :key="index" type="primary" size="small"
      effect="light" disable-transitions><span :title="name">{{ name }}</span></el-tag>
    <el-tooltip v-if="more.length" placement="top" :trigger="['hover', 'focus', 'click']" effect="light">
      <template #content>
        <span class="knowledge-extra"><span v-for="(name, index) in more" :key="index">{{ name }}</span></span>
      </template>
      <el-button class="knowledge-more" size="small" :aria-label="'另有 ' + more.length + ' 个知识点'">
        +{{ more.length }}
      </el-button>
    </el-tooltip>
  </span>
  <span v-else class="knowledge-empty">—</span>
</template>

<style scoped>
.knowledge-tags {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  vertical-align: middle;
  gap: 4px 6px;
  max-width: 100%;
  min-width: 0;
}
.knowledge-tags .el-tag { max-width: 100%; font-weight: 400; }
.knowledge-tags :deep(.el-tag__content) { overflow: hidden; text-overflow: ellipsis; }
.knowledge-tags .knowledge-more { height: 22px; padding: 0 6px; font-weight: 500; }
.knowledge-extra { display: grid; gap: 6px; max-width: min(320px, 75vw); max-height: min(320px, 50vh); overflow-y: auto; overflow-wrap: anywhere; }
.knowledge-empty { color: var(--el-text-color-secondary); }
</style>

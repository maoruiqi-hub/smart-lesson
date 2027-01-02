<script setup lang="ts">
import { computed } from 'vue'
import { teaching } from '../../stores/teaching'

const model = defineModel<number | number[] | null>()
type ChapterOption = { value: number; label: string; children: ChapterOption[] }

// Build the hierarchy by id, even when the API returns a section before its parent.
const tree = computed(() => {
  const nodes = teaching.course?.catalogNodes ?? []
  const options = new Map<number, ChapterOption>()
  for (const node of nodes) options.set(node.id, { value: node.id, label: node.title, children: [] })
  const roots: ChapterOption[] = []
  for (const node of nodes) {
    const parent = node.parentId == null ? undefined : options.get(node.parentId)
    const item = options.get(node.id)!
    if (parent && parent !== item) parent.children.push(item)
    else roots.push(item)
  }
  return roots
})
</script>

<template>
  <el-tree-select v-model="model" class="chapter-select" :data="tree" node-key="value"
    check-strictly filterable default-expand-all :render-after-expand="false" :expand-on-click-node="false"
    popper-class="course-chapter-popup" no-data-text="暂无章节" no-match-text="未找到匹配章节" />
</template>

<style scoped>
.chapter-select { width:100%; min-width:0; }
:global(.course-chapter-popup .el-tree-node__content) { min-height:34px; padding-right:12px; }
:global(.course-chapter-popup .el-tree-node__label) { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
</style>

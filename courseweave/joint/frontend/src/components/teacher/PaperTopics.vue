<script setup lang="ts">
import { computed } from 'vue'
import KnowledgeTags from '../KnowledgeTags.vue'
import type { PaperItem } from '../../api/papers'
import { chapterTitle, useCourseKnowledge } from '../../stores/knowledgeHub'

const props = defineProps<{ paper: PaperItem }>()
const { knowledgeNames, byId } = useCourseKnowledge()

// A saved question may refer to a knowledge point that has since been renamed.
const topics = computed(() => {
  const snapshot = new Map<number, string>()
  const chapters = new Map<number, number>()
  for (const question of props.paper.questions ?? []) {
    const ids = question.knowledgeNodeIds ?? []
    const labels = question.knowledgeNodeNames
    ids.forEach((id, i) => {
      const label = labels?.length === ids.length ? labels[i]?.trim() : undefined
      if (label) snapshot.set(id, label)
      if (question.catalogNodeId && !chapters.has(id)) chapters.set(id, question.catalogNodeId)
    })
  }
  const ids = new Set(props.paper.knowledgeNodeIds ?? snapshot.keys())
  return [...ids].map(id => ({
    name: snapshot.get(id) || knowledgeNames([id])[0]!,
    chapter: chapterTitle(byId.value.get(id)?.catalogNodeId ?? chapters.get(id)),
  }))
})
const sections = computed(() => {
  const groups = new Map<string, string[]>()
  for (const {name, chapter} of topics.value) {
    if (!groups.has(chapter)) groups.set(chapter, [])
    groups.get(chapter)!.push(name)
  }
  return [...groups].sort(([a], [b]) => a.localeCompare(b, 'zh-CN', { numeric: true }))
})
</script>

<template>
  <el-popover v-if="topics.length" trigger="click" placement="bottom-start" width="min(390px, 92vw)"
    :title="'知识点覆盖（' + topics.length + '）'">
    <template #reference>
      <button type="button" class="knowledge" :aria-label="'查看全部 ' + topics.length + ' 个知识点'">
        <KnowledgeTags :items="topics.slice(0, 2).map(item => item.name)" />
        <el-tag v-if="topics.length > 2" size="small" type="info">+{{ topics.length - 2 }}</el-tag>
      </button>
    </template>
    <el-scrollbar max-height="min(320px, 50vh)" always>
      <div v-for="[chapter, names] in sections" :key="chapter" class="topics">
        <strong>{{ chapter }}</strong>
        <div><KnowledgeTags :items="names" :limit="names.length" /></div>
      </div>
    </el-scrollbar>
  </el-popover>
  <el-tag v-else size="small" type="warning">待补充知识点</el-tag>
</template>

<style scoped>
.knowledge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  max-width: 100%;
  padding: 0;
  font: inherit;
  color: inherit;
  background: none;
  border: none;
  cursor: pointer;
}
.knowledge > .el-tag { flex: none }
.knowledge:hover :deep(.el-tag) { border-color: var(--el-color-primary-light-5) }
.topics { line-height: 1.75; overflow-wrap: anywhere; padding-right: 10px; color: #52686d }
.topics strong { color: #20363e }
.topics + .topics { border-top: 1px solid #e5eceb; padding-top: 8px; margin-top: 8px }
</style>

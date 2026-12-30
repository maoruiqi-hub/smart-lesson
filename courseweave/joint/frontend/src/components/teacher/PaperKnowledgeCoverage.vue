<script setup lang="ts">
import { ref, watch } from 'vue'
import { getPaperCoverage, type PaperCoverage } from '../../api/papers'
import PaperKnowledgeGroups from './PaperKnowledgeGroups.vue'

const props = defineProps<{ paperId: number }>()
const coverage = ref<PaperCoverage>()
const failed = ref(false)
async function load() {
  const id = props.paperId
  failed.value = false
  coverage.value = undefined
  try {
    const { data } = await getPaperCoverage(id)
    if (props.paperId === id) coverage.value = data
  } catch {
    if (props.paperId === id) failed.value = true
  }
}
watch(() => props.paperId, load, { immediate: true })
</script>

<template>
  <section class="coverage">
    <div v-if="failed" role="alert">试卷知识点覆盖情况加载失败 <el-button link type="primary" @click="load">重试</el-button></div>
    <div v-else-if="!coverage">正在加载知识点覆盖情况…</div>
    <template v-else>
      <strong>知识点覆盖</strong>
      <span>{{ coverage.knowledgeCount }} 个知识点 · {{ coverage.chapterIds.length }} 个章节 · 未关联有效知识点 {{ coverage.unlinkedQuestionCount }} 题</span>
      <p v-if="!coverage.hasSnapshot" class="warning">旧卷缺少知识点快照，按当前题库展示。发布前请另存新卷。</p>
      <PaperKnowledgeGroups v-if="coverage.nodes.length" title="已覆盖" :nodes="coverage.nodes" />
    </template>
  </section>
</template>

<style scoped>
.coverage { margin: 18px 0; padding: 14px 18px; background: #f3f9f8; border-radius: 12px; font-size: 14px; color: #43596b; line-height: 1.65; }
.coverage strong { color: #17554f; margin-right: 14px; }
.coverage p { margin: 6px 0; }
.warning { color: #93491b; }
</style>

<script setup lang="ts">
import type { QuestionDto } from '../../api/questions'
import { chapterTitle } from '../../stores/knowledgeHub'
import { difficultyName } from './questionData'

defineProps<{
  question: Partial<Pick<QuestionDto, 'difficulty' | 'catalogNodeId'>>
  score?: number
  scoreTitle?: string
  hideChapter?: boolean
}>()
</script>

<template>
  <div class="meta-line">
    <slot />
    <span v-if="score != null" class="score" :title="scoreTitle">{{ score }} 分</span>
    <el-tag v-if="question.difficulty" size="small" :type="question.difficulty === 'HARD' ? 'danger' : question.difficulty === 'MEDIUM' ? 'warning' : 'success'"
      disable-transitions>{{ difficultyName(question.difficulty) }}</el-tag>
    <span v-if="!hideChapter">{{ chapterTitle(question.catalogNodeId) }}</span>
  </div>
</template>

<style scoped>
.meta-line { min-height:27px; display:flex; flex-wrap:wrap; align-items:center; justify-content:flex-end; gap:6px 12px; }
.score { white-space:nowrap; }
@container (max-width:680px) {
  .meta-line { justify-content:flex-start; }
}
</style>

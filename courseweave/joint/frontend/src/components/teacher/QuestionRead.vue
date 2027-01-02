<script setup lang="ts">
import { computed } from 'vue'
import QuestionStem from '../shared/QuestionStem.vue'
import { stripOption, displayAnswer, readQuestionFields, type QuestionSource } from './questionData'
import QuestionPreview from '../shared/QuestionPreview.vue'
import { useCourseKnowledge } from '../../stores/knowledgeHub'

const props = defineProps<{
  question: QuestionSource & { stem: string; analysis?: string; knowledgeNodeIds?: number[]; knowledgeNodeNames?: string[] }
  number?: number
  points?: number
  answers?: boolean
  tags?: boolean
}>()
const { knowledgeNames } = useCourseKnowledge()
const fields = computed(() => readQuestionFields(props.question))
const names = computed(() => props.question.knowledgeNodeNames?.length
  ? props.question.knowledgeNodeNames : knowledgeNames(props.question.knowledgeNodeIds ?? []))
</script>

<template>
  <QuestionPreview v-if="answers || tags || number != null || points != null" :stem="question.stem" :number="number" :points="points"
    :options="['single','multiple'].includes(fields.type) ? fields.options : undefined"
    :answer="answers ? displayAnswer(question) : undefined"
    :analysis="answers ? question.analysis : undefined"
    :analysis-label="['coding','short'].includes(fields.type) ? '评分要点' : '答案解析'"
    :knowledge="tags ? names.join('、') || '待补充' : undefined" />
  <div v-else class="question-read">
    <QuestionStem :stem="question.stem" />
    <div v-if="fields.type === 'single' || fields.type === 'multiple'" class="options">
      <div v-for="(option, i) in fields.options" :key="i"><b>{{ String.fromCharCode(65 + i) }}.</b> {{ stripOption(option, i) }}</div>
    </div>
  </div>
</template>

<style scoped>
.question-read { color: #1b323b; font-size: 15px; min-width: 0; }
.options { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(310px,100%),1fr)); gap: 7px 22px; margin-top:12px; }
.options > div { font: 14px/1.6 Consolas, 'Microsoft Yahei', monospace; white-space:pre-wrap; overflow-wrap:anywhere; color:#39555a; }
.options b { color:#253e40; }
</style>

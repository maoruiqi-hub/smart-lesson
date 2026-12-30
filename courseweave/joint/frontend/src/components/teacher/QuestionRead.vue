<script setup lang="ts">
import { computed } from 'vue'
import { displayAnswer, readQuestionFields, type QuestionSource } from './questionData'
import QuestionPreview from '../shared/QuestionPreview.vue'
import { useCourseKnowledge } from '../../stores/knowledgeHub'

const props = defineProps<{
  question: QuestionSource & { stem: string; analysis?: string; knowledgeNodeIds?: number[]; knowledgeNodeNames?: string[] }
  number?: number
  points?: number
  answers: boolean
  tags?: boolean
}>()
const { knowledgeNames } = useCourseKnowledge()
const fields = computed(() => readQuestionFields(props.question))
const names = computed(() => props.question.knowledgeNodeNames?.length
  ? props.question.knowledgeNodeNames : knowledgeNames(props.question.knowledgeNodeIds ?? []))
</script>

<template>
  <QuestionPreview :stem="question.stem" :number="number" :points="points"
    :options="['single','multiple'].includes(fields.type) ? fields.options : undefined"
    :answer="answers ? displayAnswer(question) : undefined"
    :analysis="answers ? question.analysis : undefined"
    :analysis-label="['coding','short'].includes(fields.type) ? '评分要点' : '答案解析'"
    :knowledge="tags ? names.join('、') || '待补充' : undefined" />
</template>

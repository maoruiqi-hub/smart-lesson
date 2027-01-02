<script setup lang="ts">
import { computed, ref } from 'vue'
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue'
import QuestionRead from './QuestionRead.vue'
import MathText from '../shared/MathText.vue'
import { displayAnswer, writingLines, type QuestionSource } from './questionData'

const props = defineProps<{
  question: QuestionSource & { stem: string; analysis?: string }
  ordinal: number
  showAnalysis?: boolean | 'toggle'
  hideMissingAnswer?: boolean
}>()
const expanded = ref(false)
const answer = computed(() => props.question.answerJson ? displayAnswer(props.question) : '')
const analysisLabel = computed(() => writingLines[props.question.questionType] ? '评分要点' : '解析')
const analysis = computed(() => props.showAnalysis && props.question.analysis?.trim() ? props.question.analysis : '')
</script>

<template>
  <article class="paper-question" :class="{ 'with-meta': $slots.meta }">
    <span class="ordinal">{{ ordinal > 0 ? ordinal + '.' : '' }}</span>
    <div class="question-body">
      <QuestionRead :question="question" />
      <div v-if="writingLines[question.questionType]" class="writing-space" aria-hidden="true">
        <span v-for="line in writingLines[question.questionType]" :key="line" />
      </div>
    </div>
    <div v-if="answer || !hideMissingAnswer || analysis" class="reference">
      <div v-if="answer || !hideMissingAnswer" class="answer" :class="{ coding:question.questionType==='CODING' }">
        <strong>答案</strong>
        <MathText :text="answer || '未提供'" />
      </div>
      <el-button v-if="analysis && showAnalysis === 'toggle'" link type="primary" :aria-expanded="expanded"
        :aria-label="(expanded ? '收起' : '展开') + '第' + ordinal + '题' + analysisLabel" @click="expanded = !expanded">
        {{ analysisLabel }}
        <el-icon class="el-icon--right"><ArrowUp v-if="expanded" /><ArrowDown v-else /></el-icon>
      </el-button>
      <div v-if="analysis && (showAnalysis === true || expanded)" class="analysis">
        <strong v-if="showAnalysis === true">{{ analysisLabel }}</strong>
        <MathText :text="analysis" />
      </div>
    </div>
    <div v-if="$slots.meta" class="question-meta"><slot name="meta" /></div>
    <div v-if="$slots.knowledge" class="question-knowledge"><slot name="knowledge" /></div>
  </article>
</template>

<style scoped>
.paper-question { display:grid; grid-template-columns:auto minmax(0,1fr); gap:18px 10px; font-size:16px; line-height:1.72; color:#202c35; word-break:normal; }
.ordinal { font-weight:600; }
.question-body { min-width:0; }
.writing-space > span { display:block; height:2em; border-bottom:1px solid #d7dce1; }
.paper-question :deep(.question-read) { font-size:inherit; color:inherit; }
.paper-question :deep(.options) { grid-template-columns:minmax(0,1fr); gap:6px; }
.paper-question :deep(.options > div) { font:inherit; color:inherit; }
.reference { grid-column:2; min-width:0; white-space:pre-wrap; overflow-wrap:anywhere; display:flex; align-items:baseline; flex-wrap:wrap; gap:0 18px; }
.answer,.analysis { display:flex; gap:12px; }
.answer { color:#b33232; }
.analysis { width:100%; margin-top:6px; color:#52686d; font-size:15px; }
.reference strong { flex:none; }
.reference .math-text { min-width:0; }
.coding .math-text { font:15px/1.7 Consolas,monospace; tab-size:4; }
.with-meta { grid-template-columns:auto minmax(0,1fr) minmax(240px,30%); gap:14px 10px; }
.question-meta,.question-knowledge { grid-column:3; padding-left:16px; color:#52686d; font-size:14px; overflow-wrap:anywhere; }
.question-meta { grid-row:1; text-align:right; }
.question-knowledge { grid-row:2; display:flex; gap:6px; justify-content:flex-end; align-items:baseline; align-self:end; }
@container (max-width:680px) {
  .with-meta { grid-template-columns:auto minmax(0,1fr); gap:10px 8px; }
  .question-meta,.question-knowledge { grid-column:2; grid-row:auto; padding:0; text-align:left; justify-content:flex-start; }
  .question-meta { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; gap:8px; }
}
</style>

<script setup lang="ts">
import QuestionStem from './QuestionStem.vue'
import MathText from './MathText.vue'
import { stripOption } from './statement'

// 仅展示调用方明确提供的内容，学生预览不传答案和解析。
defineProps<{
  stem: string
  number?: number
  points?: number
  options?: readonly string[]
  response?: string
  responseLabel?: string
  comment?: string
  source?: string
  answer?: string
  analysis?: string
  analysisLabel?: string
  knowledge?: string
  selected?: (option: string) => boolean
  correct?: (option: string) => boolean
}>()
</script>

<template>
  <div class="question-read">
    <div class="stem">
      <strong v-if="number">{{ number }}.</strong>
      <QuestionStem :stem="stem" />
      <small v-if="points != null">{{ points }} 分</small>
    </div>
    <div v-if="options?.length" class="options">
      <div v-for="(option,i) in options" :key="i" class="option">
        <b>{{ String.fromCharCode(65+i) }}</b>
        <MathText :text="stripOption(option,i)" />
        <div v-if="selected?.(option) || correct?.(option)" class="marks">
          <em v-if="selected?.(option)">学生选择</em>
          <em v-if="correct?.(option)" class="right">正确答案</em>
        </div>
      </div>
    </div>
    <dl v-if="response != null || comment || answer != null || analysis || knowledge || source" :class="{ reference:answer != null }">
      <template v-if="response != null"><dt>{{ responseLabel || '学生作答' }}</dt><dd class="question-response">{{ response || '未作答' }}</dd></template>
      <template v-if="answer != null"><dt>参考答案</dt><dd class="answer"><MathText :text="answer || '未提供'" /></dd></template>
      <template v-if="analysis"><dt>{{ analysisLabel || '答案解析' }}</dt><dd><MathText :text="analysis" /></dd></template>
      <template v-if="comment"><dt>教师评语</dt><dd><QuestionStem :stem="comment" /></dd></template>
      <template v-if="source"><dt>题目来源</dt><dd>{{ source }}</dd></template>
      <template v-if="knowledge"><dt>知识点</dt><dd>{{ knowledge }}</dd></template>
    </dl>
  </div>
</template>

<style scoped>
.question-read { min-width:0; font-size:14px; color:#213a45; line-height:1.65; overflow-wrap:anywhere; container-type:inline-size }
.stem { display:flex; gap:8px; align-items:flex-start }
.stem .question-stem { flex:1 }
small { flex:none; margin-top:2px; font-size:13px; color:#627383; font-variant-numeric:tabular-nums }
.options { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(161px,100%),1fr)); gap:6px; margin-top:10px }
.option { display:grid; grid-template-columns:auto minmax(0,1fr); gap:4px 10px; padding:7px 10px; border-radius:8px; background:#f6f8fa; white-space:pre-wrap }
.option b { color:#59707b; font-weight:600 }
.marks { grid-column:2; display:flex; flex-wrap:wrap; gap:4px 10px }
.marks em { font-size:12px; font-style:normal; font-weight:600; color:#44586f }
.marks .right, .answer { color:#087564 }
.option:has(.marks) { background:#fff5e7 }
.option:has(.right) { background:#e8f6f1 }
dl { display:grid; grid-template-columns:max-content minmax(0,1fr); gap:6px 16px; font-size:13px; margin:14px 0 0; padding-top:12px; border-top:1px solid #e9eef2 }
dt { color:#637388 }
dd { margin:0; white-space:pre-wrap }
.answer { font-weight:600 }
.question-response { font-family:Consolas, monospace; tab-size:4 }
@container (min-width:850px) { .options { grid-template-columns:repeat(auto-fit,minmax(205px,1fr)) } }
@container (max-width:470px) { .options { grid-template-columns:1fr } dl { column-gap:10px } }
</style>

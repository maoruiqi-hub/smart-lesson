<script setup lang="ts">
import { computed } from 'vue'
import type { MasteryBankQuestion, MasteryQuestion } from '../../api/mastery'
import { taskTitle } from '../../utils/taskTitle'
import QuestionContent from '../teacher/QuestionContent.vue'
import QuestionMeta from '../teacher/QuestionMeta.vue'
import { displayType, typeName } from '../teacher/questionData'
import { percentage } from './mastery'

const props = defineProps<{ items: (MasteryQuestion | MasteryBankQuestion)[] }>()
const questions = computed(() => props.items.map(item => {
  const exam = 'taskId' in item ? item : undefined
  const id = 'questionId' in item ? item.questionId : item.id
  const question = {
    ...item,
    questionType: item.questionType || '',
    stem: 'stem' in item ? item.stem : item.name,
  }
  return {
    key: exam ? exam.taskId + '-' + id : String(id), id, question,
    title: exam && taskTitle(exam.task), stats: exam?.stats,
    type: question.questionType && typeName(displayType(question)),
  }
}))
</script>

<template>
  <ol class="mastery-questions">
    <li v-for="({key,id,question:q,title,stats,type},i) in questions" :key="key">
      <header v-if="stats">
        <strong>{{ title }}</strong>
        <div class="rate">
          得分率
          <el-progress v-if="stats.rate != null" :percentage="stats.rate" :show-text="false" :stroke-width="6"
            :color="stats.rate < 60 ? '#d4884c' : '#258579'" aria-label="得分率" />
          <b>{{ percentage(stats.rate) }}</b>
        </div>
      </header>
      <QuestionContent :question="q" :ordinal="i+1" :data-question-id="id" show-analysis="toggle" hide-missing-answer>
        <template #meta>
          <QuestionMeta :question="q" :score="q.questionScore" :score-title="stats ? '题目分值' : '建议分'" hide-chapter>
            <span class="number">#{{ id }}</span>
            <span v-if="type">{{ type }}</span>
          </QuestionMeta>
        </template>
      </QuestionContent>
      <footer v-if="stats">
        <span>作答 {{ stats.valid }} 人</span>
        <span>低于 60%　{{ stats.weakCount }} 人</span>
        <span>总得分 {{ stats.score }} / {{ stats.full }}</span>
      </footer>
    </li>
  </ol>
</template>

<style scoped>
.mastery-questions { list-style:none; padding:0; margin:0; container-type:inline-size; }
li { padding:20px 0; }
li + li { border-top:1px solid var(--el-border-color-light); }
header,footer,.rate { display:flex; align-items:center; gap:8px 16px; flex-wrap:wrap; color:#52686d; }
header { justify-content:space-between; margin-bottom:14px; }
header strong { color:#23464c; font-size:16px; }
.number { color:#637780; }
.rate { flex-wrap:nowrap; gap:8px; }
.rate b { color:#223f48; }
.el-progress { width:90px; }
footer { margin:14px 0 0 24px; }
@container (max-width:680px) {
  .mastery-questions :deep(.question-meta) { grid-area:1 / 1 / auto / -1; }
  .mastery-questions :deep(.paper-question) { font-size:15px; }
  footer { margin-left:0; }
}
@container (max-width:460px) {
  .rate { width:100%; }
  .el-progress { flex:1; }
}
</style>

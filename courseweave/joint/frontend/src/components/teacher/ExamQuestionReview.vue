<script setup lang="ts">
import { computed } from 'vue'
import ExamScoreAdvice from './ExamScoreAdvice.vue'
import MathText from '../shared/MathText.vue'
import QuestionStem from '../shared/QuestionStem.vue'
import { backendTypes, typeName, writingLines } from './questionData'
import { isObjectiveQuestion, reviewAnswer, type ExamQuestion } from './examReview'

const props = defineProps<{
  question: ExamQuestion
  ordinal: number
  editable: boolean
  saving: boolean
  busy: boolean
}>()
const emit = defineEmits<{
  score: [value: string]
  comment: [value: string]
  adoptScore: []
  adoptComment: []
}>()
const objective = computed(() => isObjectiveQuestion(props.question.type))
</script>

<template>
  <section class="exam-question" :data-question-id="question.id" :aria-label="'第 ' + ordinal + ' 题'">
    <header class="exam-question-head">
      <span>{{ typeName(backendTypes[question.type]) }}</span>
      <template v-if="objective">
        <el-tag v-if="question.objectiveResult" :type="question.objectiveResult === 'correct' ? 'success' : 'danger'" disable-transitions>
          {{ question.objectiveResult === 'correct' ? '回答正确' : '回答错误' }}
        </el-tag>
        <strong>{{ question.score ?? '—' }} / {{ question.maxScore }} 分</strong>
      </template>
      <strong v-else>{{ question.maxScore }} 分</strong>
    </header>
    <div class="exam-stem">
      <b>{{ ordinal }}.</b>
      <QuestionStem :stem="question.stem" />
    </div>
    <div v-if="question.options.length" class="exam-options">
      <div v-for="(option, index) in question.options" :key="index" class="option">
        <b>{{ String.fromCharCode(65 + index) }}.</b> <MathText :text="option" />
      </div>
    </div>

    <div class="exam-answer-review" :class="{ coding: question.type === 'coding' }">
      <div v-if="objective" class="student-answer">
        <strong>学生答案</strong>
        <MathText :text="reviewAnswer(question.type, question.studentAnswer, '未作答')" />
      </div>
      <div v-else class="student-answer writing-space" role="group" aria-label="学生答案"
        :style="{ '--lines': writingLines[backendTypes[question.type]] }">
        <span v-if="!question.studentAnswer.trim()" class="unanswered">未作答</span>
        <code v-else-if="question.type === 'coding'">{{ question.studentAnswer }}</code>
        <MathText v-else :text="question.studentAnswer" />
      </div>
      <div class="reference-answer">
        <strong>参考答案</strong>
        <code v-if="question.type === 'coding'">{{ question.referenceAnswer || '未提供' }}</code>
        <MathText v-else :text="reviewAnswer(question.type, question.referenceAnswer, '未提供')" />
      </div>
      <div v-if="question.analysis" class="analysis">
        <strong>{{ objective ? '解析' : '评分要点' }}</strong>
        <MathText :text="question.analysis" />
      </div>
    </div>

    <template v-if="!objective">
      <ExamScoreAdvice v-if="question.advice" :advice="question.advice" :max-score="question.maxScore"
        :comment="question.comment" :editable="editable" :busy="saving || busy"
        @adopt-score="emit('adoptScore')" @adopt-comment="emit('adoptComment')" />
      <div v-if="editable || question.comment" class="teacher-comment">
        <el-input v-if="editable" type="textarea" :model-value="question.comment" :autosize="{ minRows: 2, maxRows: 6 }"
          :maxlength="1000" :disabled="saving" placeholder="给学生的评语（选填）" :aria-label="'第 ' + ordinal + ' 题教师评语'"
          @input="emit('comment', $event)" />
        <template v-else><strong>教师评语</strong><span>{{ question.comment }}</span></template>
      </div>
      <div class="question-score-editor" :class="{ readonly: !editable }">
        <strong>教师评分</strong>
        <el-tag v-if="question.gradingSource === 'ai'" type="info" disable-transitions>已采用 AI 建议分</el-tag>
        <el-input class="plain-score-input" :model-value="question.score === undefined ? '' : String(question.score)"
          :aria-label="'第 ' + ordinal + ' 题教师评分'" inputmode="decimal" maxlength="7" :disabled="!editable || saving"
          placeholder="待评分" @input="emit('score', String($event))" />
        <span>/ {{ question.maxScore }} 分</span>
      </div>
    </template>
  </section>
</template>

<style scoped>
.exam-question {
  container-type: inline-size;
  padding: 18px 0;
  border-top: 1px solid #dfe8e8;
  color: #202c35;
  font-size: 15px;
  line-height: 1.7;
  overflow-wrap: anywhere;
}
.exam-question:last-child { padding-bottom: 0; }
.exam-question-head { float: right; display:flex; flex-wrap:wrap; align-items:center; gap:6px 12px; margin:0 0 8px 16px; color:#52686d; font-size:14px; }
.exam-question-head strong { color:#20363e; }
.exam-stem, .option { display:grid; grid-template-columns:max-content minmax(0,1fr); gap:9px; font-size:16px; }
.exam-options { display:grid; clear:both; gap:4px; margin:10px 0 0 24px; }
.option { white-space:pre-wrap; }
.option b { font-weight:600; }
.exam-answer-review { display:grid; gap:6px; clear:both; margin:14px 0 0 24px; }
.exam-answer-review > div, .teacher-comment {
  display:flex; align-items:baseline; gap:12px; white-space:pre-wrap;
}
.exam-question strong { flex:none; }
.math-text { min-width:0; }
.student-answer { color:#105e55; }
.reference-answer { color:#b33232; }
.analysis { color:#50636b; }
.coding code { min-width:0; font:15px/1.7 Consolas,monospace; tab-size:4; }
.exam-answer-review > .writing-space {
  --line-height: 2em;
  display:block;
  min-width:0;
  min-height:calc(var(--lines) * var(--line-height));
  margin-bottom:8px;
  font-size:16px;
  line-height:var(--line-height);
  background:linear-gradient(transparent calc(100% - 1px), #d7dce1 0) 0 0 / 100% var(--line-height);
}
.student-answer.writing-space > * { display:block; position:relative; top:3px; line-height:inherit; }
.writing-space .unanswered { color:#677980; }
.ai-grading-reason { margin:16px 0 0 24px; }
.teacher-comment { margin:14px 0 0 24px; }
.question-score-editor { display:flex; flex-wrap:wrap; align-items:center; justify-content:flex-end; gap:6px 10px; margin-top:12px; }
.plain-score-input { width:84px; }
.plain-score-input :deep(input) { text-align:center; font-variant-numeric:tabular-nums; }
.readonly { gap:6px; }
.readonly .plain-score-input { width:4.5em; --el-disabled-bg-color:transparent; --el-disabled-text-color:#20363e; }
.readonly :deep(.el-input__wrapper) { box-shadow:none; padding:0; }
.readonly :deep(input) { font-weight:600; font-size:15px; text-align:right; }
@supports (field-sizing:content) {
  .readonly .plain-score-input { width:auto; }
  .readonly :deep(input) { field-sizing:content; width:auto; }
}
@container (max-width:560px) {
  .exam-question-head { float:none; margin:0 0 8px; }
  .exam-question-head > span:first-child { margin-right:auto; }
  .exam-answer-review, .ai-grading-reason, .teacher-comment { margin-left:0; }
}
</style>

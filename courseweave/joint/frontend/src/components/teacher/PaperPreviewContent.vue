<script setup lang="ts">
import { computed } from 'vue'
import { CollectionTag } from '@element-plus/icons-vue'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import QuestionContent from './QuestionContent.vue'
import QuestionMeta from './QuestionMeta.vue'
import QuestionRead from './QuestionRead.vue'
import PaperKnowledgeCoverage from './PaperKnowledgeCoverage.vue'
import { typeName } from './questionData'
import { groups, sumScore, type PaperRow } from './paperEditor'

const props = defineProps<{
  rows: PaperRow[]
  title: string
  minutes: number
  instructions?: string
  paperId?: number
  answers: boolean
  changedIds?: number[]
}>()
const sections = computed(() => groups(props.rows))
const { knowledgeNames } = useCourseKnowledge()
function topics(row: PaperRow) {
  const names = row.knowledgeNodeNames?.length ? row.knowledgeNodeNames : knowledgeNames(row.knowledgeNodeIds ?? [])
  return names.join('、') || '待补充知识点'
}
</script>

<template>
    <article class="paper-preview" :class="{ 'teacher-preview': answers }">
      <h2>{{ title }}</h2>
      <div class="subhead">共 {{ rows.length }} 题　总分 {{ sumScore(rows) }} 分　考试时长 {{ minutes }} 分钟</div>
      <p v-if="instructions">{{ instructions }}</p>
      <PaperKnowledgeCoverage v-if="paperId && answers" :paper-id="paperId" />
      <section v-for="group in sections" :key="group.start">
        <h3>{{ typeName(group.type) }} <small>共 {{ group.rows.length }} 题，{{ sumScore(group.rows) }} 分</small></h3>
        <template v-for="(row, index) in group.rows" :key="row.id">
          <QuestionContent v-if="answers" class="printed-question" :data-question-id="row.id" :class="{ changed: changedIds?.includes(row.id) }"
            :question="row" :ordinal="index + group.start + 1" show-analysis>
            <template #meta>
              <QuestionMeta :question="row" :score="row.questionScore" />
            </template>
            <template #knowledge>
              <el-icon title="知识点" aria-label="知识点"><CollectionTag /></el-icon>
              <span>{{ topics(row) }}</span>
            </template>
          </QuestionContent>
          <div v-else class="printed-question student-question" :data-question-id="row.id" :class="{ changed: changedIds?.includes(row.id) }">
            <b>{{ index + group.start + 1 }}.</b>
            <QuestionRead :question="row" />
            <span>{{ row.questionScore }} 分</span>
          </div>
        </template>
      </section>
    </article>
</template>

<style scoped>
.paper-preview { container-type:inline-size; color:#223e45; padding:8px clamp(0px, 4vw - 16px, 28px) 12px; }
.paper-preview h2 { text-align:center; font-size:23px; letter-spacing:1px; margin:8px 0 14px; overflow-wrap:anywhere; }
.paper-preview p { line-height:1.7; white-space:pre-wrap; overflow-wrap:anywhere; }
.subhead { text-align:center; color:#62777b; padding-bottom:18px; border-bottom:1px solid #dae4e3; }
h3 { margin: 24px 0 10px; }
h3 small { color:#62777b; margin-left:8px; font-weight:400; font-size:14px; }
.student-question { display:grid; grid-template-columns:28px minmax(0,1fr) auto; padding:12px 0; gap:6px; line-height:1.75; align-items:start; }
.student-question > span { color:#526870; font-size:14px; }
.teacher-preview h3 { margin:18px 0 0; }
.teacher-preview .printed-question { padding:16px 0; }
.printed-question.changed { background:var(--el-color-primary-light-9); box-shadow:inset 3px 0 var(--el-color-primary); padding-inline:12px; }
.teacher-preview .printed-question + .printed-question,
.teacher-preview section + section:not(.coverage) { border-top:1px solid #e1eae9; }
</style>

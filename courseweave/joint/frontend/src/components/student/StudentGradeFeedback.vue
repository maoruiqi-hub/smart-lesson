<script setup lang="ts">
import { computed, ref } from 'vue'
import { Clock } from '@element-plus/icons-vue'
import { answerText, gradeText, labelFor, markedQuestions } from '../../utils/studentScores'
import { taskTitle } from '../../utils/taskTitle'
import type { GradeRecord } from '../../api/gradebook'
import QuestionStem from '../shared/QuestionStem.vue'
import PublishedReview from './PublishedReview.vue'
import { dateTime } from '../grades/gradeLabels'

const props = defineProps<{ detail: GradeRecord; classId?: number }>()
const wrong = ref(false)
const questions = computed(() => markedQuestions(props.detail.questions ?? [], wrong.value))
const marks = ref<HTMLElement[]>([])
const times = computed(() => [
  { name: '提交', value: props.detail.submittedAt }, { name: '批改', value: props.detail.gradedAt },
  { name: '发布', value: props.detail.publishedAt }, { name: '更正', value: props.detail.correctedAt },
].filter(t => t.value))
function jump(number: number) {
  const target = marks.value.find(el => el.dataset.question === String(number))
  target?.focus({ preventScroll: true })
  target?.scrollIntoView({ block: 'start' })
}
</script>

<template>
  <div class="feedback">
    <header>
      <h2>{{ taskTitle(detail.taskTitle) }}</h2>
      <strong class="score">{{ gradeText(detail.score) }} <span>/ {{ detail.totalScore }}</span></strong>
    </header>
    <div class="meta">
      <el-tag effect="light" :type="detail.status === 'CORRECTED' ? 'warning' : 'primary'">{{ labelFor(detail.status) }}</el-tag>
      <span v-if="detail.correctedAt">{{ dateTime(detail.correctedAt) }} 更正</span>
      <el-popover v-if="times.length" trigger="click" :width="240">
        <template #reference><el-button link type="primary" :icon="Clock">时间记录</el-button></template>
        <div v-for="t in times" :key="t.name" class="timestamp">{{ t.name }} <span>{{ dateTime(t.value) }}</span></div>
      </el-popover>
    </div>
    <div v-if="detail.knowledgeNodeNames?.length" class="topics">
      <span>知识点</span>{{ detail.knowledgeNodeNames.join('、') }}
    </div>
    <section v-if="detail.comment?.trim()" class="comment">
      <h3>教师评语</h3>
      <QuestionStem :stem="detail.comment" />
    </section>
    <template v-if="detail.questions?.length">
      <header class="questions-title">
        <h3>逐题反馈（{{ questions.length }} 题）</h3>
        <el-checkbox v-model="wrong">仅看失分题</el-checkbox>
      </header>
      <el-empty v-if="!questions.length" :image-size="70" description="没有失分题" />
      <el-scrollbar v-else-if="questions.some(q => q.score != null && q.maxScore > 0)" always>
        <div class="scores" role="group" aria-label="按题号查看得分">
          <button v-for="q in questions" :key="q.questionId" type="button"
            :aria-label="'查看第 ' + q.number + ' 题，得分 ' + gradeText(q.score) + '，满分 ' + q.maxScore"
            :class="{ lost: q.score != null && q.score < q.maxScore }" @click="jump(q.number)">
            <strong>{{ gradeText(q.score) }}/{{ q.maxScore }}</strong>
            <span class="track">
              <span v-if="q.score != null && q.maxScore > 0" :style="{ height: Math.min(100, q.score / q.maxScore * 100) + '%' }" />
            </span>
            第{{ q.number }}题
          </button>
        </div>
      </el-scrollbar>
    </template>
    <el-button v-if="detail.taskType === 'HOMEWORK'" link type="primary"
      @click="$router.push('/student/tasks/' + detail.taskId)">查看作业与附件</el-button>
    <PublishedReview v-if="detail.taskType === 'HOMEWORK' || detail.taskType === 'EXAM'" :tid="detail.taskId" :cid="classId" />
    <section v-if="!detail.questions?.length && detail.text">
      <h3>提交内容</h3><QuestionStem :stem="detail.text" />
    </section>
    <section v-for="q in questions" :key="q.questionId" ref="marks" class="mark" tabindex="-1" :data-question="q.number">
      <header>
        <h3>第 {{ q.number }} 题 <span v-if="q.knowledgeNodeNames?.length">{{ q.knowledgeNodeNames.join('、') }}</span></h3>
        <strong :class="{ lost: q.score != null && q.score < q.maxScore }">{{ gradeText(q.score) }} / {{ q.maxScore }}</strong>
      </header>
      <QuestionStem :stem="q.stem" />
      <div v-for="(v,i) in q.options" :key="i" class="choice">{{ String.fromCharCode(65+i) }}. {{ v.replace(/^[A-F][.、．]\s*/, '') }}</div>
      <div class="answer"><strong>我的作答</strong><pre>{{ answerText(q) }}</pre></div>
      <template v-if="q.comment?.trim()"><strong>教师评语</strong><QuestionStem :stem="q.comment" /></template>
    </section>
  </div>
</template>

<style scoped>
.feedback { color: #25344b; font-size: 15px; line-height: 1.75; overflow-wrap: anywhere; font-variant-numeric: tabular-nums }
header, .meta, .timestamp { display: flex; align-items: center; gap: 10px; flex-wrap: wrap }
header, .timestamp { justify-content: space-between }
.timestamp { line-height: 2 }
h2, h3 { margin: 0 }
h2 { font-size: 19px; flex: 1 1 180px }
h3 { font-size: 17px }
.score { color: #315fda; font-size: 25px; white-space: nowrap }
.score span, h3 span { font-size: 15px; font-weight: 400; color: #53617a }
.meta, .topics { margin-top: 10px; font-size: 14px }
.topics span { margin-right: 12px; color: #52617a }
.comment, .answer { padding: 13px 16px; background: #f2f6ff; border-radius: 10px }
.comment, .questions-title, .published + section { margin-top: 20px }
.comment h3 { margin-bottom: 5px }
.scores { display: flex; gap: 5px; min-width: max-content; padding: 6px 0 12px }
.scores button {
  flex: 1 0 auto; min-width: 58px; max-width: 100px; background: none; border: 0; border-radius: 8px;
  padding: 6px; line-height: 1.4; font-family: inherit; font-size: 14px; color: #43526a;
  display: grid; justify-items: center; gap: 7px; cursor: pointer;
}
.scores button:hover, .scores button:focus-visible { background: #f3f6fd; outline-offset: -2px }
.track { width: 26px; height: 68px; display: flex; align-items: end; border-radius: 5px; background: #edf1f7 }
.track span { width: 100%; min-height: 3px; background: #436ff2; border-radius: 5px }
.scores strong, .mark header strong { color: #315fda }
.lost .track span { background: #df8a3d }
.lost strong, .mark header .lost { color: #a45216 }
.mark { scroll-margin: 12px; margin-top: 14px; padding: 18px 0 4px; border-top: 1px solid #e6eaf1 }
.mark:focus { outline: none }
.mark:focus h3 { color: #315fda }
.mark header { margin-bottom: 10px }
.mark h3 { flex: 1 1 160px }
.choice { padding: 3px 8px; white-space: pre-wrap }
.answer { background: #f5f7fb; margin: 10px 0 }
pre { white-space: pre-wrap; overflow-wrap: anywhere; margin: 4px 0 0 }
</style>

<script setup lang="ts">
import InfoPanel from '../../components/shared/InfoPanel.vue'
import { computed, ref, onBeforeUnmount, onMounted } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { Clock, Flag, ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import QuestionStem from '../../components/shared/QuestionStem.vue'
import { beginExam, storeAnswers, finishExam, type ExamPrompt, type ExamSession, type StudentAnswer } from '../../api/examSessions'
import { getStudentTasks, type StudentTaskSummary } from '../../api/student'
import { answered, blankValues, clockText, examError, restoreAnswers } from '../../utils/examSession'

const taskId = Number(useRoute().params.id)
const router = useRouter()
const task = ref<StudentTaskSummary>()
const session = ref<ExamSession>()
const entries = ref<Record<number, StudentAnswer>>({})
const index = ref(0)
const loading = ref(true)
const saving = ref(false)
const dirty = ref(false)
const submitting = ref(false)
const confirm = ref(false)
const unfinished = ref(false)
const receipt = ref(false)
const remaining = ref(0)
const error = ref('')
const types: Record<string,string> = { SINGLE:'单选题', MULTIPLE:'多选题', JUDGE:'判断题', FILL:'填空题', SHORT:'简答题', CODING:'编程题' }
const labels = { TODO:'准备考试', UPCOMING:'考试未开始', IN_PROGRESS:'正在作答', OVERDUE:'考试已截止', SUBMITTED:'已提交', GRADED:'成绩已发布' }
const active = computed(() => session.value?.status === 'IN_PROGRESS')
const questions = computed(() => session.value?.questions || [])
const current = computed(() => questions.value[index.value])
const row = computed(() => current.value && entries.value[current.value.id])
const isDone = (q: ExamPrompt) => answered(q, entries.value[q.id]?.answer || '')
const done = computed(() => questions.value.filter(isDone).length)
const locked = computed(() => submitting.value || remaining.value <= 0)
const choices = computed(() => {
  if (!current.value) return []
  if (current.value.questionType === 'JUDGE') return ['对', '错'].map(label => ({label, value:label}))
  let options: string[] = []
  try { options = JSON.parse(current.value.optionsJson) } catch { return [] }
  return options.map((text,i) => {
    const label = String.fromCharCode(65+i)
    return { label, value: label, text:text.replace(new RegExp('^' + label + '[.、．)）]\\s*'), '') }
  })
})
const dateText = (v?: string) => v?.replace('T',' ').slice(0,16) || '—'
let end = 0
let stamp = 0
let timer = 0
let retry = 0
let debounce = 0
let pending = Promise.resolve()
let timeoutSent = false

async function readTask() {
  loading.value = true
  error.value = ''
  try {
    task.value = (await getStudentTasks()).data.find(t => t.id === taskId && t.taskType === 'EXAM')
    if (!task.value) throw new Error('未找到该考试，请返回任务列表。')
    if (task.value.studentStatus === 'IN_PROGRESS') await start()
  } catch (e) { error.value = examError(e, '考试信息加载失败。') }
  finally { loading.value = false }
}

function sync(data: ExamSession) {
  session.value = data
  end = performance.now() + data.remainingSeconds * 1000
  remaining.value = data.remainingSeconds
  if (data.status !== 'IN_PROGRESS') {
    receipt.value = true
    confirm.value = false
    dirty.value = false
    entries.value = {}
  }
}

async function start() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await beginExam(taskId)
    entries.value = restoreAnswers(data.questions.map(q => q.id), data.answers)
    sync(data)
  } catch (e) { error.value = examError(e,'暂时无法进入考试。') }
  finally { loading.value = false }
}

// Serialize writes, including manual and timeout submission, against one server revision.
// Acknowledgments may change the clock, never the student's newer edits.
function persist(final = false) {
  if (!active.value || submitting.value || (!final && !dirty.value)) return pending
  window.clearTimeout(debounce)
  if (final) submitting.value = true
  pending = pending.then(async () => {
    const view = session.value
    if (!active.value || !view || (!final && !dirty.value)) return
    const version = stamp
    const payload = { attemptId:view.attemptId, revision:view.revision, answers:Object.values(entries.value).map(r => ({ ...r })) }
    saving.value = true
    try {
      const data = (await (final ? finishExam : storeAnswers)(taskId, payload)).data
      sync(data)
      if (version === stamp) dirty.value = false
      error.value = ''
    } catch (e) {
      error.value = examError(e,final ? '交卷未确认，请重试。' : '暂存未确认，网络恢复后将自动重试。')
      if (final) confirm.value = false
    } finally {
      saving.value = false
      if (final) submitting.value = false
    }
  })
  return pending
}
function change(answer?: string) {
  if (!row.value || locked.value) return
  if (answer === undefined) row.value.marked = !row.value.marked
  else row.value.answer = answer
  stamp++
  dirty.value = true
  window.clearTimeout(debounce)
  debounce = window.setTimeout(() => void persist(), 600)
}
function choose(value: string) {
  if (current.value?.questionType !== 'MULTIPLE') return change(value)
  const selected = new Set(row.value?.answer.split(''))
  if (!selected.delete(value)) selected.add(value)
  change([...selected].sort().join(''))
}
function fill(i: number, value: string) {
  const values = blankValues(row.value?.answer || '', current.value?.blankCount || 1)
  values[i] = value
  change(JSON.stringify(values))
}
function jump(i: number) {
  if (!questions.value[i]) return
  index.value = i
  void persist()
}
function tick() {
  if (!active.value) return
  remaining.value = Math.max(0, Math.ceil((end-performance.now())/1000))
  if (remaining.value === 0 && !timeoutSent) {
    timeoutSent = true
    confirm.value = false
    void persist(true)
  }
}
function unload(e: BeforeUnloadEvent) {
  if (dirty.value || submitting.value) {
    e.preventDefault()
    e.returnValue = true
  }
}
function hide() {
  if (document.hidden) void persist()
  else tick()
}
onBeforeRouteUpdate(() => false)
onBeforeRouteLeave(async () => {
  await persist()
  return !dirty.value || window.confirm('仍有未保存的答案。离开后计时继续，确认离开吗？')
})
onMounted(() => {
  window.addEventListener('beforeunload', unload)
  document.addEventListener('visibilitychange',hide)
  timer = window.setInterval(tick, 500)
  retry = window.setInterval(() => { if (!saving.value) void persist() }, 10000)
  void readTask()
})
onBeforeUnmount(() => {
  window.removeEventListener('beforeunload',unload)
  document.removeEventListener('visibilitychange',hide)
  ;[timer, retry, debounce].forEach(id => window.clearTimeout(id))
})
</script>

<template>
  <section v-if="!active || !session" class="entry" v-loading="loading">
    <template v-if="task">
      <div class="entry-line">{{ task.className }} · {{ receipt ? '已提交' : labels[task.studentStatus] }}</div>
      <h1>{{ task.taskTitle }}</h1>
      <p>{{ dateText(task.startAt) }} 至 {{ dateText(task.deadlineAt) }}（北京时间）</p>
      <p><span v-if="task.durationMinutes">限时 {{ task.durationMinutes }} 分钟 · </span><span v-if="task.questionCount">{{ task.questionCount }} 题 · </span>满分 {{ task.totalScore }} 分</p>
      <p v-if="task.description" class="notes">{{ task.description }}</p>
      <template v-if="receipt || task.studentStatus === 'SUBMITTED'">
        <h2>{{ receipt && !remaining && timeoutSent ? '考试时间已到，已提交保存的答卷' : '答卷已提交' }}</h2>
        <p>成绩发布后可在成绩反馈中查看。</p>
      </template>
      <template v-else-if="task.studentStatus === 'GRADED'">
        <h2>考试成绩 {{ task.score }} 分</h2>
        <p v-if="task.objectiveScore != null">客观题 {{ task.objectiveScore }} 分 · 主观题 {{ task.subjectiveScore ?? '—' }} 分</p>
      </template>
      <p v-else-if="task.studentStatus === 'TODO'">开始后持续计时。离开页面不会暂停，达到个人限时或考试截止时间时，系统自动提交已保存答案。</p>
    </template>
    <p v-if="error" class="failure" role="alert">{{ error }}</p>
    <el-button @click="router.push('/student/tasks')">返回任务列表</el-button>
    <el-button v-if="!receipt && task?.studentStatus === 'TODO'" type="primary" :loading="loading" @click="start">开始考试</el-button>
    <el-button v-else-if="!receipt && (error || task?.studentStatus === 'UPCOMING')" :loading="loading" @click="readTask">刷新状态</el-button>
  </section>
  <Teleport v-else to="body">
    <div class="exam-space">
      <header>
        <div class="top inside">
          <strong>{{ session.title }}</strong>
          <span class="time" :class="{ urgent:remaining < 300 }"><el-icon><Clock /></el-icon> {{ clockText(remaining) }}</span>
          <span class="saved" role="status">{{ saving ? '正在保存…' : dirty ? '等待保存' : '已保存' }}</span>
          <el-button type="primary" size="large" :loading="submitting" @click="remaining ? confirm = true : persist(true)">提交试卷</el-button>
        </div>
        <div v-if="error" role="alert" class="inside failure">{{ error }} <el-button link @click="persist(!remaining)">重试</el-button></div>
      </header>
      <main class="inside layout">
        <article v-if="current && row" :key="current.id">
          <div class="line">
            <strong>第 {{ index + 1 }} 题　{{ types[current.questionType] }} · {{ current.questionScore }} 分</strong>
            <el-button :type="row.marked ? 'warning' : 'default'" plain :icon="Flag" :disabled="locked" @click="change()">{{ row.marked ? '取消标记' : '标记' }}</el-button>
          </div>
          <div class="stem"><QuestionStem :stem="current.stem" /></div>
          <div v-if="choices.length" class="options">
            <label v-for="choice in choices" :key="choice.label" :class="{ selected:row.answer.includes(choice.value) }">
              <input :type="current.questionType === 'MULTIPLE' ? 'checkbox':'radio'" name="option" :checked="row.answer.includes(choice.value)" :disabled="locked" @change="choose(choice.value)">
              <b>{{ choice.label }}</b><span v-if="'text' in choice">{{ choice.text }}</span>
            </label>
          </div>
          <div v-else-if="current.questionType === 'FILL'" class="blanks">
            <label v-for="(blank,i) in blankValues(row.answer,current.blankCount)" :key="i">
              第 {{ i + 1 }} 空
              <el-input :model-value="blank" :disabled="locked" maxlength="2000" placeholder="注意大小写和内部空格" @input="(value:string) => fill(i, value)" />
            </label>
          </div>
          <el-input v-else :model-value="row.answer" :class="{ code:current.questionType === 'CODING' }" :disabled="locked" type="textarea" :rows="11"
            maxlength="30000" show-word-limit :placeholder="current.questionType === 'CODING' ? '请保留 Python 代码缩进，提交后由教师批改' : '在这里填写你的回答'" @input="(value:string) => change(value)" />
          <footer class="line">
            <el-button :disabled="index === 0" :icon="ArrowLeft" @click="jump(index-1)">上一题</el-button>
            <span>{{ index + 1 }} / {{ questions.length }}</span>
            <el-button v-if="index+1 < questions.length" type="primary" @click="jump(index+1)">下一题<el-icon><ArrowRight /></el-icon></el-button>
            <el-button v-else type="primary" :disabled="locked" @click="confirm = true">检查并交卷</el-button>
          </footer>
        </article>
        <aside>
          <div class="line"><strong>答题卡</strong><span>{{ done }} / {{ questions.length }}</span></div>
          <el-progress :percentage="Math.round(done * 100 / questions.length)" :show-text="false" color="var(--el-color-primary)" />
          <div class="line"><span>已答 {{ done }} · 未答 {{ questions.length - done }}</span><el-checkbox v-model="unfinished">只看未答</el-checkbox></div>
          <div class="card">
            <template v-for="(q,i) in questions" :key="q.id">
              <button v-if="!unfinished || !isDone(q)" type="button" :class="{ done:isDone(q), here:index === i, flagged:entries[q.id]?.marked }" :aria-label="'第' + (i+1) + '题' + (entries[q.id]?.marked ? ' 已标记' : '')" @click="jump(i)">{{ i+1 }}</button>
            </template>
          </div>
          <p v-if="unfinished && done === questions.length">所有题目已作答</p>
          <div class="key"><i></i>已答<i></i>未答<i></i>已标记</div>
          <InfoPanel v-if="session.instructions"><template #title>考试说明</template><p class="notes">{{ session.instructions }}</p></InfoPanel>
          <el-button link @click="router.push('/student/tasks')">暂时离开（计时继续）</el-button>
        </aside>
      </main>
    </div>
    <el-dialog v-model="confirm" class="student-submit-quiz" title="确认提交试卷" width="min(420px, 92vw)" append-to-body :close-on-click-modal="false">
      <p>已答 {{ done }} 题，未答 {{ questions.length - done }} 题。</p>
      <p>交卷后不能修改答案，请确认已完成检查。</p>
      <template #footer><el-button :disabled="submitting" @click="confirm = false">继续检查</el-button><el-button type="primary" :loading="submitting" @click="persist(true)">确认交卷</el-button></template>
    </el-dialog>
  </Teleport>
</template>

<style scoped>
/* The timed exam and its confirmation dialog are teleported outside the student layout. */
.exam-space, :global(.student-submit-quiz) {
  --el-color-primary: #3b6cff;
  --el-color-primary-dark-2: #2955d9;
  --el-color-primary-light-3: #547dff;
  --el-color-primary-light-5: #86a5ff;
  --el-color-primary-light-7: #bfceff;
  --el-color-primary-light-8: #dae4ff;
  --el-color-primary-light-9: #eff4ff;
}
.entry, article, aside { background:white; border:1px solid #dfe6ec; border-radius:18px; box-shadow:0 4px 16px rgb(25 40 74 / 4%); padding:28px; overflow-wrap:anywhere; }
.entry { max-width:760px; min-height:180px; margin:5vh auto; line-height:1.8; }
.entry h1 { margin:.4em 0; font-size:24px; }
.entry p { margin:12px 0 20px; color:#526678; }
.entry-line, .entry h2 { color:#2955d9; }
.entry p.failure, .failure, .urgent { color:#b42e1a; }
.failure { padding:8px 0; }
.exam-space { position:fixed; inset:0; z-index:1500; overflow:auto; background:#f4f6f9; color:#1a3045; font-size:14px; }
.inside { width:min(1190px,94vw); margin:auto; }
header { position:sticky; top:0; background:#fff; border-bottom:1px solid #dfe6ec; z-index:1; }
.top,.line,.time,.options label,.key { display:flex; align-items:center; gap:14px; }
.top { padding:16px 0; flex-wrap:wrap; }
.top strong { margin-right:auto; font-size:18px; overflow-wrap:anywhere; }
.time { gap:6px; font-variant-numeric:tabular-nums; font-size:20px; font-weight:600; }
.saved, .line span, .key { color:#556a7d; }
.layout { display:grid; grid-template-columns:minmax(0,1fr) 310px; gap:22px; align-items:start; margin-block:28px; }
.line { justify-content:space-between; }
.line strong { font-size:16px; }
.stem { margin:25px 0; line-height:1.9; font-size:17px; }
.options, .blanks { display:grid; gap:12px; }
.options label { cursor:pointer; border:1px solid #dae2eb; border-radius:10px; padding:16px; }
.options label:hover, .options label.selected { border-color:var(--el-color-primary); background:#f0f4ff; }
.options input { accent-color:var(--el-color-primary); width:16px; height:16px; flex-shrink:0; }
.options span,.notes { white-space:pre-wrap; overflow-wrap:anywhere; }
.blanks :deep(.el-input) { margin-top:6px; }
.code :deep(textarea) { font-family:Consolas,monospace; line-height:1.75; tab-size:4; }
footer { margin-top:32px; padding-top:20px; border-top:1px solid #e3e9ef; }
aside { padding:21px; display:grid; gap:16px; }
.card { display:grid; gap:10px; grid-template-columns:repeat(5, 1fr); }
.card button { position:relative; border:1px solid #cfd9e3; background:#fff; border-radius:7px; color:#354b61; height:38px; cursor:pointer; font:inherit; }
.card button.done, .key i:first-child { background:#ddf4ee; color:#116559; border-color:#99d4c3; }
.card button.here { outline:2px solid var(--el-color-primary); outline-offset:1px; }
.flagged::after { content:''; position:absolute; top:-3px; right:-3px; background:#e89229; width:10px; height:10px; border-radius:50%; }
.key { gap:6px; font-size:13px; }
.key i { width:12px; height:12px; border-radius:3px; border:1px solid #cfd9e3; }
.key i:last-child { border-radius:50%; background:#e89229; border:0; }

@media (max-width:840px) { .layout { grid-template-columns:1fr; margin-top:14px; } .top strong { width:100%; } .top { gap:10px; padding:10px 0; } .time { margin-right:auto; } article { padding:16px; } }
</style>

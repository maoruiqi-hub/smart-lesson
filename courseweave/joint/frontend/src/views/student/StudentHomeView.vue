<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight, Bell, ChatDotRound, CircleCheckFilled, Connection, Document, FolderOpened,
  MagicStick, Memo, Reading, VideoPlay,
} from '@element-plus/icons-vue'
import JoinClassForm from '../../components/student/JoinClassForm.vue'
import { currentClass, studentScope } from '../../stores/studentClass'
import { getContinueLearning, getStudentReport, getStudentReminders, getStudentTasks } from '../../api/student'
import type { ContinueLearning, Reminder, StudentReport, StudentTaskSummary } from '../../api/student'
import { getGrades, type GradeItem } from '../../api/grades'
import { getResources, type CourseResource } from '../../api/resources'
import { useUserStore } from '../../stores/user'

const loading = ref(false)
const failed = ref(false)
const tasks = ref<StudentTaskSummary[]>([])
const latest = ref<GradeItem[]>([])
const report = ref<StudentReport>()
const lesson = ref<ContinueLearning>()
const reminders = ref<Reminder[]>([])
// The reminder feed can contain several identical grade notices for the current class.
const visibleReminders = computed(() => {
  const grouped = new Map<string, Reminder & { count: number }>()
  const rows: (Reminder & { count: number })[] = []
  for (const item of reminders.value) {
    const key = JSON.stringify([item.title, item.link, item.description])
    const existing = grouped.get(key)
    if (existing) {
      existing.count++
      continue
    }
    const row = { ...item, count: 1 }
    rows.push(row)
    if (item.type === 'GRADE') grouped.set(key, row)
  }
  return rows
})
const resources = ref<CourseResource[]>([])
const chapterCount = computed(() => {
  const course = currentClass.value
  if (!course) return null
  try {
    const info = course.courseInfo ?? JSON.parse(course.courseInfoJson)
    return Array.isArray(info?.catalogNodes) ? info.catalogNodes.length : null
  } catch {
    return null
  }
})
const pending = computed(() => tasks.value
  .filter(t => ['TODO','IN_PROGRESS','UPCOMING','OVERDUE'].includes(t.studentStatus))
  .sort((a,b) => Number(a.studentStatus === 'OVERDUE') - Number(b.studentStatus === 'OVERDUE') || Number(b.taskType === 'EXAM') - Number(a.taskType === 'EXAM') || (a.deadlineAt || '9999').localeCompare(b.deadlineAt || '9999')))
const kind: Record<string,string> = { EXAM:'考试', QUIZ:'测验', HOMEWORK:'作业', VIDEO:'视频', READING:'阅读', CHECKIN:'签到' }

function displayTime(value?: string) {
  return value ? value.slice(5, 16).replace('T',' ') : ''
}

async function load() {
  const studentId = useUserStore().state.user?.id
  const classId = studentScope.classId
  if (!studentId || !classId) return
  loading.value = true
  failed.value = false
  const results = await Promise.allSettled([
    getStudentTasks(classId).then(r => { tasks.value = r.data }),
    getContinueLearning(classId).then(r => { lesson.value = r.data }),
    getStudentReport(classId).then(r => { report.value = r.data }),
    getStudentReminders(classId).then(r => { reminders.value = r.data }),
    getResources({ classId, pageSize: 4 }).then(r => { resources.value = r.data.records.slice(0, 4) }),
    getGrades({ classId, studentId }).then(r => { latest.value = r.data.records.slice(0, 4) }),
  ])
  failed.value = results.some(r => r.status === 'rejected')
  loading.value = false
}

onMounted(load)
const resourceLabels: Record<string, string> = {
  VIDEO: '视频', PPT: '课件', DOC: '文档', PDF: 'PDF', IMAGE: '图片', CODE: '代码', LINK: '链接', AUDIO: '音频'
}

const router = useRouter()
const draft = ref('')
const showAllReminders = ref(false)
const hasLesson = computed(() => Boolean(lesson.value?.videoId || lesson.value?.asset))
const taskIcons: Partial<Record<string, typeof Memo>> = { VIDEO: VideoPlay, EXAM: Memo, READING: Reading, HOMEWORK: Document, QUIZ: Memo, CHECKIN: CircleCheckFilled }
const reminderIcons = { GRADE: Memo, TASK_DUE: Bell, RESOURCE: FolderOpened, QA_REPLY: ChatDotRound }
const studyTime = computed(() => {
  const seconds = report.value?.studySeconds
  if (seconds == null || seconds >= 3600) return (report.value?.studyHours ?? 0) + ' 小时'
  if (seconds < 60) return seconds + ' 秒'
  return Math.floor(seconds / 60) + ' 分钟'
})

function openAssistant() {
  router.push({ path: '/student/ai-assistant', state: { studentQuestionDraft: draft.value.trim() } })
}
function deadline(task: StudentTaskSummary) {
  if (task.studentStatus === 'UPCOMING') return displayTime(task.startAt) + ' 开考'
  if (task.studentStatus === 'OVERDUE') return '已逾期'
  if (task.deadlineAt) return displayTime(task.deadlineAt) + ' 截止'
  return ''
}
</script>

<template>
  <section class="dashboard" aria-label="学习首页">
    <el-alert v-if="failed" type="warning" :closable="false">
      部分数据加载失败。<el-button link type="primary" @click="load">重试</el-button>
    </el-alert>
    <el-skeleton v-if="loading" :rows="7" animated />
    <div v-else class="dashboard-wrapper">
      <div class="dashboard-left">
        <div class="grid-row-top">
          <article class="dash-card continue-card">
            <header>
              <h2><el-icon><VideoPlay /></el-icon>{{ hasLesson ? '继续学习' : '我的课程' }}</h2>
              <RouterLink to="/student/courses">课程目录<el-icon><ArrowRight /></el-icon></RouterLink>
            </header>
            <div class="continue-body">
              <div class="video-cover">
                <el-icon><Reading /></el-icon>
                <strong>{{ lesson?.chapterTitle || 'Python 编程与数据分析基础' }}</strong>
                <span>{{ currentClass?.className }}</span>
              </div>
              <div class="course-details">
                <span class="semester">{{ currentClass?.semester }}</span>
                <h3>{{ hasLesson ? (lesson?.lastLearn || '上次学习') : (chapterCount ? '已发布 ' + chapterCount + ' 章' : '课程学习') }}</h3>
                <span v-if="currentClass?.teacherName" class="teacher">{{ currentClass.teacherName }}</span>
                <div class="progress-bar" v-if="hasLesson">
                  <el-progress :percentage="lesson?.progress ?? 0" :show-text="false" color="var(--el-color-primary)" aria-label="视频进度" />
                  <b>{{ lesson?.progress ?? 0 }}%</b>
                </div>
                <RouterLink class="continue-btn" :to="lesson?.link || '/student/courses'">
                  <el-icon><VideoPlay /></el-icon>{{ hasLesson ? '继续学习' : '进入课程' }}
                </RouterLink>
              </div>
            </div>
          </article>
          <form class="dash-card ai-card" @submit.prevent="openAssistant">
            <header><h2><el-icon><MagicStick /></el-icon>AI 学习助理</h2></header>
            <textarea v-model="draft" aria-label="向 AI 助理提问" placeholder="想问什么 Python 问题？" rows="3" />
            <button type="submit"><el-icon><MagicStick /></el-icon>{{ draft.trim() ? '去提问' : '打开 AI 助理' }}</button>
          </form>
        </div>

        <div class="grid-row-middle">
          <article class="dash-card task-center">
            <header>
              <h2><el-icon><Memo /></el-icon>任务中心</h2>
              <RouterLink to="/student/tasks">全部任务<el-icon><ArrowRight /></el-icon></RouterLink>
            </header>
            <div class="task-list">
              <RouterLink v-for="task in pending.slice(0, 5)" :key="task.id" class="task-item"
                :to="'/student/tasks/' + task.id + (task.taskType === 'EXAM' ? '/quiz' : '')">
                <el-icon><component :is="taskIcons[task.taskType] || Memo" /></el-icon>
                <div class="task-info">
                  <h3 :title="task.taskTitle">{{ task.taskTitle }}</h3>
                  <span>{{ kind[task.taskType] || '任务' }}{{ task.studentStatus === 'IN_PROGRESS' ? ' · 继续作答' : '' }}</span>
                </div>
                <span class="deadline" :class="{ overdue: task.studentStatus === 'OVERDUE' }">{{ deadline(task) }}</span>
                <el-icon><ArrowRight /></el-icon>
              </RouterLink>
              <p v-if="!pending.length">暂无待完成任务</p>
            </div>
            <footer v-if="report?.totalTasks">
              <el-icon><CircleCheckFilled /></el-icon>已完成 {{ report.completedTasks }} 项
            </footer>
          </article>
          <article class="dash-card progress-card">
            <header>
              <h2>课程进度概览</h2>
              <RouterLink to="/student/reports">学习报告<el-icon><ArrowRight /></el-icon></RouterLink>
            </header>
            <div v-if="report" class="progress-body">
              <el-progress type="circle" :width="120" :stroke-width="8" :percentage="report.completionRate ?? 0"
                color="var(--el-color-primary)" aria-label="任务完成率">
                <span class="percentage">{{ report.totalTasks ? report.completionRate + '%' : '—' }}</span>任务完成率
              </el-progress>
              <dl>
                <div><dt>学习任务</dt><dd>{{ report.completedTasks }} / {{ report.totalTasks }}</dd></div>
                <div><dt>学习时长</dt><dd>{{ studyTime }}</dd></div>
                <div><dt>平均成绩</dt><dd>{{ report.gradedCount ? report.averageScore + ' 分' : '—' }}</dd></div>
              </dl>
            </div>
            <section class="latest">
              <header>
                <h2>最新成绩</h2>
                <RouterLink to="/student/grades">成绩反馈<el-icon><ArrowRight /></el-icon></RouterLink>
              </header>
              <RouterLink class="grade-row" v-for="g in latest" :key="g.taskId"
                :to="{ path: '/student/grades', query: { taskId: g.taskId } }">
                <span :title="g.taskTitle">{{ g.taskTitle }}</span><b>{{ g.score }} / {{ g.totalScore }}</b>
              </RouterLink>
              <p v-if="!latest.length">暂无已发布成绩</p>
            </section>
          </article>
        </div>

        <article class="dash-card resources">
          <header>
            <h2>教学资源</h2>
            <RouterLink to="/student/resources">全部资源<el-icon><ArrowRight /></el-icon></RouterLink>
          </header>
          <div class="resource-list">
            <RouterLink v-for="r in resources" :key="r.id" to="/student/resources">
              <el-icon><VideoPlay v-if="r.resourceType === 'VIDEO'" /><Document v-else /></el-icon>
              <span :title="r.resourceTitle">{{ r.resourceTitle }}</span>
              <span>{{ resourceLabels[r.resourceType] || '资料' }}</span>
            </RouterLink>
            <p v-if="!resources.length">暂无资源</p>
          </div>
        </article>
      </div>

      <aside class="dashboard-right">
        <section class="dash-card join-class">
          <header><h2><el-icon><Connection /></el-icon>加入教学班</h2></header>
          <JoinClassForm />
        </section>
        <section class="dash-card reminders">
          <header>
            <h2>学习提醒</h2>
            <button v-if="visibleReminders.length > 5" type="button" :aria-expanded="showAllReminders" @click="showAllReminders = !showAllReminders">
              {{ showAllReminders ? '收起' : '查看全部' }}<el-icon><ArrowRight /></el-icon>
            </button>
          </header>
          <RouterLink v-for="(item, i) in showAllReminders ? visibleReminders : visibleReminders.slice(0, 5)"
            :key="i" class="timeline-item" :class="item.type" :to="item.link">
            <el-icon><component :is="reminderIcons[item.type] || Bell" /></el-icon>
            <div>
              <h3>{{ item.title }}{{ item.count > 1 ? '（' + item.count + ' 项）' : '' }}</h3>
              <p v-if="item.type !== 'GRADE' && item.description && item.description !== item.title">{{ item.description }}</p>
              <time>{{ displayTime(item.time) }}</time>
            </div>
          </RouterLink>
          <p v-if="!visibleReminders.length">暂无提醒</p>
        </section>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.dashboard {
  width: 100%;
  max-width: 1400px;
  margin: 0 auto;
  color: var(--text-main);
  font-size: 14px;
  --gap: 20px;
  --muted: #61728b;
  --line: #e6ebf4;
}
.dashboard-wrapper { display: grid; grid-template-columns: minmax(0, 1fr) 320px; gap: var(--gap) }
.dashboard-left, .dashboard-right { display: flex; flex-direction: column; gap: var(--gap); min-width: 0 }
.grid-row-top, .grid-row-middle, .resource-list { display: grid; gap: var(--gap) }
.grid-row-top { grid-template-columns: minmax(0, 1.8fr) minmax(220px, 1fr) }
.grid-row-middle, .resource-list { grid-template-columns: repeat(2, minmax(0, 1fr)) }
.dash-card {
  min-width: 0;
  padding: 20px;
  border: 1px solid #f0f2f7;
  border-radius: var(--border-radius-lg);
  background: white;
  box-shadow: var(--card-shadow);
}
h2, h3, p, dl, dd { margin: 0 }
a { color: inherit; text-decoration: none }
a:hover { color: var(--primary-hover) }
p, time { color: var(--muted); line-height: 1.65 }
h2, header, header > a, header button, .progress-bar, footer, .continue-btn, .ai-card button {
  display: flex;
  align-items: center;
  gap: 8px;
}
header { justify-content: space-between; margin-bottom: 16px }
h2 { font-size: 16px; font-weight: 600; line-height: 1.45 }
h3 { font-size: 14px; line-height: 1.5; font-weight: 600 }
header > a, header button {
  padding: 0;
  gap: 2px;
  color: var(--muted);
  font-size: 13px;
  border: 0;
  background: none;
  white-space: nowrap;
}
header button:hover { color: var(--primary-hover) }
.continue-body { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px }
.video-cover {
  display: flex;
  flex-direction: column;
  padding: 16px;
  min-height: 156px;
  border-radius: 12px;
  color: white;
  background: linear-gradient(135deg, #1e1b4b, #312e81 78%, #473181);
  overflow-wrap: anywhere;
}
.video-cover .el-icon {
  margin: 0 0 auto auto;
  height: 44px;
  width: 44px;
  font-size: 22px;
  color: #e1e4ff;
  border-radius: 12px;
  background: rgb(255 255 255 / 12%);
}
.video-cover strong { font-size: 18px; margin: 8px 0 4px }
.video-cover span { color: #e1e6ff; font-size: 13px }
.course-details { display: flex; flex-direction: column; align-items: flex-start; gap: 6px; overflow-wrap: anywhere }
.semester { background: #f1f5f9; border-radius: 6px; padding: 4px 8px; color: #475569; font-size: 13px }
.course-details h3 { font-size: 17px; line-height: 1.35 }
.teacher { color: var(--muted); font-size: 13px; margin-bottom: auto }
.progress-bar { width: 100%; font-size: 13px; color: var(--text-regular) }
.progress-bar .el-progress { flex: 1 }
.continue-btn, .ai-card button {
  justify-content: center;
  min-height: 36px;
  margin-top: 6px;
  border: 0;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
  color: white;
  background: var(--primary-color);
}
.continue-btn { width: min(132px, 100%) }
.continue-btn:hover { color: white; background: var(--primary-hover) }
.ai-card {
  display: flex;
  flex-direction: column;
  border-color: #ede9fe;
  background: linear-gradient(145deg, #f9f7ff, white);
}
.ai-card h2 { color: #7644d6 }
.ai-card textarea {
  flex: 1;
  width: 100%;
  border: 1px solid #e8e3f8;
  border-radius: 8px;
  background: rgb(255 255 255 / 78%);
  resize: none;
  padding: 10px;
  margin-bottom: 6px;
  font: inherit;
  line-height: 1.6;
  color: inherit;
}
.ai-card textarea::placeholder { color: #635d7b }
.ai-card button { background: linear-gradient(90deg, #6651ac, #7148b5); box-shadow: 0 4px 12px rgb(139 92 246 / 20%) }
.ai-card button:hover { background: #7241d4 }
.task-center { display: flex; flex-direction: column }
.task-list { display: grid; gap: 10px; margin-bottom: auto }
.task-item, .resource-list a {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #fbfcfe;
}
.task-item:hover, .resource-list a:hover { background: #f3f7ff; border-color: #c9d8ff }
.task-item > .el-icon, .resource-list .el-icon { flex: none; font-size: 17px }
.task-item > .el-icon:last-child { color: #7083a0; font-size: 13px }
.task-info { min-width: 0; flex: 1 }
.task-info span, .resource-list span:last-child, time { color: var(--muted); font-size: 13px }
.task-info h3, .grade-row span, .resource-list span:first-of-type { white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.deadline { max-width: 45%; color: #40516b; font-size: 13px; text-align: right }
.overdue { color: #b83737 }
footer { border-top: 1px solid var(--line); margin-top: 14px; padding-top: 12px; color: #475569 }
footer .el-icon { color: var(--success-color) }
.join-class .el-icon { color: var(--primary-color) }
.progress-body { display: flex; gap: 20px; align-items: center; margin-block: 20px }
.progress-body :deep(.el-progress__text) { font-size: 13px !important; color: var(--muted) }
.percentage { display: block; margin-bottom: 7px; font-size: 27px; font-weight: 700; color: var(--text-main) }
dl { display: grid; flex: 1; gap: 16px }
dl > div, .grade-row { display: flex; align-items: center; gap: 8px; justify-content: space-between }
dt { color: #53637d; font-size: 13px }
dt::before { content: ''; display: inline-block; width: 7px; height: 7px; margin-right: 7px; border-radius: 50%; background: var(--el-color-primary-light-3) }
dl div:nth-child(2) dt::before { background: var(--primary-color) }
dl div:nth-child(3) dt::before { background: var(--primary-hover) }
dd { font-weight: 600 }
.latest { padding-top: 16px; border-top: 1px solid var(--line) }
.latest header { margin-bottom: 8px }
.grade-row { padding-block: 10px }
.grade-row b { flex: none; font-weight: 600; color: #2955d9 }
.resource-list { gap: 12px }
.resource-list span:first-of-type { flex: 1 }
.resource-list .el-icon { color: var(--primary-color) }
.join-class { border-color: #e0f2fe; background: linear-gradient(135deg, #f0f9ff, white) }
.reminders { overflow-wrap: anywhere }
.timeline-item:last-child { padding-bottom: 0 }
.timeline-item {
  --accent: var(--primary-color);
  --surface: var(--el-color-primary-light-9);
  position: relative;
  display: flex;
  gap: 12px;
  padding: 3px 0 24px 20px;
}
.timeline-item.GRADE { --accent: var(--primary-hover); --surface: var(--el-color-primary-light-9) }
.timeline-item.TASK_DUE { --accent: #d76312; --surface: #fff3e6 }
.timeline-item::before {
  content: '';
  position: absolute;
  top: 16px;
  left: 1px;
  width: 7px; height: 7px;
  border-radius: 50%;
  background: var(--accent);
}
.timeline-item:not(:last-child)::after {
  content: '';
  position: absolute;
  top: 28px;
  bottom: -11px;
  left: 4px;
  width: 1px;
  background: var(--line);
}
.timeline-item .el-icon { flex: none; width: 32px; height: 32px; color: var(--accent); background: var(--surface); border-radius: 50% }
.timeline-item p { margin: 4px 0; font-size: 13px }
.timeline-item time { display: block; margin-top: 4px }
@media (max-width: 1460px) {
  .dashboard-wrapper { grid-template-columns: minmax(0, 1fr) clamp(260px, 22.22vw, 320px) }
}
@media (max-width: 1360px) {
  .dashboard { --gap: 14px }
  .dash-card { padding: 16px }
  .progress-body, .continue-body { gap: 12px }
  .task-item { gap: 8px; padding-inline: 8px }
}
@media (max-width: 1250px) {
  .dashboard-wrapper { grid-template-columns: minmax(0,1fr) }
  .dashboard-right { display: grid; grid-template-columns: 1fr 1fr; align-items: start }
}
@media (max-width: 1000px) {
  .progress-body { flex-wrap: wrap }
  dl { min-width: 138px }
  .continue-body { grid-template-columns: 1fr 1fr }
  .deadline { max-width: 34% }
}
@media (max-width: 810px) {
  .grid-row-top, .grid-row-middle, .dashboard-right, .resource-list { grid-template-columns: minmax(0, 1fr) }
  .progress-body { justify-content: center }
}
@media (max-width: 520px) {
  .continue-body { grid-template-columns: minmax(0, 1fr) }
  .video-cover { min-height: 118px }
  .task-item { flex-wrap: wrap }
  .deadline { max-width: 100% }
  .task-info { min-width: 60% }
}
</style>

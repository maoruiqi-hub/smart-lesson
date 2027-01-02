<script setup lang="ts">
import ListEmpty from '../../components/shared/ListEmpty.vue'
import ListOverview from '../../components/shared/ListOverview.vue'
import ListToolbar from '../../components/shared/ListToolbar.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import InfoPanel from '../../components/shared/InfoPanel.vue'
import ClassroomPractice from '../../components/student/ClassroomPractice.vue'
import { studentScope } from '../../stores/studentClass'
import { computed, onMounted, ref } from 'vue'
import {
  Clock,
  DocumentChecked,
  EditPen,
  Files,
  Select,
  Timer,
  Warning,
  UploadFilled,
  ArrowRight
} from '@element-plus/icons-vue'
import { getStudentTasks, type StudentTaskSummary } from '../../api/student'

type TaskStatus = 'upcoming' | 'pending' | 'progress' | 'submitted' | 'done' | 'overdue'
type TaskType = 'homework' | 'quiz' | 'reading' | 'video' | 'checkin' | 'upload'

interface DisplayTask {
  id: number
  title: string
  allowLate: boolean
  course: string
  examSummary: string
  chapter: string
  type: TaskType
  status: TaskStatus
  deadline: string
  description: string
  score?: number
  totalScore?: number
  submittedAt?: string
}

const loading = ref(false)
const tasks = ref<DisplayTask[]>([])
const activeFilter = ref<'all' | TaskStatus>('all')
const searchText = ref('')

const practice=ref<InstanceType<typeof ClassroomPractice>>()
const filters = [
  { label: '全部任务', id: 'all' },
  { label: '未开始', id: 'upcoming' },
  { label: '待完成', id: 'pending' },
  { label: '进行中', id: 'progress' },
  { label: '已提交', id: 'submitted' },
  { label: '已完成', id: 'done' },
  { label: '已逾期', id: 'overdue' },
] as const

const examActions = {pending:'开始考试', progress:'继续考试', submitted:'已提交', done:'查看成绩', upcoming:'未开始', overdue:'已截止'}
const statusMeta = {
  upcoming: { label:'未开始',className:'primary',action:'未开始' },
  pending: { label: '待完成', className: 'warning', action: '去完成' },
  progress: { label: '进行中', className: 'primary', action: '继续学习' },
  submitted: { label: '已提交', className: 'primary', action: '查看提交' },
  done: { label: '已完成', className: 'success', action: '查看反馈' },
  overdue: { label: '已逾期', className: 'danger', action: '查看要求' },
}

const typeMeta: Record<string, { label: string; icon: any; colorClass: string }> = {
  homework: { label: '作业', icon: EditPen, colorClass: 'bg-orange' },
  quiz: { label: '考试', icon: DocumentChecked, colorClass: 'bg-blue' },
  reading: { label: '阅读', icon: Files, colorClass: 'bg-purple' },
  video: { label: '视频', icon: Timer, colorClass: 'bg-cyan' },
  checkin: { label: '签到', icon: Select, colorClass: 'bg-green' },
  upload: { label: '报告', icon: UploadFilled, colorClass: 'bg-cyan' },
}

const apiTypeMap: Record<string, string> = {
  HOMEWORK: 'homework',
  EXAM: 'quiz',
  READING: 'reading',
  VIDEO: 'video',
  CHECKIN: 'checkin',
  REPORT: 'upload',
  PROJECT: 'upload',
}

const taskMetaPattern = /<!--TASK_META:[\s\S]*?-->/g

function cleanTaskDescription(description?: string | null) {
  return (description || '').replace(taskMetaPattern, '').trim()
}

function resolveChapterTitle(apiTask: StudentTaskSummary): string {
  if (apiTask.chapterTitle) return String(apiTask.chapterTitle)
  const nodes = apiTask.courseInfo?.catalogNodes
  if (!Array.isArray(nodes) || !apiTask.catalogNodeId) return ''
  const matched = nodes.find((node) => {
    if (!node || typeof node !== 'object') return false
    return String((node as Record<string, unknown>).id) === String(apiTask.catalogNodeId)
  }) as Record<string, unknown> | undefined
  return matched?.title ? String(matched.title) : ''
}

function formatDeadline(dateStr?: string | null): string {
  if (!dateStr) return '无截止时间'
  const date = new Date(dateStr)
  const now = new Date()
  const diff = date.getTime() - now.getTime()
  const hours = Math.floor(diff / (1000 * 60 * 60))
  const days = Math.floor(hours / 24)

  if (diff < 0) return '已截止'
  if (hours < 1) return '即将截止'
  if (hours < 24) return `${hours} 小时后截止`
  if (days < 7) return `${days} 天后截止`
  return date.toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
}

function mapTask(apiTask: StudentTaskSummary): DisplayTask {
  const type = apiTypeMap[apiTask.taskType] ?? 'homework'
  const now = new Date()
  const start = apiTask.startAt ? new Date(apiTask.startAt) : null
  const deadline = apiTask.deadlineAt ? new Date(apiTask.deadlineAt) : null
  let status: TaskStatus = 'pending'
  if (apiTask.studentStatus === 'GRADED') {
    status = 'done'
  } else if (apiTask.studentStatus === 'SUBMITTED') {
    status = 'submitted'
  } else if (type === 'quiz') {
    if (apiTask.studentStatus === 'UPCOMING') status = 'upcoming'
    if (apiTask.studentStatus === 'IN_PROGRESS') status = 'progress'
    if (apiTask.studentStatus === 'OVERDUE') status = 'overdue'
  } else if (start && start>now) {
    status='upcoming'
  } else if (apiTask.studentStatus === 'OVERDUE' || (deadline && deadline < now)) {
    status = 'overdue'
  } else if (!start || start <= now) {
    status = 'progress'
  }

  const courseInfo = apiTask.courseInfo || {}
  const courseName = String(courseInfo.courseName || apiTask.className || '未知课程')

  return {
    id: apiTask.id,
    title: apiTask.taskTitle,
    allowLate: !!apiTask.allowLateSubmit && apiTask.status==='PUBLISHED',
    course: courseName,
    examSummary: type === 'quiz' ? [ apiTask.durationMinutes && apiTask.durationMinutes + ' 分钟', apiTask.questionCount && apiTask.questionCount + ' 题', apiTask.totalScore != null && apiTask.totalScore + ' 分'].filter(Boolean).join(' · ') : '',
    chapter: resolveChapterTitle(apiTask),
    type: type as TaskType,
    status,
    deadline: type === 'quiz' ? [apiTask.startAt && '开始 ' + apiTask.startAt.replace('T',' ').slice(0,16), apiTask.deadlineAt && '截止 ' + apiTask.deadlineAt.replace('T',' ').slice(0,16)].filter(Boolean).join('　') : formatDeadline(apiTask.deadlineAt),
    description: cleanTaskDescription(apiTask.description),
    score: apiTask.studentStatus === 'GRADED' && apiTask.score !== undefined && apiTask.score !== null ? Number(apiTask.score) : undefined,
    totalScore: apiTask.totalScore === undefined || apiTask.totalScore === null ? undefined : Number(apiTask.totalScore),
    submittedAt: apiTask.submittedAt,
  }
}

async function fetchTasks() {
  loading.value = true
  try {
    const res = await getStudentTasks(studentScope.classId)
    const rank = (task:DisplayTask) => {
      if (task.type !== 'quiz') return 2
      if (task.status === 'progress') return 0
      if (task.status === 'pending' || task.status === 'upcoming') return 1
      return 3
    }
    tasks.value = (res.data || []).map(mapTask).sort((a,b) =>
      rank(a)-rank(b) || (a.type === 'quiz' && b.type === 'quiz' ? b.id-a.id : 0))
  } catch {
    // error handled by interceptor
  } finally {
    loading.value = false
  }
}

const filteredTasks = computed(() => {
  return tasks.value.filter((task) => {
    const matchesStatus = activeFilter.value === 'all' || task.status === activeFilter.value
    const keyword = searchText.value.trim()
    const matchesSearch =
      keyword === '' ||
      task.title.includes(keyword) ||
      task.course.includes(keyword) ||
      task.examSummary.includes(keyword) ||
      task.chapter.includes(keyword)

    return matchesStatus && matchesSearch
  })
})

const taskStats = computed(() => ({
  pending: tasks.value.filter((task) => task.status === 'pending').length,
  progress: tasks.value.filter((task) => task.status === 'progress').length,
  submitted: tasks.value.filter((task) => task.status === 'submitted' || task.status === 'done').length,
  overdue: tasks.value.filter((task) => task.status === 'overdue').length,
}))

function taskRoute(task: DisplayTask) {
  if(task.status==='done' && task.score!=null) return '/student/grades?taskId='+task.id
  return task.type === 'quiz' ? `/student/tasks/${task.id}/quiz` : `/student/tasks/${task.id}`
}

onMounted(fetchTasks)
</script>

<template>
  <section class="wenshu-task-container">
    <ListOverview class="task-dashboard" title="任务中心" inline :stats="[
      { label: '待完成', value: taskStats.pending, icon: Timer, tone: 'warning' },
      { label: '进行中', value: taskStats.progress, icon: Clock, tone: 'primary' },
      { label: '已提交', value: taskStats.submitted, icon: Select, tone: 'success' },
      { label: '已逾期', value: taskStats.overdue, icon: Warning, tone: 'danger' },
    ]">
      <el-button v-if="studentScope.classId" link type="primary" @click="practice?.refresh()">刷新课堂练习</el-button>
    </ListOverview>
    <ListToolbar class="task-toolbar" v-model="searchText" placeholder="搜索任务或章节">
      <SegmentedControl v-model="activeFilter" label="任务状态筛选" variant="task" :options="filters" />
    </ListToolbar>

    <p v-if="filteredTasks.some(t => t.type === 'quiz' && ['upcoming', 'pending', 'progress'].includes(t.status))" class="exam-notice">考试按北京时间，开始后持续计时。</p>
    <div class="task-list-wrapper">
      <ClassroomPractice v-if="studentScope.classId" :key="studentScope.classId" ref="practice" :room="studentScope.classId" />
      <div v-if="loading" class="skeleton-list">
        <article v-for="item in 4" :key="item" class="task-skeleton-card">
          <div class="skeleton-icon"></div>
          <div class="skeleton-content">
            <div class="skeleton-line title"></div>
            <div class="skeleton-line meta"></div>
            <div class="skeleton-line desc"></div>
          </div>
          <div class="skeleton-button"></div>
        </article>
      </div>

      <article 
        v-for="task in filteredTasks" 
        v-if="!loading && filteredTasks.length > 0"
        :key="task.id" 
        class="clean-task-card" 
      >
        <div class="task-icon-box" :class="typeMeta[task.type].colorClass">
          <el-icon :size="24"><component :is="typeMeta[task.type].icon" /></el-icon>
        </div>

        <div class="task-content-body">
          <div class="task-title-row">
            <h2 class="task-title">{{ task.title }}</h2>
            <span class="status-chip" :class="statusMeta[task.status].className">
              {{ statusMeta[task.status].label }}
            </span>
          </div>
          
          <div class="task-meta-row">
            <span>{{ typeMeta[task.type].label }}</span>
            <span v-if="task.examSummary">{{ task.examSummary }}</span>
            <span v-if="task.chapter && task.chapter !== task.title">{{ task.chapter }}</span>
            <span v-if="task.deadline && task.deadline !== '无截止时间'" class="task-deadline" :class="{ 'is-overdue': task.status === 'overdue' }">
              <el-icon><Clock /></el-icon>{{ task.deadline }}
            </span>
            <strong v-if="task.score !== undefined">{{ task.score }} / {{ task.totalScore || 0 }} 分</strong>
            <span v-else-if="task.status === 'submitted'">待发布成绩</span>
          </div>
          <InfoPanel v-if="task.description && task.description !== task.title" class="task-desc">
            <template #title>任务说明</template>
            {{ task.description }}
          </InfoPanel>
        </div>

        <div class="task-action-area">
          <RouterLink
            class="action-btn"
            :class="[statusMeta[task.status].className, { 'in-progress': task.status === 'progress' }]"
            :to="taskRoute(task)"
          >
            {{ task.type === 'quiz' ? examActions[task.status] : task.status==='overdue'&&task.allowLate?'去补交':task.status==='done'&&task.score==null?'查看提交':statusMeta[task.status].action }}
            <el-icon class="btn-icon"><ArrowRight /></el-icon>
          </RouterLink>
        </div>
      </article>

      <ListEmpty v-if="!loading && filteredTasks.length === 0" title="没有匹配的任务" rounded />
    </div>
  </section>
</template>

<style scoped>
/* =========== 核心设计系统变量 =========== */
.wenshu-task-container {
  --primary-color: var(--el-color-primary);
  --primary-hover: var(--el-color-primary-dark-2);
  --success-color: #078661;
  --warning-color: #FF7D00;
  --danger-color: #F53F3F;
  --text-main: #1d2129;
  --text-regular: #4e5969;
  --text-secondary: #637083;
  --border-light: #edf0f5;
  --bg-white: #FFFFFF;
  --card-shadow: 0 4px 18px rgb(25 40 74 / 4%);

  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 20px;
  height: 100%;
}

.task-list-wrapper {
  flex: 1;
  min-height:0;
  display: flex;
  flex-direction: column;
  gap: 14px;
  overflow-y: auto;
  padding-right: 6px;
  padding-bottom: 20px;
}

.task-list-wrapper::-webkit-scrollbar { width: 5px; }
.task-list-wrapper::-webkit-scrollbar-thumb { background: #E5E6EB; border-radius: 10px; }

.clean-task-card {
  flex: none;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 24px;
  background: var(--bg-white);
  border: 1px solid var(--border-light);
  border-radius: 16px;
  box-shadow: var(--card-shadow);
}

/* 左侧图标 */
.task-icon-box {
  width: 48px; height: 48px;
  border-radius: 14px;
  display: flex; align-items: center; justify-content: center;
  flex-shrink: 0;
}
.bg-orange { background: #FFF7E8; color: #FF7D00; }
.bg-blue { background: var(--el-color-primary-light-9); color: var(--el-color-primary); }
.bg-purple { background: #F6F3FF; color: #7B61FF; }
.bg-cyan { background: #e8f3ff; color: #2265d5; }

/* 中间内容区 */
.task-content-body {
  flex: 1;
  min-width: 0;
  overflow-wrap:anywhere;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.task-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.task-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-main);
}

.status-chip {
  flex-shrink:0;
  font-size: 13px;
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 600;
}
.status-chip.warning { color: #8c4c00; background: #FFF7E8; }
.status-chip.primary { color: var(--primary-color); background: var(--el-color-primary-light-9); }
.status-chip.success { color: #116855; background: #E6FFF7; }
.status-chip.danger { color: var(--danger-color); background: #FFECE8; }

.task-meta-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 16px;
  color: #58667c;
  font-size: 14px;
  line-height: 1.6;
}
.task-meta-row strong { color: var(--primary-hover) }
.task-desc { margin-top: 4px; font-size: 14px; line-height: 1.6; color: var(--text-regular) }

.task-desc summary:hover { text-decoration: underline }

.exam-notice { margin: -6px 0; color: #8c501b; font-size: 13px; }
.task-deadline { display: inline-flex; align-items: center; gap: 5px }
.task-deadline.is-overdue { color: #b23434 }

.task-action-area {
  flex-shrink: 0;
  display: flex;
  align-items: center;
}

.action-btn {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  min-height: 40px;
  padding: 0 18px;
  color: var(--el-color-primary);
  font-size: 14px;
  font-weight: 500;
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 10px;
  text-decoration: none;
}
.action-btn:hover { background: var(--el-color-primary-light-9) }
.action-btn.warning, .action-btn.in-progress { background: var(--primary-color); color: white; border-color: var(--primary-color) }
.action-btn.warning:hover, .action-btn.in-progress:hover { background: var(--primary-hover) }
.action-btn.danger { color: #b23434 }
.action-btn.danger:hover { background: #fff3f3 }


/* =========== 加载骨架 =========== */
.skeleton-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.task-skeleton-card {
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 20px 24px;
  border: 1px solid var(--border-light);
  border-radius: 16px;
  background: var(--bg-white);
}

.skeleton-icon,
.skeleton-line,
.skeleton-button {
  position: relative;
  overflow: hidden;
  border-radius: 10px;
  background: #eef1f6;
}

.skeleton-icon::after,
.skeleton-line::after,
.skeleton-button::after {
  content: "";
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.72), transparent);
  transform: translateX(-100%);
  animation: skeleton-shimmer 1.2s infinite;
}

.skeleton-icon {
  width: 52px;
  height: 52px;
  flex-shrink: 0;
  border-radius: 14px;
}

.skeleton-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.skeleton-line.title {
  width: 36%;
  height: 18px;
}

.skeleton-line.meta {
  width: 28%;
  height: 12px;
}

.skeleton-line.desc {
  width: 62%;
  height: 12px;
}

.skeleton-button {
  width: 96px;
  height: 38px;
  flex-shrink: 0;
}

@keyframes skeleton-shimmer {
  100% {
    transform: translateX(100%);
  }
}

/* =========== 响应式 =========== */
@media (max-width: 768px) {
  .clean-task-card { flex-direction: column; align-items: stretch; gap: 16px; }
  .task-action-area { justify-content: flex-end; }
}
</style>





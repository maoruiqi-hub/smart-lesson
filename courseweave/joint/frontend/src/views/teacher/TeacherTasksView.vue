<script setup lang="ts">
import { useListTable, useTableWidth } from '../../composables/useListTable'
import StatsGrid from '../../components/shared/StatsGrid.vue'
import RecordToolbar from '../../components/teacher/RecordToolbar.vue'
import ListOverview from '../../components/shared/ListOverview.vue'
import ListToolbar from '../../components/shared/ListToolbar.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { publishExam } from '../../api/examSessions'
import { publicationId, examError } from '../../utils/examSession'
import { computed, inject, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import type { UploadFile } from 'element-plus'
import { teaching, scopedClasses } from '../../stores/teaching'
import { useUserStore } from '../../stores/user'
import {
  Delete, Timer, Clock, Warning, CircleCheck,
  Edit,
  Plus,
  Promotion,
  Upload,
  Refresh,
  Search,
} from '@element-plus/icons-vue'
import {
  getTasks,
  createTask as apiCreateTask,
  updateTask as apiUpdateTask,
  deleteTask as apiDeleteTask,
  listTaskSubmissions as apiListTaskSubmissions,
  type LearningTask,
  type TaskSubmission,
} from '../../api/tasks'
import type { TeachingClass } from '../../api/classes'
import { getExamAttemptsByTask, getExamPaperByTask, getExamPapers, type ExamPaperDetail } from '../../api/exams'
import { getResources, createResource as apiCreateResource, type CourseResource } from '../../api/resources'
import PublishGrades from '../../components/grades/PublishGrades.vue'
import { ElMessageBox } from 'element-plus'
import { confirmDanger } from '../../utils/confirm'
import { hasPublishableKnowledge } from '../../components/teacher/questionData'
import KnowledgeScopeHint from '../../components/teacher/KnowledgeScopeHint.vue'
import GradingRubric from '../../components/teacher/GradingRubric.vue'
import { defaults as defaultRubric,read as readRubric,path as gradingPath,type Rubric } from '../../api/grading'
import KnowledgeTagInput from '../../components/teacher/KnowledgeTagInput.vue'
import { takePractice } from '../../stores/practiceDraft'
import { changedKnowledgeIds, chapterTitle, matchesKnowledge, parseKnowledgeIds, queryKnowledgeIds, useCourseKnowledge } from '../../stores/knowledgeHub'

const userStore = useUserStore()
const { validKnowledge, knowledgeNames, loadKnowledge } = useCourseKnowledge()
const classLabel = (cls: TeachingClass) => [cls.className, cls.semester].filter(Boolean).join(' · ')
const savingTask = ref(false)
const classes = computed(() => teaching.classes)
const chapterNodes = computed(() => teaching.course?.catalogNodes ?? [])

type TaskType = 'reading' | 'video' | 'checkin' | 'exam' | 'homework'
import { taskStatus, type TaskStatus } from '../../components/teacher/taskProgress'
type ResourceMode = 'center' | 'upload'
type PaperMode = 'existing' | 'new'
type SubmissionMode = 'file' | 'text'
type DurationUnit = '秒' | '分钟'
type PaperStatus = 'publishable' | 'draft'

interface PaperOption {
  revision: number
  id: number
  title: string
  totalScore: number
  durationMinutes: number
  questionCount: number
  status: PaperStatus
  knowledgeNodeIds: number[]
}

interface TaskResourceOption {
  id: string
  resourceId: number
  title: string
  sourceClass: string
  type: TaskType
  catalogNodeId?: number | null
  knowledgeNodeIds: number[]
}

type ComposeMode = 'create' | 'detail' | 'edit'

interface TaskItem {
  id: number
  classId: number
  title: string
  type: TaskType
  catalogNodeId?: number | null
  statsUnavailable?: boolean
  chapter: string
  className: string
  startTime?: string
  deadline: string
  submitMethod: string
  allowLateSubmit: boolean
  related: string
  status: TaskStatus
  total: number
  completed: number
  pendingReview: number
  overdue: number
  scoreEnabled: boolean
  scoreComponent?: string
  scoreRule?: string
  maxScore?: number
  gradingMode?: 'completion' | 'manual'
  completionRequirement?: string
  resourceSource?: string
  resourceIds?: number[]
  description: string
  knowledgeNodeIds: number[]
  gradePublished?: boolean
  statusCode?: string
  paperId?: number | null
}

const taskTypes = ['homework', 'exam', 'video', 'reading', 'checkin'] as const
const typeLabels: Record<TaskType, string> = {
  homework: '作业上传', exam: '测验考试', video: '视频阅读', reading: '文件阅读', checkin: '签到',
}

const composeTypes = taskTypes.map(id => ({ id, label: typeLabels[id] }))
const uploadHint = {
  reading: '支持 PDF、Word、PPT 等文档',
  video: '支持 MP4、MOV 等视频',
  homework: '上传作业要求、模板或项目资料',
}
const typeLabel = (type: TaskType) => typeLabels[type]

const statusMeta: Record<TaskStatus, { label: string; className: string }> = {
  draft: { label: '待进行', className: 'status-draft' },
  published: { label: '进行中', className: 'status-published' },
  ending: { label: '进行中', className: 'status-published' },
  grading: { label: '待批改', className: 'status-grading' },
  reviewed: { label: '待发布', className: 'status-reviewed' },
  ended: { label: '已完成', className: 'status-ended' },
}

const statusOptions: Array<{ label: string; value: TaskStatus | '全部' }> = [
  { label: '全部状态', value: '全部' },
  { label: '待进行', value: 'draft' },
  { label: '进行中', value: 'published' },
  { label: '待批改', value: 'grading' },
  { label: '待发布', value: 'reviewed' },
  { label: '已完成', value: 'ended' },
]
const manualReviewTypes: TaskType[] = ['exam', 'homework']
const submitMethodByType: Record<TaskType, string> = {
  reading: '阅读进度自动记录',
  video: '观看进度自动记录',
  checkin: '签到状态自动记录',
  exam: '学生答题后教师批改',
  homework: '学生上传文件或填写文字，教师批改',
}
const defaultGradeComponents = ['平时成绩', '课程考核']

const resourceCenterOptions = ref<TaskResourceOption[]>([])

const paperOptions = ref<PaperOption[]>([])

const tasks = ref<TaskItem[]>([])
const loading = ref(true)
const loadError = ref(false)
let loadVersion = 0
const paperLoading = ref(false)
const taskUploadFile = ref<File | null>(null)

const parseNumberArray = (value?: string | null): number[] => {
  if (!value) return []
  try {
    const parsed = JSON.parse(value)
    return Array.isArray(parsed) ? parsed.map(Number).filter(Number.isFinite) : []
  } catch {
    return []
  }
}

const taskMetaPattern = /<!--TASK_META:(.*?)-->/
const parseTaskMeta = (description?: string | null): Record<string, any> => {
  const matched = (description || '').match(taskMetaPattern)
  if (!matched) return {}
  try { return JSON.parse(matched[1]) as Record<string, any> } catch { return {} }
}
const cleanTaskDescription = (description?: string | null) => (description || '').replace(taskMetaPattern, '').trim()
const buildTaskDescription = () => {
  const meta = taskForm.type === 'exam'
    ? { examLimited: taskForm.examLimited, examLimitMinutes: taskForm.examLimited ? Number(taskForm.examLimitMinutes || 0) : null }
    : {}
  const suffix = Object.keys(meta).length ? `\n<!--TASK_META:${JSON.stringify(meta)}-->` : ''
  return `${taskForm.description || ''}${suffix}`
}

const parseCourseInfo = (cls: TeachingClass) => {
  if (cls.courseInfo) return cls.courseInfo
  try {
    return JSON.parse(cls.courseInfoJson || '{}') as Record<string, unknown>
  } catch {
    return {}
  }
}
const normalizeClock = (time: string) => {
  if (!time) return ''
  const [hour = '00', minute = '00', second = '00'] = time.split(':')
  return `${hour.padStart(2, '0')}:${minute.padStart(2, '0')}:${second.padStart(2, '0')}`
}
const formatDateTime = (value?: string | null) => {
  if (!value) return ''
  const [date = '', rawTime = ''] = value.replace('T', ' ').split(' ')
  const time = rawTime.split('.')[0]
  return date && time ? `${date} ${normalizeClock(time)}` : value
}
const toApiDateTime = (date: string, time: string) => {
  if (!date || !time) return undefined
  return `${date}T${normalizeClock(time)}`
}
const addDurationToDateTime = (date: string, time: string, value: number, unit: DurationUnit) => {
  const apiValue = toApiDateTime(date, time)
  if (!apiValue) return undefined
  const parsed = new Date(apiValue)
  if (Number.isNaN(parsed.getTime())) return undefined
  const durationMs = Math.max(0, Number(value) || 0) * (unit === '分钟' ? 60000 : 1000)
  const next = new Date(parsed.getTime() + durationMs)
  const pad = (num: number) => String(num).padStart(2, '0')
  return `${next.getFullYear()}-${pad(next.getMonth() + 1)}-${pad(next.getDate())}T${pad(next.getHours())}:${pad(next.getMinutes())}:${pad(next.getSeconds())}`
}
const getTaskStartAt = () => toApiDateTime(taskForm.startDate, taskForm.startClock)
const getTaskDeadlineAt = () => taskForm.type === 'checkin'
  ? addDurationToDateTime(taskForm.startDate, taskForm.startClock, taskForm.checkinDurationMinutes, taskForm.checkinDurationUnit)
  : toApiDateTime(taskForm.endDate, taskForm.endClock)

const mapPaperOption = (paper: ExamPaperDetail): PaperOption => {
  return {
    id: paper.id,
    title: paper.paperTitle,
    revision: paper.revision ?? 1,
    totalScore: Number(paper.totalScore || 0),
    durationMinutes: Number(paper.durationMinutes || 0),
    questionCount: paper.questions?.length ?? 0,
    knowledgeNodeIds: paper.knowledgeNodeIds ?? [],
    status: paper.status !== 'READY' || !paper.hasContentSnapshot || !hasPublishableKnowledge(paper) ? 'draft' : 'publishable',
  }
}

async function loadPaperOptions() {
  paperLoading.value = true
  try {
    const res = await getExamPapers()
    paperOptions.value = (res.data || []).map(mapPaperOption)
  } catch {
    paperOptions.value = []
  } finally {
    paperLoading.value = false
  }
}

// 从后端加载任务
async function loadTasks() {
  const version = ++loadVersion
  loading.value = true
  loadError.value = false
  selectedTasks.value = []
  try {
    await Promise.allSettled([loadPaperOptions(), loadResourceOptions(), loadKnowledge()])

    // 加载任务列表
    const res = await getTasks({ classId: teaching.classId ?? undefined, pageSize: 1000 })
    const visible = new Set(scopedClasses.value.map(cls => cls.id))
    const taskItems = res.data.records.filter(task => visible.has(task.classId)).map(mapApiTaskToItem)
    const stats = await Promise.all(taskItems.map(loadTaskProgressStats))
    if (version !== loadVersion) return
    tasks.value = taskItems.map((task, index) => normalizeTaskReviewStatus({ ...task, ...stats[index] }))
  } catch {
    if (version !== loadVersion) return
    loadError.value = true
    tasks.value = []
  } finally {
    if (version === loadVersion) loading.value = false
  }
}

const loadResourceOptions = async () => {
  try {
    const response = await getResources({ page: 1, pageSize: 1000 })
    resourceCenterOptions.value = (response.data?.records || []).map((resource: CourseResource) => {
      const cls = classes.value.find(item => item.id === resource.classId)
      return {
        id: String(resource.id),
        resourceId: resource.id,
        title: resource.resourceTitle || resource.fileName || `资源 #${resource.id}`,
        sourceClass: cls ? classLabel(cls) : '',
        type: resource.resourceType === 'VIDEO' ? 'video' : 'reading',
        catalogNodeId: resource.catalogNodeId,
        knowledgeNodeIds: parseKnowledgeIds(resource.knowledgeNodeIdsJson),
      }
    })
  } catch {
    resourceCenterOptions.value = []
  }
}

const loadTaskProgressStats = async (task: TaskItem) => {
  const cls = classes.value.find((item) => item.id === task.classId)
  const total = Number(cls?.studentCount || 0)
  try {
    if (task.type === 'exam') {
      const response = await getExamAttemptsByTask(task.id)
      const attempts = (response.data || []).filter(a => a.submittedAt)
      return {
        total,
        completed: attempts.length,
        pendingReview: attempts.filter((attempt) => attempt.status !== 'GRADED').length,
        overdue: 0,
      }
    }
    const response = await apiListTaskSubmissions(task.id)
    const submissions = (response.data || []) as TaskSubmission[]
    const submittedSubmissions = submissions.filter((submission) => submission.submitAt && submission.status !== 'MISSING' && submission.status !== 'NOT_SUBMITTED')
    const completed = submittedSubmissions.length
    const pendingReview = manualReviewTypes.includes(task.type)
      ? submittedSubmissions.filter((submission) => submission.status !== 'GRADED').length
      : 0
    const overdue = submittedSubmissions.filter((submission) => submission.status === 'LATE').length
    return { total, completed, pendingReview, overdue }
  } catch {
    return { total, completed: 0, pendingReview: 0, overdue: 0, statsUnavailable: true }
  }
}

const normalizeTaskReviewStatus = (task: TaskItem): TaskItem => ({
  ...task, status: taskStatus(task.statusCode ?? '', task.startTime, task.deadline, task),
})

// 将 API 任务转换为显示格式
function mapApiTaskToItem(task: LearningTask): TaskItem {
  const typeMap: Record<string, TaskType> = {
    HOMEWORK: 'homework',
    EXAM: 'exam',
    READING: 'reading',
    VIDEO: 'video',
    CHECKIN: 'checkin',
  }

  const cls = classes.value.find(c => c.id === task.classId)
  const resourceIds = parseNumberArray(task.resourceIdsJson)
  const linkedResources = resourceCenterOptions.value.filter((resource) => resourceIds.includes(resource.resourceId))

  return {
    id: task.id,
    classId: task.classId,
    title: task.taskTitle,
    type: task.taskType === 'HOMEWORK' && task.submitMethod?.includes('签到') ? 'checkin' : typeMap[task.taskType] || 'homework',
    catalogNodeId: task.catalogNodeId,
    chapter: chapterTitle(task.catalogNodeId),
    className: cls ? classLabel(cls) : '',
    startTime: formatDateTime(task.startAt),
    deadline: formatDateTime(task.deadlineAt),
    submitMethod: task.submitMethod || '',
    allowLateSubmit: !!task.allowLateSubmit,
    related: paperOptions.value.find((paper) => paper.id === task.paperId)?.title || linkedResources.map((resource) => resource.title).join('、'),
    status: taskStatus(task.status, task.startAt, task.deadlineAt),
    total: 0,
    completed: 0,
    pendingReview: 0,
    overdue: 0,
    scoreEnabled: Boolean(task.scoreComponent),
    scoreComponent: task.scoreComponent || '',
    maxScore: task.totalScore,
    description: task.description,
    knowledgeNodeIds: parseKnowledgeIds(task.knowledgeNodeIdsJson),
    gradePublished: task.status === 'GRADED',
    statusCode: task.status,
    resourceIds,
    resourceSource: resourceIds.length ? '资源中心' : '',
    paperId: task.paperId ?? null,
  }
}

onMounted(() => {
  void loadInitialTasks()
})
async function loadInitialTasks() {
  await loadTasks()
  if (!loading.value && !loadError.value) await openInitialTaskAction()
}
const searchKeyword = ref('')
const selectedType = ref<TaskType | '全部'>('全部')
const selectedStatus = ref<TaskStatus | '全部'>('全部')
const currentPage = ref(1)
const pageSize = ref(10)
const publishDialogVisible = ref(false)
const activeTask = ref<TaskItem | null>(null)
const selectedTasks = ref<TaskItem[]>([])

const composeMode = ref<ComposeMode>('create')
const taskFormSyncing = ref(false)

const allowLateHomework=ref(true)
const videoThreshold=ref(90)
const gradingRubric=ref<Rubric|undefined>(defaultRubric())
const taskForm = reactive({
  title: '',
  type: 'reading' as TaskType,
  catalogNodeId: null as number | null,
  classIds: [] as number[],
  startDate: '',
  startClock: '',
  endDate: '',
  endClock: '',
  scoreEnabled: false,
  scoreComponent: '',
  maxScore: 10,
  description: '',
  examLimited: true,
  examLimitMinutes: 30,
  knowledgeNodeIds: [] as number[],
  resourceMode: 'upload' as ResourceMode,
  resourceId: '',
  resourceIds: [] as string[],
  resourceKeyword: '',
  uploadName: '',
  completionDuration: 60,
  completionDurationUnit: '秒' as DurationUnit,
  requireFullWatch: true,
  checkinDurationMinutes: 10,
  checkinDurationUnit: '分钟' as DurationUnit,
  restrictLocation: false,
  checkinLocation: '',
  paperMode: 'existing' as PaperMode,
  paperId: null as number | null,
  homeworkAttachment: '',
  submissionModes: ['file','text'] as SubmissionMode[],
})

const selectedCatalogNodeId = computed(() => taskForm.catalogNodeId ?? null)
const gradeComponentOptions = computed(() => {
  const labels = classes.value
    .filter(cls => taskForm.classIds.includes(cls.id))
    .flatMap((cls) => {
      const weights = parseCourseInfo(cls).gradeWeights
      return Array.isArray(weights)
        ? weights.map((item) => String((item as Record<string, unknown>).label || '').trim()).filter(Boolean)
        : []
    })
  return labels.length ? Array.from(new Set(labels)) : defaultGradeComponents
})
const resourceListOptions = computed(() => resourceCenterOptions.value.filter((resource) => {
  const matchesChapter = !taskForm.catalogNodeId || resource.catalogNodeId === taskForm.catalogNodeId
  const matchesType = taskForm.type === 'reading' || taskForm.type === 'video' ? resource.type === taskForm.type : true
  return matchesChapter && matchesType
}))
const filteredResourceList = computed(() => {
  const keyword = taskForm.resourceKeyword.trim().toLowerCase()
  if (!keyword) return resourceListOptions.value
  return resourceListOptions.value.filter((resource) => [resource.title, resource.sourceClass, ...knowledgeNames(resource.knowledgeNodeIds)]
    .some((value) => value.toLowerCase().includes(keyword)))
})
const selectedResources = computed(() => resourceListOptions.value.filter((resource) => taskForm.resourceIds.includes(resource.id)))
const paperOptionsForCourse = computed(() => paperOptions.value.filter(paper =>
  paper.status === 'publishable' || paper.id === activeTask.value?.paperId))
const selectedPaper = computed(() => paperOptionsForCourse.value.find((paper) => paper.id === taskForm.paperId) ?? null)
const selectedPaperTotalScore = computed(() => Number(selectedPaper.value?.totalScore || 0))
const getTaskTotalScore = () => taskForm.type === 'exam' ? selectedPaperTotalScore.value : Number(taskForm.maxScore || 0)
const classPublishOptions = computed(() => classes.value.filter(cls => cls.status !== 'ARCHIVED' || cls.id === activeTask.value?.classId))
const composeDialogTitle = computed(() => composeMode.value === 'create' ? '发布任务' : composeMode.value === 'detail' ? '任务详情' : '修改任务')
const isTaskReadOnly = computed(() => composeMode.value === 'detail')


const showTeacherToast = inject<(message: string) => void>('showTeacherToast')
const router = useRouter()
const route = useRoute()
const selectedKnowledge = ref<number[]>([])
watch(() => route.query.knowledgeNodeId, value => { selectedKnowledge.value = queryKnowledgeIds(value) }, { immediate: true })

// New tasks follow their source until the teacher changes the selection. Stored tasks are always manual.
const manualKnowledge = ref(false)
const suggestedKnowledge = computed(() => {
  if (taskForm.type === 'exam') return validKnowledge(selectedPaper.value?.knowledgeNodeIds ?? [])
  if (['video', 'reading'].includes(taskForm.type) && taskForm.resourceMode === 'center') {
    return validKnowledge(selectedResources.value.flatMap(resource => resource.knowledgeNodeIds))
  }
  return []
})
watch(suggestedKnowledge, ids => {
  if (!taskFormSyncing.value && !manualKnowledge.value) taskForm.knowledgeNodeIds = [...ids]
})
function setKnowledge(ids: number[]) {
  manualKnowledge.value = true
  taskForm.knowledgeNodeIds = ids
}
function appendSuggestions() {
  setKnowledge([...new Set([...taskForm.knowledgeNodeIds, ...suggestedKnowledge.value])])
}
function associatedKnowledge(task: TaskItem) {
  const paper = paperOptions.value.find(p => p.id === task.paperId)
  return [...new Set([...task.knowledgeNodeIds, ...(paper?.knowledgeNodeIds ?? [])])]
}

const splitDateTime = (value?: string) => {
  if (!value || value === '待设置') return { date: '', time: '' }
  const [date = '', time = ''] = value.split(' ')
  return { date, time }
}
const getDateTime = (date: string, time: string) => `${date} ${time}`.trim() || '待设置'
const setDateTimeParts = (value: string, target: 'start' | 'end') => {
  const { date, time } = splitDateTime(value)
  if (target === 'start') {
    taskForm.startDate = date
    taskForm.startClock = time
  } else {
    taskForm.endDate = date
    taskForm.endClock = time
  }
}
const taskStartDateTime = computed({
  get: () => {
    const value = getDateTime(taskForm.startDate, taskForm.startClock)
    return value === '待设置' ? '' : value
  },
  set: (value: string) => setDateTimeParts(value, 'start'),
})
const taskEndDateTime = computed({
  get: () => {
    const value = getDateTime(taskForm.endDate, taskForm.endClock)
    return value === '待设置' ? '' : value
  },
  set: (value: string) => setDateTimeParts(value, 'end'),
})
const handleTaskUploadChange = (uploadFile: UploadFile, field: 'uploadName' | 'homeworkAttachment') => {
  const rawFile = uploadFile.raw
  if (!rawFile) return
  taskUploadFile.value = rawFile
  taskForm[field] = rawFile.name
  taskForm.resourceMode = 'upload'
  showTeacherToast?.('已选择本地文件')
}

const clearTaskUploadFile = () => {
  taskUploadFile.value = null
}

const handleTaskResourceUploadChange = (uploadFile: UploadFile) => handleTaskUploadChange(uploadFile, 'uploadName')
const handleTaskHomeworkUploadChange = (uploadFile: UploadFile) => handleTaskUploadChange(uploadFile, 'homeworkAttachment')
const getResourceKnowledgeText = (ids: number[]) => knowledgeNames(ids).join('、') || '暂无关联知识点'
const getDefaultTitle = () => {
  const scope = taskForm.catalogNodeId ? chapterTitle(taskForm.catalogNodeId) : ''
  if (taskForm.type === 'checkin') return `${scope}签到`
  if (taskForm.type === 'reading') return `${scope}文件阅读`
  if (taskForm.type === 'video') return `${scope}视频阅读`
  if (taskForm.type === 'exam') return `${scope}测验考试`
  return `${scope}作业上传`
}

const resetTypeFields = () => {
  taskForm.resourceMode = 'upload'
  taskForm.resourceId = ''
  taskForm.resourceIds = []
  taskForm.resourceKeyword = ''
  taskForm.uploadName = ''
  clearTaskUploadFile()
  taskForm.paperMode = 'existing'
  taskForm.paperId = null
  taskForm.homeworkAttachment = ''
  taskForm.submissionModes = ['file','text']
  taskForm.completionDuration = taskForm.type === 'video' ? 120 : 60
  taskForm.completionDurationUnit = '秒'
  taskForm.checkinDurationMinutes = 10
  taskForm.checkinDurationUnit = '分钟'
  taskForm.restrictLocation = false
  taskForm.checkinLocation = ''
  taskForm.requireFullWatch = taskForm.type === 'video'
  taskForm.maxScore = taskForm.type === 'checkin'
    ? 5
    : taskForm.type === 'exam'
      ? selectedPaperTotalScore.value
      : taskForm.type === 'homework'
        ? 100
        : 10
}

const resetForm = () => {
  allowLateHomework.value=true
  gradingRubric.value=defaultRubric()
  manualKnowledge.value = false
  Object.assign(taskForm, {
    title: '',
    type: 'reading' as TaskType,
    catalogNodeId: null,
    classIds: teaching.classId && classPublishOptions.value.some(cls => cls.id === teaching.classId) ? [teaching.classId] : [],
    startDate: '',
    startClock: '',
    endDate: '',
    endClock: '',
    scoreEnabled: false,
    scoreComponent: '',
    maxScore: 10,
    description: '',
    examLimited: true,
    examLimitMinutes: 30,
    knowledgeNodeIds: [],
    resourceMode: 'upload' as ResourceMode,
    resourceId: '',
    resourceIds: [],
    resourceKeyword: '',
    uploadName: '',
    completionDuration: 60,
    completionDurationUnit: '秒' as DurationUnit,
    requireFullWatch: true,
    checkinDurationMinutes: 10,
    checkinDurationUnit: '分钟' as DurationUnit,
    restrictLocation: false,
    checkinLocation: '',
    paperMode: 'existing' as PaperMode,
    paperId: null as number | null,
    homeworkAttachment: '',
    submissionModes: ['file','text'] as SubmissionMode[],
  })
  resetTypeFields()
}

watch(() => taskForm.catalogNodeId, () => {
  if (taskFormSyncing.value || taskForm.resourceMode !== 'center') return
  taskForm.resourceIds = taskForm.resourceIds.filter(id => resourceListOptions.value.some(item => item.id === id))
})

watch(() => taskForm.type, () => {
  if (taskFormSyncing.value) return
  resetTypeFields()
})

watch(() => taskForm.resourceIds, () => {
  if (taskFormSyncing.value) return
  if (taskForm.resourceMode === 'center') {
    taskForm.resourceId = taskForm.resourceIds[0] ?? ''
  }
}, { deep: true })

watch(() => taskForm.resourceMode, (mode) => {
  if (taskFormSyncing.value) return
  if (mode === 'upload') {
    taskForm.resourceIds = []
    taskForm.resourceId = ''
    taskForm.uploadName = ''
    taskForm.homeworkAttachment = ''
  }
})

watch(() => taskForm.scoreEnabled, (enabled) => {
  if (taskFormSyncing.value) return
  taskForm.scoreComponent = enabled ? (taskForm.scoreComponent || gradeComponentOptions.value[0] || '') : ''
})

watch(selectedPaper, paper => {
  if (paper && composeMode.value === 'create' && !taskFormSyncing.value) taskForm.examLimitMinutes = paper.durationMinutes || 90
})

watch(selectedPaperTotalScore, (score) => {
  if (taskForm.type === 'exam') taskForm.maxScore = score
})

const getCompletionRate = (task: TaskItem) => task.total > 0 ? Math.round((task.completed / task.total) * 100) : 0
const canPublish = (row: TaskItem) => !row.statsUnavailable && !row.gradePublished && !row.pendingReview &&
  (row.status === 'reviewed' || row.status === 'grading')
function confirmRemove(row:TaskItem) {
  confirmDanger(`确认删除任务“${row.title}”吗？删除后无法恢复。`, () => deleteTask(row), '删除任务')
}
const getStatusMeta = (status: TaskStatus) => statusMeta[status]
const getTaskKnowledgeIds = () => [...taskForm.knowledgeNodeIds]

const groupedTasks = computed(() => {
  const keyword = searchKeyword.value.trim().toLowerCase()
  const groups: Record<TaskType, TaskItem[]> = { homework: [], exam: [], video: [], reading: [], checkin: [] }
  for (const task of tasks.value) {
    const matchesKeyword = !keyword || [task.title, task.chapter, task.related]
      .some(value => value.toLowerCase().includes(keyword))
    const matchesStatus = selectedStatus.value === '全部'
      || (selectedStatus.value === 'published' ? task.status === 'published' || task.status === 'ending' : task.status === selectedStatus.value)
    if (matchesKeyword && matchesStatus && matchesKnowledge(associatedKnowledge(task), selectedKnowledge.value)) {
      groups[task.type].push(task)
    }
  }
  return groups
})
const allTasks = computed(() => taskTypes.flatMap(type => groupedTasks.value[type]))
const priority:Record<TaskStatus,number>={grading:0,reviewed:1,ending:2,published:3,draft:4,ended:5}
const filteredTasks = computed(() => {
  const rows=selectedType.value==='全部'?allTasks.value:groupedTasks.value[selectedType.value??'homework']
  return [...rows].sort((a,b)=>priority[a.status]-priority[b.status] ||
    (a.status==='ended'?b.deadline.localeCompare(a.deadline):(a.deadline||'~').localeCompare(b.deadline||'~')))
})

const pagedTasks = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return filteredTasks.value.slice(start, start + pageSize.value)
})

const taskFilters = computed(() => [
  { id: '全部' as const, label: '全部', count: allTasks.value.length },
  ...taskTypes.map(id => ({ id, label: typeLabels[id], count: groupedTasks.value[id].length })),
])
const overview = computed(() => ({
  ongoing: filteredTasks.value.filter(task => task.status === 'published' || task.status === 'ending').length,
  reviewed: filteredTasks.value.filter(task => task.status === 'reviewed').length,
  ending: filteredTasks.value.filter((task) => task.status === 'ending').length,
  grading: filteredTasks.value.filter((task) => task.status === 'grading' || task.pendingReview > 0).length,
}))

watch([searchKeyword, selectedType, selectedStatus, selectedKnowledge], () => {
  taskTable.value?.clearSelection()
  selectedTasks.value = []
  currentPage.value = 1
})

const taskTable = useListTable(currentPage, pageSize, filteredTasks)
const tableWidth = useTableWidth(taskTable)

watch(filteredTasks, (items) => {
  const maxPage = Math.max(1, Math.ceil(items.length / pageSize.value))
  if (currentPage.value > maxPage) currentPage.value = maxPage
})
const handleSearch = () => {
  currentPage.value = 1
  taskTable.value?.setScrollTop(0)
}

const handleReset = () => {
  searchKeyword.value = ''
  selectedKnowledge.value = []
  selectedStatus.value = '全部'
  handleSearch()
}



const getCheckinDuration = (task: TaskItem) => {
  const relativeDuration = task.deadline.match(/(\d+)\s*(秒|分钟)/)
  if (relativeDuration) return { value: Number(relativeDuration[1]), unit: relativeDuration[2] as DurationUnit }
  const start = task.startTime ? new Date(task.startTime.replace(' ', 'T')).getTime() : Number.NaN
  const end = new Date(task.deadline.replace(' ', 'T')).getTime()
  if (Number.isFinite(start) && Number.isFinite(end) && end > start) {
    const diffSeconds = Math.round((end - start) / 1000)
    return diffSeconds >= 60 && diffSeconds % 60 === 0
      ? { value: diffSeconds / 60, unit: '分钟' as DurationUnit }
      : { value: diffSeconds, unit: '秒' as DurationUnit }
  }
  return { value: 10, unit: '分钟' as DurationUnit }
}

const loadTaskIntoForm = async (task: TaskItem) => {
  allowLateHomework.value=task.allowLateSubmit
  gradingRubric.value=undefined
  if(task.type==='homework')gradingRubric.value=await readRubric<Rubric>(gradingPath(task.id)+'/rubric').catch(()=>undefined)
  manualKnowledge.value = true
  taskFormSyncing.value = true
  const start = splitDateTime(task.startTime)
  const end = splitDateTime(task.deadline)
  const duration = task.completionRequirement?.match(/(\d+)\s*(秒|分钟)/)
  const checkinDuration = getCheckinDuration(task)
  clearTaskUploadFile()
  const matchedResources = resourceCenterOptions.value.filter((resource) => (task.resourceIds ?? []).includes(resource.resourceId))
  const resourceMode: ResourceMode = matchedResources.length ? 'center' : 'upload'
  let matchedPaper = paperOptions.value.find((paper) => paper.id === task.paperId)
  if (task.type === 'exam') {
    try {
      const response = await getExamPaperByTask(task.id)
      const paperOption = mapPaperOption(response.data)
      const existing = paperOptions.value.find((paper) => paper.id === paperOption.id)
      if (!existing) paperOptions.value = [paperOption, ...paperOptions.value]
      matchedPaper = paperOption
    } catch {
      matchedPaper = undefined
    }
  }

  Object.assign(taskForm, {
    title: task.title,
    type: task.type,
    catalogNodeId: task.catalogNodeId ?? null,
    classIds: [task.classId],
    startDate: start.date,
    startClock: start.time,
    endDate: end.date,
    endClock: end.time,
    scoreEnabled: task.scoreEnabled,
    scoreComponent: task.scoreComponent ?? '',
    maxScore: task.type === 'exam' ? Number(matchedPaper?.totalScore || task.maxScore || 0) : task.maxScore ?? (manualReviewTypes.includes(task.type) ? 100 : 10),
    description: cleanTaskDescription(task.description),
    examLimited: parseTaskMeta(task.description).examLimited !== false,
    examLimitMinutes: Number(matchedPaper?.durationMinutes || parseTaskMeta(task.description).examLimitMinutes || 90),
    knowledgeNodeIds: [...task.knowledgeNodeIds],
    resourceMode,
    resourceId: matchedResources[0]?.id ?? '',
    resourceIds: matchedResources.map((resource) => resource.id),
    resourceKeyword: '',
    uploadName: resourceMode === 'upload' && (task.type === 'reading' || task.type === 'video') ? task.related : '',
    completionDuration: Number(duration?.[1]) || (task.type === 'video' ? 120 : 60),
    completionDurationUnit: (duration?.[2] as DurationUnit | undefined) ?? '秒',
    requireFullWatch: task.completionRequirement?.includes('完整') ?? task.type === 'video',
    checkinDurationMinutes: checkinDuration.value,
    checkinDurationUnit: checkinDuration.unit,
    restrictLocation: task.completionRequirement?.includes('限定地点') ?? false,
    checkinLocation: '',
    paperMode: matchedPaper ? 'existing' : 'new',
    paperId: matchedPaper?.id ?? null,
    homeworkAttachment: task.type === 'homework' && resourceMode === 'upload' ? task.related : '',
    submissionModes: task.submitMethod==='仅上传文件'?['file']:task.submitMethod==='仅填写文字'?['text']:['file','text'],
  })
  await nextTick()
  taskFormSyncing.value = false
}

const openPublishDialog = () => {
  activeTask.value = null
  composeMode.value = 'create'
  resetForm()
  if (route.query.classId && !taskForm.classIds.includes(Number(route.query.classId))) {
    taskForm.classIds=[]
    showTeacherToast?.('链接中的教学班不可用，请重新选择目标班级')
  }
  if (!route.query.action) taskForm.type = selectedType.value === '全部' ? 'homework' : selectedType.value
  publishDialogVisible.value = true
}

const clearActionQuery = () => {
  const nextQuery = { ...route.query }
  delete nextQuery.action
  delete nextQuery.paperId
  void router.replace({ path: route.path, query: nextQuery })
}

const preloadPaperPublishTask = async (paperId: number) => {
  const paper = paperOptions.value.find((item) => item.id === paperId)
  if (!paper || paper.status !== 'publishable') {
    showTeacherToast?.('试卷不可发布，请在题库核对题目状态和知识点快照')
    return
  }

  taskFormSyncing.value = true
  taskForm.type = 'exam'
  taskForm.catalogNodeId = null
  taskForm.paperMode = 'existing'
  taskForm.paperId = paper.id
  taskForm.title = paper.title
  taskForm.scoreEnabled = true
  taskForm.scoreComponent = gradeComponentOptions.value[0] ?? defaultGradeComponents[0]
  taskForm.maxScore = paper.totalScore
  taskForm.examLimited = true
  taskForm.examLimitMinutes = paper.durationMinutes || taskForm.examLimitMinutes
  taskForm.resourceIds = []
  taskForm.resourceId = ''
  taskForm.resourceMode = 'upload'
  taskForm.uploadName = ''
  taskForm.homeworkAttachment = ''
  taskForm.knowledgeNodeIds = validKnowledge(paper.knowledgeNodeIds)
  await nextTick()
  taskFormSyncing.value = false
}

const openInitialTaskAction = async () => {
  const action = String(route.query.action || '')
  if(action==='practice'){
    const pending=takePractice(Number(route.query.classId))
    clearActionQuery()
    if(!pending)return
    if(!classPublishOptions.value.some(c=>c.id===pending.classId&&c.status==='OPEN') || !pending.ids.length || validKnowledge(pending.ids).length!==pending.ids.length){
      showTeacherToast?.('班级或知识点已变化，请重新核对补练')
      return
    }
    openPublishDialog()
    taskForm.type='homework'
    await nextTick()
    taskForm.classIds=[pending.classId]
    taskForm.title=pending.title
    taskForm.description=pending.description
    taskForm.scoreEnabled=false
    setKnowledge(pending.ids)
    return
  }
  if (action !== 'publish' && action !== 'publish-paper') return
  openPublishDialog()
  if (action === 'publish-paper') {
    const paperId = Number(route.query.paperId)
    if (Number.isFinite(paperId) && paperId > 0) {
      await preloadPaperPublishTask(paperId)
    }
  }
  clearActionQuery()
}

watch(() => route.query.action, () => {
  void openInitialTaskAction()
})

const viewTask = (task: TaskItem) => {
  router.push({
    name: 'teacher-task-submissions',
    params: { taskId: String(task.id) },
  })
}

const fullSettings=ref(false)
const openDetail = async (task: TaskItem) => {
  fullSettings.value=false
  activeTask.value = task
  composeMode.value = 'detail'
  await loadTaskIntoForm(task)
  publishDialogVisible.value = true
}

const startTaskEdit = () => {
  composeMode.value = 'edit'
}

const cancelTaskEdit = async () => {
  if (!activeTask.value) return
  await loadTaskIntoForm(activeTask.value)
  composeMode.value = 'detail'
}
const inferTaskResourceType = (fileName: string): string => {
  const lower = fileName.toLowerCase()
  if (taskForm.type === 'video' || /\.(mp4|mov|webm)$/.test(lower)) return 'VIDEO'
  if (/\.(ppt|pptx)$/.test(lower)) return 'PPT'
  if (/\.(doc|docx)$/.test(lower)) return 'DOC'
  if (/\.(png|jpg|jpeg|gif|webp)$/.test(lower)) return 'IMAGE'
  return 'PDF'
}

import {readVideoDurationSeconds} from '../../components/video/metadata'
const createUploadedTaskResource = async (classId: number, uploaderId: number) => {
  if (!taskUploadFile.value) return [] as number[]
  const file = taskUploadFile.value
  const response = await apiCreateResource({
    classId,
    catalogNodeId: selectedCatalogNodeId.value,
    uploaderId,
    resourceTitle: (taskForm.title || file.name).replace(/\.[^.]+$/, ''),
    resourceType: inferTaskResourceType(file.name),
    durationSeconds: taskForm.type==='video'?await readVideoDurationSeconds(file):undefined,
    file,
    knowledgeNodeIds: getTaskKnowledgeIds(),
    downloadEnabled: true,
  })
  return response.data?.id ? [response.data.id] : []
}

const resolveTaskResourceIds = async (classId: number, uploaderId: number) => {
  if (taskForm.resourceMode === 'upload' && ['reading', 'video', 'homework'].includes(taskForm.type)) {
    return createUploadedTaskResource(classId, uploaderId)
  }
  return taskForm.resourceIds.map(Number).filter(Number.isFinite)
}


const effectiveTitle = computed(() => taskForm.title.trim() ||
  (taskForm.type === 'exam' && selectedPaper.value?.title) || getDefaultTitle())
const validateTaskForm = () => {
  if (!validKnowledge(taskForm.knowledgeNodeIds).length) {
    showTeacherToast?.('请至少关联一个已确认的知识点')
    return false
  }
  if (!taskForm.classIds.length || taskForm.classIds.some(id => !classPublishOptions.value.some(cls => cls.id === id))) {
    showTeacherToast?.('请选择目标教学班')
    return false
  }
  if (!taskForm.startDate || !taskForm.startClock || (taskForm.type !== 'checkin' && !taskForm.endDate) || (taskForm.type !== 'checkin' && !taskForm.endClock)) {
    showTeacherToast?.(taskForm.type === 'checkin' ? '请设置签到开始时间' : '请设置任务开始时间和结束时间')
    return false
  }
  if (Date.parse(getTaskDeadlineAt() || '') <= Date.parse(getTaskStartAt() || '')) {
    showTeacherToast?.('截止时间应晚于任务开始时间')
    return false
  }
  if ((taskForm.type === 'reading' || taskForm.type === 'video' || taskForm.type === 'homework') && taskForm.resourceMode === 'center' && !selectedResources.value.length) {
    showTeacherToast?.('请选择教学资源')
    return false
  }
  if ((taskForm.type === 'reading' || taskForm.type === 'video') && taskForm.resourceMode === 'upload' && !taskUploadFile.value) {
    showTeacherToast?.('请上传本次任务资源')
    return false
  }
  if (taskForm.type === 'exam' && taskForm.paperMode === 'new') {
    showTeacherToast?.('请先完成手动组卷后，再选择已创建试卷发布')
    return false
  }
  if (taskForm.type === 'exam' && taskForm.paperMode === 'existing' && !selectedPaper.value) {
    showTeacherToast?.('请选择要发布的试卷')
    return false
  }
  if (taskForm.type === 'homework' && taskForm.resourceMode === 'upload' && !taskUploadFile.value && !taskForm.description.trim()) {
    showTeacherToast?.('请填写作业要求或上传附件')
    return false
  }
  if (taskForm.type === 'homework' && !taskForm.submissionModes.length) {
    showTeacherToast?.('请至少选择一种学生提交方式')
    return false
  }
  return true
}

const selectedMethod = () => {
  if(taskForm.type!=='homework')return submitMethodByType[taskForm.type]
  if(taskForm.submissionModes.length===1)return taskForm.submissionModes[0]==='file'?'仅上传文件':'仅填写文字'
  if(composeMode.value==='edit' && activeTask.value && !['仅上传文件','仅填写文字'].includes(activeTask.value.submitMethod))
    return activeTask.value.submitMethod
  return submitMethodByType.homework
}
const pendingClasses=computed(()=>taskForm.classIds.map(id=>classes.value.find(c=>c.id===id)?.className||'#'+id))
let examRequestId = ''
watch(publishDialogVisible, visible => { if (visible) examRequestId = publicationId() })
const publishTask = async () => {
  const userId = userStore.state.user?.id
  if (!userId || savingTask.value || !validateTaskForm()) return
  const scope=pendingClasses.value.join('、')
  const summary=[effectiveTitle.value,scope, '截止 '+(getTaskDeadlineAt()?.replace('T',' ')||'未设置'),
    taskForm.scoreEnabled?'计入 '+taskForm.scoreComponent+' · 满分 '+getTaskTotalScore():'不计入总评',
    taskForm.type==='homework'?selectedMethod()+(allowLateHomework.value?' · 允许迟交':' · 截止后不可提交'):''].filter(Boolean).join('\n')
  if(!await ElMessageBox.confirm(summary,'确认发布到 '+pendingClasses.value.length+' 个班？',{
    confirmButtonText:'确认发布',cancelButtonText:'返回修改',customClass:'task-publish-check',closeOnClickModal:false
  }).then(()=>true,()=>false))return
  savingTask.value = true

  const typeMap: Record<string, string> = {
    homework: 'HOMEWORK',
    exam: 'EXAM',
    reading: 'READING',
    video: 'VIDEO',
    checkin: 'CHECKIN',
  }

  try {
    const targetIds = Array.from(new Set(taskForm.classIds))
    if (taskForm.type === 'exam' && selectedPaper.value) {
      await publishExam(selectedPaper.value.id, {
        requestId: examRequestId || (examRequestId = publicationId()), revision: selectedPaper.value.revision,
        taskTitle: effectiveTitle.value, description:taskForm.description,
        durationMinutes: Number(taskForm.examLimitMinutes), counted: taskForm.scoreEnabled,
        scoreComponent: taskForm.scoreComponent, catalogNodeId: selectedCatalogNodeId.value,
        knowledgeNodeIds: manualKnowledge.value ? getTaskKnowledgeIds() : undefined,
        targets: targetIds.map(classId => ({classId,startAt:getTaskStartAt()!,deadlineAt:getTaskDeadlineAt()!})),
      })
      publishDialogVisible.value = false
      if (selectedType.value !== '全部') selectedType.value = taskForm.type
      currentPage.value = 1
      showTeacherToast?.('已向 ' + targetIds.length + ' 个教学班发布考试')
      await loadTasks()
      return
    }
    const results = await Promise.allSettled(targetIds.map(async classId => {
      const resourceIds = await resolveTaskResourceIds(classId, userId)
      return apiCreateTask({
        gradingRubric: taskForm.type==='homework'?gradingRubric.value:undefined,
        classId,
        catalogNodeId: selectedCatalogNodeId.value,
        creatorId: userId,
        taskTitle: effectiveTitle.value,
        taskType: typeMap[taskForm.type] || 'HOMEWORK',
        description: buildTaskDescription(),
        resourceIds,
        videoThreshold: taskForm.type==='video'?videoThreshold.value:undefined,
        knowledgeNodeIds: taskForm.type === 'exam' && !manualKnowledge.value ? undefined : getTaskKnowledgeIds(),
        paperId: taskForm.type === 'exam' ? taskForm.paperId : null,
        startAt: getTaskStartAt(),
        deadlineAt: getTaskDeadlineAt(),
        submitMethod: selectedMethod(),
        totalScore: getTaskTotalScore(),
        scoreComponent: taskForm.scoreEnabled ? taskForm.scoreComponent : '',
        allowLateSubmit: taskForm.type==='homework'?allowLateHomework.value:taskForm.type !== 'video',
        status: 'PUBLISHED',
      })
    }))
    const failed = targetIds.filter((_, index) => results[index]?.status === 'rejected')
    if (failed.length) {
      taskForm.classIds = failed
      showTeacherToast?.(`已发布 ${targetIds.length - failed.length} 个班，${failed.length} 个班失败。仅保留失败班级，请核对后重试。`)
      await loadTasks()
      return
    }
    publishDialogVisible.value = false
    if (selectedType.value !== '全部') selectedType.value = taskForm.type
    currentPage.value = 1
    showTeacherToast?.('任务已发布')
    await loadTasks()
  } catch (e) {
    showTeacherToast?.(examError(e,'发布失败，请重试'))
  } finally {
    savingTask.value = false
  }
}

const saveTaskEdit = async () => {
  if (!activeTask.value || !validateTaskForm()) return
  const current = activeTask.value
  const userId = userStore.state.user?.id
  if (!userId || savingTask.value) return
  savingTask.value = true
  const typeMap: Record<TaskType, string> = {
    homework: 'HOMEWORK', exam: 'EXAM', reading: 'READING', video: 'VIDEO', checkin: 'CHECKIN',
  }
  try {
    await apiUpdateTask(current.id, {
      gradingRubric: taskForm.type==='homework'?gradingRubric.value:undefined,
      catalogNodeId: selectedCatalogNodeId.value,
      taskTitle: effectiveTitle.value,
      taskType: typeMap[taskForm.type],
      description: buildTaskDescription(),
      resourceIds: await resolveTaskResourceIds(current.classId, userId),
      knowledgeNodeIds: changedKnowledgeIds(current.knowledgeNodeIds, taskForm.knowledgeNodeIds),
      paperId: taskForm.type === 'exam' ? taskForm.paperId : null,
      startAt: getTaskStartAt(),
      deadlineAt: getTaskDeadlineAt(),
      submitMethod: selectedMethod(),
      totalScore: getTaskTotalScore(),
      scoreComponent: taskForm.scoreEnabled ? taskForm.scoreComponent : '',
      allowLateSubmit: taskForm.type==='homework'?allowLateHomework.value:activeTask.value.allowLateSubmit,
    })
    await loadTasks()
    composeMode.value = 'detail'
    publishDialogVisible.value = false
    showTeacherToast?.('任务信息已保存')
  } catch {
    showTeacherToast?.('任务保存失败，请重试')
  } finally {
    savingTask.value = false
  }
}

const openComposePaper = () => {
  publishDialogVisible.value = false
  router.push('/teacher/exams/compose')
}

const deleteTask = async (task: TaskItem) => {
  try {
    await apiDeleteTask(task.id)
    selectedTasks.value = selectedTasks.value.filter((item) => item.id !== task.id)
    showTeacherToast?.('任务已删除')
    await loadTasks()
  } catch {
    showTeacherToast?.('删除失败，请重试')
  }
}

const gradeTargets = ref<number[]>([])

const handleSelectionChange = (rows: TaskItem[]) => {
  selectedTasks.value = rows
}

const batchDeleteTasks = async () => {
  if (!selectedTasks.value.length) return
  let successCount = 0
  for (const task of selectedTasks.value) {
    try {
      await apiDeleteTask(task.id)
      successCount++
    } catch {
      // continue with next
    }
  }
  showTeacherToast?.(`已批量删除 ${successCount} 项任务`)
  selectedTasks.value = []
  await loadTasks()
}

</script>

<template>
  <div class="sc-page list-page task-page">
    <section v-if="loading || loadError" class="sc-panel" :aria-busy="loading">
      <h1 class="page-title">任务中心</h1>
      <el-skeleton v-if="loading" :rows="7" animated aria-label="正在加载任务" />
      <el-result v-else icon="warning" title="任务加载失败" sub-title="无法获取当前教学范围的任务，请重试。" role="alert">
        <template #extra><el-button type="primary" @click="loadInitialTasks">重新加载</el-button></template>
      </el-result>
    </section>
    <template v-else>
    <ListOverview compact title="任务中心" inline :stats="[
      { label: '即将截止', value: overview.ending, icon: Timer, tone: 'warning' },
      { label: '进行中', value: overview.ongoing, icon: Clock, tone: 'primary' },
      { label: '待发布', value: overview.reviewed, icon: CircleCheck, tone: 'success' },
      { label: '待批改', value: overview.grading, icon: Warning, tone: 'danger' },
    ]">
      <el-button link type="primary" :disabled="loading" @click="loadTasks">刷新任务</el-button>
    </ListOverview>
    <KnowledgeScopeHint v-if="route.query.knowledgeNodeId && selectedKnowledge.length" />
    <ListToolbar v-model="searchKeyword" search-label="任务信息" placeholder="搜索任务名称 / 章节 / 关联内容" @submit="handleSearch">
      <SegmentedControl class="task-groups" variant="task" label="按任务类型查看" :model-value="selectedType ?? 'homework'"
        :options="taskFilters" @update:model-value="selectedType = $event" />
    </ListToolbar>
    <section class="sc-panel list-stack list-records">
      <RecordToolbar label="筛选任务" :active="selectedKnowledge.length + (selectedStatus === '全部' ? 0 : 1)">
        <el-button type="primary" :icon="Plus" @click="openPublishDialog">发布任务</el-button>
        <el-button v-if="selectedTasks.length" plain :icon="Promotion" :disabled="!selectedTasks.every(canPublish)" @click="gradeTargets=selectedTasks.map(row=>row.id)">批量发布成绩</el-button>
        <el-button v-if="selectedTasks.length" plain type="danger" :icon="Delete" @click="confirmDanger(
          `确认删除选中的 ${selectedTasks.length} 项任务吗？删除后无法恢复。`,
          batchDeleteTasks,
          '批量删除任务',
        )">
          批量删除{{ selectedTasks.length ? ` (${selectedTasks.length})` : '' }}
        </el-button>
        <template #filters>
          <KnowledgeTagInput v-model="selectedKnowledge" compact title="匹配任一知识点" />
          <el-select v-model="selectedStatus" aria-label="任务状态">
            <el-option v-for="option in statusOptions" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
          <div class="filter-actions">
            <el-button :icon="Search" @click="handleSearch">搜索</el-button>
            <el-button :icon="Refresh" @click="handleReset">重置</el-button>
          </div>
        </template>
      </RecordToolbar>

      <el-table
        ref="listTable"
        class="list-table task-table"
        height="100%"
        scrollbar-always-on
        :data="pagedTasks"
        row-key="id"
        :empty-text="loading ? '正在加载任务…' : selectedType === '全部' ? '暂无匹配任务' : '暂无匹配的' + typeLabels[selectedType ?? 'homework'] + '任务'"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="40" align="center" />
        <el-table-column label="任务名称" min-width="134">
          <template #default="{ row }">
            <div class="task-title-cell" :class="{condensed:tableWidth < 720}">
              <strong>{{ row.title }}</strong>
              <span v-if="!teaching.classId && tableWidth < 960" :title="row.className">{{row.className.replace(/^Python\s*数据分析\s*·\s*/, '')}}</span>
              <span v-if="tableWidth < 720">{{ getStatusMeta(row.status).label }} · {{ row.statsUnavailable ? '统计暂不可用' : '已交 ' + row.completed + '/' + row.total }}</span>

              <span v-if="tableWidth < 720" :title="row.deadline">{{typeLabel(row.type)}} · {{row.deadline ? row.deadline.slice(5,16)+' 截止' : '无截止时间'}}</span>
              <span v-if="row.related && row.related !== row.title" :title="row.related">{{ row.related }}</span>
              <div class="task-links">
              <span v-if="tableWidth>=720 && selectedType==='全部'">{{ typeLabel(row.type) }}</span>
              <el-popover v-if="associatedKnowledge(row).length" trigger="click" width="245" :content="knowledgeNames(associatedKnowledge(row)).join('、')">
                <template #reference><el-button link type="primary">{{ associatedKnowledge(row).length }} 个知识点</el-button></template>
              </el-popover>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="!teaching.classId && tableWidth >= 960" prop="className" label="教学班 · 学期" min-width="142" show-overflow-tooltip />
        <template v-if="tableWidth >= 720">
        <el-table-column label="起止时间" width="170">
          <template #default="{ row }">
            <div class="task-time">{{ row.startTime || '待设置' }}</div>
            <div class="task-time">至 {{ row.deadline || '待设置' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <span class="status-tag" :class="getStatusMeta(row.status).className">{{ getStatusMeta(row.status).label }}</span>
            <div class="score-note">{{ row.scoreEnabled ? '计入总评' : '不计入总评' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="完成率" min-width="88">
          <template #default="{ row }">
            <span v-if="row.statsUnavailable">统计暂不可用</span>
            <div v-else class="progress-cell">
              <el-progress :percentage="getCompletionRate(row)" :stroke-width="8" :show-text="false" />
              <span>{{ row.completed }}/{{ row.total }}</span>
            </div>
          </template>
        </el-table-column>
        </template>
        <el-table-column label="操作" :width="tableWidth < 720 ? 88 : 226" align="center" fixed="right">
          <template #default="{ row }">
            <div v-if="tableWidth < 720" class="mobile-actions">
              <el-button link type="primary" @click="viewTask(row)">查看提交</el-button>
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-dropdown trigger="click" v-if="canPublish(row) || row.type !== 'exam'">
                <el-button link aria-label="更多任务操作">更多</el-button>
                <template #dropdown><el-dropdown-menu>
                  <el-dropdown-item v-if="canPublish(row)" @click="gradeTargets=[row.id]">发布成绩</el-dropdown-item>
                  <el-dropdown-item v-if="row.type !== 'exam'" @click="confirmRemove(row)">删除任务</el-dropdown-item>
                </el-dropdown-menu></template>
              </el-dropdown>
            </div>
            <div v-else class="table-actions">
              <el-button link type="primary" size="small" @click="viewTask(row)">查看</el-button>
              <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
              <el-button
                v-if="canPublish(row)"
                link type="primary" size="small" :icon="Promotion" @click="gradeTargets = [row.id]"
              >
                发布成绩
              </el-button>
              <el-button v-else-if="row.gradePublished" link type="primary" size="small" :icon="Promotion" disabled>已发布</el-button>
              <el-button v-else link type="primary" size="small" :icon="Promotion" disabled :title="row.statsUnavailable ? '统计暂不可用，请刷新' : '任务结束并完成批改后可发布'">发布成绩</el-button>
              <el-button v-if="row.type !== 'exam'" link type="danger" size="small" @click="confirmRemove(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="list-footer task-pagination">
        <span class="total-text">共 {{ filteredTasks.length }} 条</span>
        <el-config-provider :locale="zhCn">
          <el-pagination
            v-model:current-page="currentPage"
            v-model:page-size="pageSize"
            :pager-count="5"
            :layout="tableWidth < 470 ? 'sizes, prev, next' : filteredTasks.length > pageSize * 5 ? 'sizes, prev, pager, next, jumper' : 'sizes, prev, pager, next'"
            :total="filteredTasks.length"
            :page-sizes="[5, 10, 20, 50]"
          />
        </el-config-provider>
      </div>
    </section>

    </template>
    <el-dialog v-model="publishDialogVisible" :title="composeDialogTitle" :width="isTaskReadOnly?'700px':'820px'" class="editor-dialog task-compose-dialog" :class="{ 'multi-view-editor': !isTaskReadOnly }" :close-on-click-modal="isTaskReadOnly" :close-on-press-escape="!savingTask" :show-close="!savingTask">
      <article class="task-summary" v-if="isTaskReadOnly && activeTask">
        <div class="summary-top"><span>{{typeLabel(activeTask.type)}} · #{{activeTask.id}}</span><el-tag>{{statusMeta[activeTask.status].label}}</el-tag></div>
        <h2>{{activeTask.title}}</h2>
        <p>{{activeTask.className}} · {{activeTask.chapter || '整门课程'}}</p>
        <StatsGrid class="progress-row" v-if="!activeTask.statsUnavailable" :stats="[
          { label:'已完成', value:activeTask.completed, unit:'/ ' + activeTask.total, icon:CircleCheck, tone:'success' },
          { label:'待批改', value:activeTask.pendingReview, icon:Clock, tone:'primary' },
          { label:'已逾期', value:activeTask.overdue, icon:Warning, tone:'danger' },
        ]" />
        <dl>
          <dt>开放时间</dt><dd>{{activeTask.startTime || '立即开放'}} 至 {{activeTask.deadline || '不限时'}}{{activeTask.allowLateSubmit?' · 允许迟交':''}}</dd>
          <dt>计分方式</dt><dd>{{activeTask.scoreEnabled?(activeTask.scoreComponent||'计入总评'):'不计入总评'}}<template v-if="activeTask.maxScore"> · 满分 {{activeTask.maxScore}}</template></dd>
          <dt>知识点</dt><dd>{{knowledgeNames(associatedKnowledge(activeTask)).join('、')||'未关联'}}</dd>
          <template v-if="activeTask.submitMethod"><dt>提交方式</dt><dd>{{['TEXT','FILE'].includes(activeTask.submitMethod)?'文件或文字（原版任务）':activeTask.submitMethod}}</dd></template>
          <template v-if="activeTask.related||selectedPaper"><dt>关联内容</dt><dd>{{activeTask.related||selectedPaper?.title}}</dd></template>
          <dt>任务说明</dt><dd>{{cleanTaskDescription(activeTask.description)||'暂无说明'}}</dd>
        </dl>
      </article>
      <el-button v-if="isTaskReadOnly" class="task-settings" :aria-expanded="fullSettings" link type="primary" @click="fullSettings=!fullSettings">{{fullSettings?'收起完整设置':'查看完整设置'}}</el-button>
      <el-form v-if="!isTaskReadOnly || fullSettings" label-position="top" class="editor-stack task-compose-body" :class="{ 'is-readonly': isTaskReadOnly }"
        :inert="isTaskReadOnly || savingTask" @submit.prevent>
        <SegmentedControl label="任务类型" variant="panel" :options="composeTypes" v-model="taskForm.type" />
        <div class="editor-grid">
          <el-form-item label="任务名称" class="editor-wide">
            <el-input v-model="taskForm.title" :placeholder="'默认使用' + (taskForm.type === 'exam' && selectedPaper?.title || getDefaultTitle())" />
          </el-form-item>
          <el-form-item label="开始时间">
            <el-date-picker popper-class="editor-calendar" v-model="taskStartDateTime" type="datetime" format="YYYY-MM-DD HH:mm:ss"
              value-format="YYYY-MM-DD HH:mm:ss" placeholder="开始时间" />
          </el-form-item>
          <el-form-item v-if="taskForm.type !== 'checkin'" label="截止时间">
            <el-date-picker popper-class="editor-calendar" v-model="taskEndDateTime" type="datetime" format="YYYY-MM-DD HH:mm:ss"
              value-format="YYYY-MM-DD HH:mm:ss" placeholder="截止时间" />
          </el-form-item>
          <el-form-item v-else label="签到限时">
            <div class="duration-row">
              <el-input v-model.number="taskForm.checkinDurationMinutes" inputmode="numeric" aria-label="签到时长" placeholder="例如 10" />
              <el-select v-model="taskForm.checkinDurationUnit" aria-label="签到时长单位">
                <el-option label="分钟" value="分钟" /><el-option label="秒" value="秒" />
              </el-select>
            </div>
          </el-form-item>
          <el-form-item label="关联章节">
            <el-select v-model="taskForm.catalogNodeId" clearable filterable placeholder="整门课程">
              <el-option v-for="option in chapterNodes" :key="option.id" :label="option.title" :value="option.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="目标教学班" required>
            <el-select v-model="taskForm.classIds" multiple collapse-tags collapse-tags-tooltip filterable
              :disabled="composeMode !== 'create'" placeholder="请选择一个或多个教学班">
              <el-option v-for="option in classPublishOptions" :key="option.id" :label="classLabel(option)" :value="option.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="关联知识点" required class="editor-wide">
            <KnowledgeTagInput :model-value="taskForm.knowledgeNodeIds" :chapter-id="taskForm.catalogNodeId"
              :disabled="isTaskReadOnly" @update:model-value="setKnowledge">
              <template #hint>
                <span v-if="['exam', 'reading', 'video'].includes(taskForm.type)">
                  {{ manualKnowledge ? '已手动调整' : '来自试卷或资源，可修改' }}
                </span>
                <el-button v-if="manualKnowledge && suggestedKnowledge.length" link type="primary"
                  @click="appendSuggestions">追加来源知识点</el-button>
              </template>
            </KnowledgeTagInput>
          </el-form-item>
        </div>

        <section class="editor-section editor-grid" aria-label="计分设置">
          <el-form-item label="计分设置">
            <el-switch v-model="taskForm.scoreEnabled" active-text="计入课程成绩" />
          </el-form-item>
          <div class="score-fields">
            <el-form-item v-if="taskForm.scoreEnabled" label="成绩构成">
              <el-select v-model="taskForm.scoreComponent" placeholder="选择成绩构成">
                <el-option v-for="option in gradeComponentOptions" :key="option" :label="option" :value="option" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="taskForm.type !== 'exam'" label="满分">
              <el-input v-model.number="taskForm.maxScore" inputmode="numeric" placeholder="请输入满分" />
            </el-form-item>
          </div>
        </section>

        <div v-if="taskForm.type === 'checkin'" class="editor-grid">
          <el-form-item label="签到地点">
            <el-switch v-model="taskForm.restrictLocation" active-text="限制签到地点" />
          </el-form-item>
          <el-form-item v-if="taskForm.restrictLocation" label="地点或范围">
            <el-input v-model="taskForm.checkinLocation" placeholder="填写签到地点或范围" />
          </el-form-item>
        </div>
        <section v-else-if="taskForm.type === 'exam'" class="editor-section editor-stack">
          <div class="editor-heading">
            <strong>试卷</strong>
            <SegmentedControl label="试卷来源" v-model="taskForm.paperMode"
              :options="[{id:'existing', label:'已有试卷'}, {id:'new', label:'手动创建'}]" />
          </div>
          <div class="editor-grid">
            <el-form-item v-if="taskForm.paperMode === 'existing'" label="已有试卷">
              <el-select v-model="taskForm.paperId" placeholder="从试卷管理中选择已创建试卷">
                <el-option v-for="paper in paperOptionsForCourse" :key="paper.id" :label="`${paper.title} · ${paper.questionCount}题 · ${paper.totalScore}分`" :value="paper.id" />
              </el-select>
              <p v-if="selectedPaper" class="editor-hint">试卷满分 {{ selectedPaper.totalScore }} 分</p>
              <p v-if="!paperOptionsForCourse.length" class="editor-hint">暂无可用试卷</p>
            </el-form-item>
            <el-form-item v-else label="手动创建试卷">
              <el-button type="primary" :icon="Plus" @click="openComposePaper">去手动组卷</el-button>
            </el-form-item>
            <el-form-item label="考试限时（分钟）">
              <el-input-number v-model="taskForm.examLimitMinutes" :min="1" :max="1440" :precision="0" />
            </el-form-item>
          </div>
        </section>
        <template v-else>
          <section v-if="taskForm.type === 'homework'" class="editor-section editor-grid">
            <el-form-item label="作业要求" class="editor-wide">
              <el-input v-model="taskForm.description" type="textarea" :rows="2" resize="vertical" placeholder="填写作业要求，或在下方上传附件" />
            </el-form-item>
            <el-form-item label="接受的作答方式">
              <el-checkbox-group v-model="taskForm.submissionModes" :min="1" aria-label="作答方式">
                <el-checkbox value="file">上传文件</el-checkbox><el-checkbox value="text">填写文字</el-checkbox>
              </el-checkbox-group>
            </el-form-item>
            <el-form-item label="截止后提交">
              <el-switch v-model="allowLateHomework" active-text="允许迟交" inactive-text="按时提交" aria-label="允许迟交" />
            </el-form-item>
            <GradingRubric v-if="gradingRubric" class="editor-wide editor-section" v-model="gradingRubric" />
          </section>
          <section class="editor-section editor-stack">
            <div class="editor-heading">
              <strong>{{ taskForm.type === 'homework' ? '任务附件' : '任务资源' }}</strong>
              <SegmentedControl label="资源来源" v-model="taskForm.resourceMode"
                :options="[{id:'center', label:'教学资源'}, {id:'upload', label:'手动上传'}]" />
            </div>
            <template v-if="taskForm.resourceMode === 'center'">
              <el-input v-model="taskForm.resourceKeyword" placeholder="检索文件名 / 教学班 / 知识点" :prefix-icon="Search" clearable />
              <el-checkbox-group v-if="filteredResourceList.length" v-model="taskForm.resourceIds" class="resource-mini-list">
                <el-checkbox v-for="resource in filteredResourceList" :key="resource.id" class="resource-mini-item" :value="resource.id">
                  <strong>{{ resource.title }}</strong>
                  <span>{{ [resource.sourceClass, getResourceKnowledgeText(resource.knowledgeNodeIds)].filter(Boolean).join(' · ') }}</span>
                </el-checkbox>
              </el-checkbox-group>
              <div v-else class="resource-empty-state">本章暂无匹配资源</div>
            </template>
            <el-upload v-else :key="taskForm.type" drag :auto-upload="false" :limit="1" :show-file-list="false"
              :on-change="taskForm.type === 'homework' ? handleTaskHomeworkUploadChange : handleTaskResourceUploadChange">
              <div class="task-upload-drop">
                <el-icon><Upload /></el-icon>
                <strong>{{ (taskForm.type === 'homework' ? taskForm.homeworkAttachment : taskForm.uploadName) || '拖放或点击选择文件' }}</strong>
                <span class="editor-hint">{{ uploadHint[taskForm.type] }}</span>
              </div>
            </el-upload>
            <div v-if="taskForm.type !== 'homework'" class="editor-grid">
              <el-form-item v-if="taskForm.type === 'video'" label="观看要求">
                <el-switch v-model="taskForm.requireFullWatch" active-text="要求完整观看" inactive-text="按累计时长完成" aria-label="要求完整观看" />
              </el-form-item>
              <el-form-item v-if="taskForm.type === 'reading' || !taskForm.requireFullWatch" label="完成时长">
                <div class="duration-row">
                  <el-input v-model.number="taskForm.completionDuration" inputmode="numeric" aria-label="完成时长" placeholder="请输入时长" />
                  <el-select v-model="taskForm.completionDurationUnit" aria-label="完成时长单位">
                    <el-option label="分钟" value="分钟" /><el-option label="秒" value="秒" />
                  </el-select>
                </div>
              </el-form-item>
              <el-form-item v-if="taskForm.type === 'video' && composeMode === 'create'" label="自动提交阈值（%）">
                <el-input-number v-model="videoThreshold" :min="1" :max="100" :precision="0" />
                <p class="editor-hint">所有视频达标后自动提交</p>
              </el-form-item>
            </div>
          </section>
        </template>
      </el-form>
      <template #footer>
        <div v-if="composeMode === 'create'" class="dialog-actions"><el-button :disabled="savingTask" @click="publishDialogVisible = false">取消</el-button><el-button type="primary" :loading="savingTask" @click="publishTask">发布</el-button></div>
        <div v-else-if="composeMode === 'detail'" class="dialog-actions"><el-button @click="publishDialogVisible = false">关闭</el-button><el-button v-if="activeTask && activeTask.statusCode!=='DRAFT'" type="primary" plain @click="viewTask(activeTask)">查看提交</el-button><el-button v-if="activeTask?.type !== 'exam'" type="primary" :icon="Edit" @click="startTaskEdit">修改</el-button></div>
        <div v-else class="dialog-actions"><el-button :disabled="savingTask" @click="cancelTaskEdit">取消修改</el-button><el-button type="primary" :loading="savingTask" @click="saveTaskEdit">保存</el-button></div>
      </template>
    </el-dialog>
    <PublishGrades v-model="gradeTargets" @published="loadTasks"/>
  </div>
</template>

<style scoped>
.mobile-actions { display:grid; justify-items:center; gap:4px }
.mobile-actions .el-button { margin:0; font-size:13px; padding:4px 0 }
.task-links{display:flex;align-items:center;flex-wrap:wrap;gap:6px}
.task-links:empty{display:none}
.task-title-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.task-title-cell.condensed{gap:2px;line-height:1.5}
.task-title-cell.condensed strong{font-size:14px;overflow-wrap:anywhere}
.task-title-cell.condensed span{white-space:normal;font-size:12px}
.task-title-cell .el-button { align-self: flex-start }
.task-title-cell strong {
  color: #20363e;
  font-size: 15px;
}

.task-title-cell span, .task-title-cell details {
  color: #546971;
  font-size: 13px;
}
.task-title-cell span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.task-title-cell summary { cursor: pointer; width: fit-content; color: var(--el-color-primary) }
.task-title-cell summary:hover { text-decoration: underline }

.task-time { font-size: 13px; white-space: nowrap }
.status-tag {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 60px;
  height: 24px;
  padding: 0 8px;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 600;
}

.status-draft { background: #f1f5f9; color: #64748b; }
.status-published { background: #eaf7f5; color: #147c73; }
.status-ending { background: #fff7ed; color: #c2410c; }
.status-grading { background: #eff6ff; color: #1d4ed8; }
.status-reviewed { background: #fff5e7; color: #b76a08; }
.status-ended { background: #f1f5f9; color: #475569; }

.score-note { font-size: 12px; color: #637083 }

.progress-cell {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
}

.progress-cell span {
  color: #64748b;
  font-size: 12px;
}

.review-count {
  color: #c2410c;
}




.dialog-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 10px }
.duration-row, .score-fields {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 96px;
  gap: 10px;
  width: 100%;
}
.score-fields > :only-child { grid-column: 1 / -1 }
.score-fields:empty { display: none }
.task-upload-drop { display: grid; justify-items: center; gap: 6px }
.task-upload-drop .el-icon { font-size: 30px; color: var(--el-color-primary) }
.task-upload-drop strong { font-size: 14px; font-weight: 500; min-width: 0 }

.resource-mini-list {
  display: grid;
  gap: 10px;
  max-height: 220px;
  overflow: auto;
  padding-right: 4px;
}

.resource-mini-list::-webkit-scrollbar {
  width: 6px;
}

.resource-mini-list::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: #cbd5e1;
}

.resource-mini-item {
  height: auto;
  white-space: normal;
  min-height: 58px;
  margin-right: 0;
  padding: 10px 12px;
  border: 1px solid #e2e8f0;
  border-radius: 7px;
  background: #ffffff;
}

.resource-mini-item:hover {
  border-color: var(--el-color-primary);
  background: #f5f9f8;
}

.resource-mini-item :deep(.el-checkbox__label) {
  display: grid;
  gap: 4px;
  width: 100%;
  min-width: 0;
}

.resource-mini-item strong {
  color: #20363e;
  font-size: 14px;
  line-height: 1.3;
}

.resource-mini-item span,
.resource-empty-state {
  color: #64748b;
  font-size: 13px;
}

.resource-empty-state {
  padding: 18px;
  border: 1px dashed #cbd5e1;
  border-radius: 7px;
  background: #f5f9f8;
  text-align: center;
}

.submission-master-detail {
  display: grid;
  grid-template-columns: 310px minmax(0, 1fr);
  gap: 16px;
  height: min(68vh, 700px);
  min-height: 540px;
  overflow: hidden;
}

.submission-student-panel,
.submission-content-panel {
  min-width: 0;
  border: 1px solid #e4ebf4;
  border-radius: 8px;
  background: #ffffff;
}

.submission-student-panel {
  display: grid;
  grid-template-rows: auto minmax(0, 1fr);
  overflow: hidden;
}

.submission-list-head,
.submission-profile-head,
.submission-section-head,
.submission-score-section {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.submission-list-head {
  padding: 18px;
  border-bottom: 1px solid #edf1f7;
}

.submission-list-head h3,
.submission-profile-head h3,
.submission-work-section h4,
.submission-score-section h4 {
  margin: 0;
  color: #20363e;
}

.submission-list-head h3 {
  margin-bottom: 5px;
  font-size: 16px;
}

.submission-list-head span,
.submission-list-head > strong,
.submission-profile-head p,
.submission-profile-head > div > span,
.submission-section-head span,
.submission-score-section span {
  color: #64748b;
  font-size: 12px;
}

.submission-student-list {
  display: grid;
  grid-auto-rows: max-content;
  gap: 8px;
  padding: 10px;
  overflow-y: auto;
}

.submission-student-item {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
  width: 100%;
  min-height: 66px;
  padding: 10px 12px;
  border: 1px solid #edf2f7;
  border-radius: 8px;
  background: #fbfdff;
  text-align: left;
  cursor: pointer;
  transition: background 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease;
}

.submission-student-item:hover,
.submission-student-item.active {
  border-color: var(--el-color-primary);
  background: #f0fbf9;
  box-shadow: 0 6px 16px rgba(47, 184, 170, 0.1);
}

.submission-student-main {
  display: grid;
  gap: 6px;
  min-width: 0;
}

.submission-student-main strong,
.submission-student-main em {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.submission-student-main strong {
  color: #20363e;
  font-size: 15px;
}

.submission-student-main em {
  color: #64748b;
  font-size: 12px;
  font-style: normal;
}

.submission-status {
  display: inline-flex;
  min-width: 56px;
  min-height: 26px;
  align-items: center;
  justify-content: center;
  padding: 0 8px;
  border-radius: 5px;
  font-size: 12px;
  font-weight: 700;
}

.submission-status.large {
  min-width: 68px;
  min-height: 30px;
}

.submission-status.is-submitted { background: #e8f8f5; color: #16867c; }
.submission-status.is-late { background: #fff5e7; color: #b76a08; }
.submission-status.is-missing { background: #f1f5f9; color: #64748b; }

.submission-content-panel {
  display: grid;
  grid-auto-rows: max-content;
  gap: 18px;
  padding: 22px;
  overflow-y: auto;
}

.submission-profile-head {
  align-items: flex-start;
  padding-bottom: 18px;
  border-bottom: 1px solid #edf1f7;
}

.submission-profile-head h3 {
  margin: 5px 0;
  font-size: 21px;
}

.submission-profile-head p {
  margin: 0;
}

.submission-summary-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.submission-summary-grid p {
  display: grid;
  gap: 7px;
  min-height: 74px;
  margin: 0;
  padding: 13px 14px;
  border: 1px solid #e7edf5;
  border-radius: 7px;
  background: #f5f9f8;
}

.submission-summary-grid span {
  color: #64748b;
  font-size: 12px;
}

.submission-summary-grid strong {
  overflow-wrap: anywhere;
  color: #20363e;
  font-size: 14px;
  line-height: 1.5;
}

.submission-work-section,
.submission-score-section {
  padding: 18px;
  border: 1px solid #e4ebf4;
  border-radius: 8px;
  background: #ffffff;
}

.submission-section-head {
  align-items: flex-start;
}

.submission-section-head h4,
.submission-score-section h4 {
  margin-bottom: 5px;
  font-size: 16px;
}

.submission-section-head :deep(.el-icon) {
  color: var(--el-color-primary);
  font-size: 26px;
}

.submission-work-content {
  min-height: 90px;
  margin: 18px 0;
  padding: 16px;
  border-radius: 12px;
  background: #f5f9f8;
  color: #334155;
  line-height: 1.8;
}

.submission-file-list {
  display: grid;
  gap: 10px;
}

.submission-file-item,
.submission-file-item > span,
.submission-score-control,
.submission-progress-detail {
  display: flex;
  align-items: center;
}

.submission-file-item {
  justify-content: space-between;
  gap: 12px;
  min-height: 54px;
  padding: 8px 10px 8px 14px;
  border: 1px solid #e3eaf3;
  border-radius: 7px;
  background: #fbfdff;
}

.submission-file-item > span {
  gap: 9px;
  min-width: 0;
}

.submission-file-item strong {
  overflow: hidden;
  color: #334155;
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.submission-progress-detail {
  gap: 16px;
}

.submission-progress-detail :deep(.el-progress) {
  flex: 1;
}

.submission-progress-detail > span {
  color: #64748b;
  font-size: 13px;
}

.submission-score-control {
  gap: 10px;
}

.submission-score-control > span {
  font-size: 14px;
}

.task-summary{line-height:1.65;overflow-wrap:anywhere;color:#3e585c}.summary-top{display:flex;align-items:center;justify-content:space-between}
.task-summary h2{font-size:22px;color:#1d2129;margin:5px 0}.task-summary p{margin:0}
.task-summary dl{display:grid;grid-template-columns:76px minmax(0,1fr);gap:12px 10px;margin:16px 0}
.task-summary dt{color:#637083}.task-summary dd{margin:0;white-space:pre-wrap}
.progress-row { margin:16px 0; display:grid; grid-template-columns:repeat(auto-fit,minmax(132px,1fr)); line-height:normal }
.task-settings.el-button { padding-inline:0; margin-bottom:12px }
.task-compose-body.is-readonly :deep(:is(.el-select__wrapper,.el-input__wrapper,.el-textarea__inner)) { background: #f7f8fa }
:global(.task-publish-check .el-message-box__message p){white-space:pre-line;line-height:1.9;overflow-wrap:anywhere}
@media(max-width:600px){.task-summary h2{font-size:18px}}
</style>

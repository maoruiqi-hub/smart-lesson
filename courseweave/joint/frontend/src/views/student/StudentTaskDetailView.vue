<script setup lang="ts">
import TaskDetailHeader from '../../components/shared/TaskDetailHeader.vue'
import { showStudentFileName } from '../../utils/studentFileLabel'
import StudyPlayer from '../../components/video/StudyPlayer.vue'
import { useUserStore } from '../../stores/user'
import { studentScope } from '../../stores/studentClass'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter, onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { attachmentWarning, formatHint } from '../../utils/attachmentCheck'
import {
  Check,
  Document,
  UploadFilled,
} from '@element-plus/icons-vue'
import { getTaskDetail, listTaskSubmissions, submitTask, type TaskSubmission } from '../../api/tasks'
import { getResourceDetail, getResourcePreview, uploadFile, type CourseResource, type ResourcePreview } from '../../api/resources'
import { getStudentTasks, type StudentTaskSummary } from '../../api/student'
import type { LearningTask } from '../../api/tasks'

type TaskStatus = 'pending' | 'progress' | 'submitted' | 'done' | 'overdue'

interface DisplayTask {
  id: number
  title: string
  taskType: string
  status: TaskStatus
  deadline: string
  score?: number
  summary: string
  requirements: string[]
  resources: Array<{ title: string; type: string; size: string }>
  attachments: Array<{ title: string; meta: string }>
  submitMethod: string
  totalScore: number
  allowLateSubmit: boolean
}

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const task = ref<LearningTask | null>(null)
const studentTask = ref<StudentTaskSummary | null>(null)
const currentSubmission = ref<TaskSubmission | null>(null)
const submitting = ref(false)
const submitText = ref('')
const uploadInputRef = ref<HTMLInputElement | null>(null)
const uploadingFile = ref(false)
const checkingFile = ref(false)
const uploadedFile = ref<{ fileUrl: string; fileName: string; fileSize: number; mimeType: string } | null>(null)
const linkedResources = ref<CourseResource[]>([])

const taskMetaPattern = /<!--TASK_META:[\s\S]*?-->/g

function cleanTaskDescription(description?: string | null) {
  return (description || '').replace(taskMetaPattern, '').trim()
}

async function fetchTask() {
  const id = Number(route.params.id)
  if (!id) return
  loading.value = true
  try {
    const taskRes = await getStudentTasks(studentScope.classId)
    studentTask.value = taskRes.data.find(item => item.id === id) ?? null
    if (studentTask.value?.taskType === 'EXAM') {
      await router.replace('/student/tasks/' + id + '/quiz')
      return
    }
    const res = await getTaskDetail(id)
    if (Number(res.data.classId) !== studentScope.classId) {
      await router.replace('/student/tasks')
      return
    }
    task.value = res.data
    await loadTaskResources(res.data)
    await loadCurrentSubmission(id)
  } catch {
    // handled by interceptor
  } finally {
    loading.value = false
  }
}

async function loadCurrentSubmission(taskId: number) {
  const studentId = getCurrentStudentId()
  if (!studentId) {
    currentSubmission.value = null
    return
  }
  try {
    const res = await listTaskSubmissions(taskId)
    currentSubmission.value = res.data?.[0] || null
  } catch {
    currentSubmission.value = null
  }
}

const editingSubmission = ref(false)
const acceptsText=computed(()=>task.value?.submitMethod!=='仅上传文件')
const acceptsFile=computed(()=>task.value?.submitMethod!=='仅填写文字')
const nowMs=ref(Date.now())
let clock:number
onMounted(()=>{clock=window.setInterval(()=>{nowMs.value=Date.now()},10000)})
onUnmounted(()=>window.clearInterval(clock))
const lockedReason=computed(()=>{
  const t=task.value
  if(!t)return ''
  if(t.status!=='PUBLISHED')return '任务已结束，不能再提交'
  if(t.startAt && Date.parse(t.startAt)>nowMs.value)return '尚未开放 · '+t.startAt.replace('T',' ').slice(0,16)+' 开始'
  if(t.deadlineAt && Date.parse(t.deadlineAt)<nowMs.value && !t.allowLateSubmit)return '已过截止时间，老师未开放补交'
  return ''
})
const unsaved=computed(()=>!!(uploadedFile.value || submitText.value.trim() || uploadingFile.value))
function beforeUnload(event:BeforeUnloadEvent){
  if(unsaved.value || submitting.value){event.preventDefault();event.returnValue=''}
}
onMounted(()=>window.addEventListener('beforeunload',beforeUnload))
onUnmounted(()=>window.removeEventListener('beforeunload',beforeUnload))
async function canDiscard(){
  if(submitting.value||uploadingFile.value){ElMessage.info('操作还在进行中，请稍候');return false}
  if(!unsaved.value)return true
  return ElMessageBox.confirm('这次填写的内容和选择的附件尚未提交，离开会丢失本次修改。','放弃未提交的内容？',{
    confirmButtonText:'放弃修改',cancelButtonText:'继续填写',closeOnClickModal:false
  }).then(()=>true,()=>false)
}
onBeforeRouteLeave(canDiscard)
async function cancelEdit(){
  if(!await canDiscard())return
  editingSubmission.value=false
  submitText.value=''
  uploadedFile.value=null
}
const canResubmit = computed(() => taskMode.value==='homework' && !lockedReason.value)

const currentTask = computed<DisplayTask | null>(() => {
  if (!task.value) return null
  const t = task.value
  const summary = cleanTaskDescription(t.description)
  const now = new Date(nowMs.value)
  const start = t.startAt ? new Date(t.startAt) : null
  const deadline = t.deadlineAt ? new Date(t.deadlineAt) : null
  const studentStatus = studentTask.value?.studentStatus
  let status: TaskStatus = 'pending'
  if (studentStatus === 'GRADED' || t.status === 'CLOSED' || t.status === 'GRADED') {
    status = 'done'
  } else if (studentStatus === 'SUBMITTED') {
    status = 'submitted'
  } else if (studentStatus === 'OVERDUE' || (deadline && deadline < now)) {
    status = 'overdue'
  } else if (!start || start <= now) {
    status = 'progress'
  }

  const requirements = summary
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)

  return {
    id: t.id,
    title: t.taskTitle,
    taskType: t.taskType,
    status,
    deadline: t.deadlineAt ? t.deadlineAt.replace('T', ' ').substring(0, 16) : '无截止日期',
    summary: summary || '暂无任务说明',
    requirements: requirements.length > 0 ? requirements : ['请按照教师要求完成任务'],
    resources: [],
    attachments: [],
    submitMethod: t.submitMethod,
    totalScore: t.totalScore,
    allowLateSubmit: t.allowLateSubmit,
  }
})
const taskMode = computed(() => {
  const type = task.value?.taskType?.toUpperCase() || ''
  if (type === 'EXAM' || type === 'QUIZ') return 'exam'
  if (type === 'CHECKIN' || type === 'SIGNIN' || type === 'SIGN' || type === 'ATTENDANCE') return 'checkin'
  if (type === 'VIDEO') return 'video'
  if (type === 'READING') return 'reading'
  return 'homework'
})

const sideTitle = computed(() => {
  if (taskMode.value === 'checkin') return '签到确认'
  if (taskMode.value === 'reading') return '阅读完成'
  if (taskMode.value === 'video') return '视频学习'
  if (taskMode.value === 'exam') return '测验入口'
  return '提交作业'
})

const primaryActionLabel = computed(() => {
  if (submitting.value) return '提交中…'
  if (!editingSubmission.value && currentSubmission.value) return '已提交'
  if (lockedReason.value)return '暂不可提交'
  if (editingSubmission.value) return '确认重新提交'
  if (taskMode.value === 'homework') return '提交作业'
  if (taskMode.value === 'checkin') return '确认签到'
  if (taskMode.value === 'reading') return '确认已读'
  if (taskMode.value === 'video') return '确认已观看'
  return currentTask.value ? statusMeta[currentTask.value.status].action : '提交'
})

const selectedVideo = ref<number>()
const taskVideos = computed(() => linkedResources.value.filter(resource => resource.resourceType === 'VIDEO'))
const currentVideo = computed(() => taskVideos.value.find(v => v.id === selectedVideo.value) ?? taskVideos.value[0])
const resourcePreviewVisible = ref(false)
const activePreviewResource = ref<CourseResource | null>(null)
const resourcePreviewLoading = ref(false)
const resourcePreviewData = ref<ResourcePreview | null>(null)
const resourcePreviewError = ref('')

const activePreviewResourceUrl = computed(() => resolveResourceUrl(activePreviewResource.value?.fileUrl))

function isOfficeCourseResource(resource?: CourseResource | null) {
  if (!resource) return false
  return ['PPT', 'DOC'].includes(resource.resourceType) || /\.(docx?|pptx?)$/i.test(resource.fileName || '')
}

function isPdfCourseResource(resource?: CourseResource | null) {
  if (!resource) return false
  return resource.resourceType === 'PDF' || resource.mimeType === 'application/pdf' || /\.pdf$/i.test(resource.fileName || '')
}

function isImageCourseResource(resource?: CourseResource | null) {
  if (!resource) return false
  return resource.resourceType === 'IMAGE' || resource.mimeType?.startsWith('image/') || /\.(png|jpe?g|gif|webp|bmp)$/i.test(resource.fileName || '')
}

function isTextCourseResource(resource?: CourseResource | null) {
  if (!resource) return false
  return resource.resourceType === 'CODE' || resource.mimeType?.startsWith('text/') || /\.(txt|md|java|py|js|ts|css|html|json|xml)$/i.test(resource.fileName || '')
}

function isVideoCourseResource(resource?: CourseResource | null) {
  if (!resource) return false
  return resource.resourceType === 'VIDEO' || resource.mimeType?.startsWith('video/') || /\.(mp4|webm|mov)$/i.test(resource.fileName || '')
}

const canRenderPreviewFrame = computed(() => !!activePreviewResourceUrl.value && (isPdfCourseResource(activePreviewResource.value) || isTextCourseResource(activePreviewResource.value)))
const canRenderPreviewOffice = computed(() => !!resourcePreviewData.value && ['DOCX', 'PPTX'].includes(resourcePreviewData.value.previewType))

const resourcePreviewMessage = computed(() => {
  const resource = activePreviewResource.value
  if (!resource?.fileUrl) return '该资源暂未上传文件'
  if (resourcePreviewLoading.value) return '正在生成 Office 在线预览'
  if (resourcePreviewError.value) return resourcePreviewError.value
  if (isOfficeCourseResource(resource)) return resourcePreviewData.value?.message || '当前 Office 文件暂无可渲染内容，可下载查看'
  return '当前资源暂不支持内嵌预览，可下载查看'
})

async function loadCourseResourceOfficePreview(resource = activePreviewResource.value) {
  resourcePreviewData.value = null
  resourcePreviewError.value = ''
  if (!resource || !isOfficeCourseResource(resource)) return
  resourcePreviewLoading.value = true
  try {
    const res = await getResourcePreview(resource.id)
    resourcePreviewData.value = res.data
    if (!['DOCX', 'PPTX'].includes(res.data.previewType)) {
      resourcePreviewError.value = res.data.message || '当前 Office 文件暂无可渲染内容，可下载查看'
    }
  } catch {
    resourcePreviewError.value = 'Office 在线预览生成失败，请下载查看'
  } finally {
    resourcePreviewLoading.value = false
  }
}


function openActivePreviewOriginal() {
  if (!activePreviewResourceUrl.value) return
  window.open(activePreviewResourceUrl.value, '_blank', 'noreferrer')
}
function openLinkedResourcePreview(resource: CourseResource) {
  activePreviewResource.value = resource
  resourcePreviewData.value = null
  resourcePreviewError.value = ''
  resourcePreviewVisible.value = true
  void loadCourseResourceOfficePreview(resource)
}

function parseTaskResourceIds(raw?: string | null) {
  if (!raw) return []
  try {
    const value = JSON.parse(raw)
    if (Array.isArray(value)) {
      return value.map((item) => Number(item)).filter(Number.isFinite)
    }
  } catch {
    return raw.split(',').map((item) => Number(item.trim())).filter(Number.isFinite)
  }
  return []
}

async function loadTaskResources(taskData: LearningTask) {
  const ids = parseTaskResourceIds(taskData.resourceIdsJson)
  if (!ids.length) {
    linkedResources.value = []
    return
  }
  const results = await Promise.allSettled(ids.map((id) => getResourceDetail(id)))
  linkedResources.value = results
    .filter((result): result is PromiseFulfilledResult<{ code: number; data: CourseResource }> => result.status === 'fulfilled')
    .map((result) => result.value.data)
}

function resolveResourceUrl(url?: string) {
  if (!url) return ''
  if (/^(blob:|data:|https?:\/\/)/i.test(url)) return url
  const normalizedUrl = url.startsWith('/') ? url : `/${url}`
  const apiBase = import.meta.env.VITE_API_BASE_URL || ''
  const uploadBase = apiBase || ''
  if (normalizedUrl.startsWith('/uploads/')) return `${uploadBase.replace(/\/$/, '')}${normalizedUrl}`
  return apiBase ? `${apiBase.replace(/\/$/, '')}${normalizedUrl}` : normalizedUrl
}

function resourceTitle(resource: CourseResource) {
  return resource.resourceTitle || resource.fileName || `资源 #${resource.id}`
}

function resourceTypeName(resource: CourseResource) {
  const typeMap: Record<string, string> = {
    VIDEO: '视频资源',
    PDF: 'PDF 文档',
    PPT: '课件',
    DOC: '文档',
    IMAGE: '图片',
  }
  return typeMap[resource.resourceType] || resource.resourceType || '课程资源'
}

const taskAttachments = computed(() => linkedResources.value.filter((resource) => {
  if (taskMode.value === 'video' && resource.resourceType === 'VIDEO') return false
  return true
}))
function buildSubmitText() {
  const text = submitText.value.trim()
  const now = new Date().toLocaleString()
  if (taskMode.value === 'checkin') return text || `已签到，签到时间：${now}`
  if (taskMode.value === 'reading') return text || '已完成阅读任务'
  if (taskMode.value === 'video') return text || '已完成视频观看任务'
  return text || undefined
}
const statusMeta = {
  pending: { label: '待完成', className: 'warning', action: '提交作业' },
  progress: { label: '进行中', className: 'primary', action: '继续作答' },
  submitted: { label: '已提交', className: 'primary', action: '查看提交' },
  done: { label: '已完成', className: 'success', action: '查看批阅' },
  overdue: { label: '已逾期', className: 'danger', action: '申请补交' },
}

const isSubmitDisabled = computed(() =>
  submitting.value || uploadingFile.value || !!lockedReason.value || (!editingSubmission.value && (currentTask.value?.status === 'submitted' || currentTask.value?.status === 'done'))
)

function getCurrentStudentId() {
  return useUserStore().state.user?.id
}

function formatFileSize(bytes: number) {
  if (!bytes) return ''
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

function openFilePicker() {
  uploadInputRef.value?.click()
}

async function handleFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return

  input.value = ''
  if (!file.size) return ElMessage.warning('附件为空，请重新选择文件')
  uploadingFile.value = true
  checkingFile.value = true
  try {
    const prefix = await file.slice(0, 65536).arrayBuffer().catch(() => null)
    if (!prefix) return ElMessage.warning('附件读取失败，请重新选择')
    const warning = [
      formatHint(file.name, currentTask.value?.summary || ''),
      attachmentWarning(file.name, new Uint8Array(prefix), prefix.byteLength < file.size)
    ].filter(Boolean).join(' ')
    if (warning) {
      const proceed = await ElMessageBox.confirm(file.name + ' · ' + warning, '上传前核对', {
        type:'warning', confirmButtonText:'仍然上传', cancelButtonText:'取消上传', autofocus:false,
      }).then(()=>true,()=>false)
      if (!proceed) return
    }
    checkingFile.value = false
    const res = await uploadFile(file)
    uploadedFile.value = res.data
    ElMessage.success('文件上传成功')
  } catch {
    // handled by interceptor
  } finally {
    checkingFile.value = false
    uploadingFile.value = false
  }
}

function removeUploadedFile() {
  uploadedFile.value = null
}

function formatSubmittedTime(value: string) {
  if (!value) return ''
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  return d.toLocaleString('zh-CN')
}

function enableResubmit() {
  if (!canResubmit.value) return
  submitText.value=acceptsText.value ? currentSubmission.value?.submitText || '' : ''
  uploadedFile.value=null
  editingSubmission.value=true
}
async function handleSubmit() {
  if (!task.value) return
  if (taskMode.value === 'exam') return
  if (isSubmitDisabled.value) {
    ElMessage.info(lockedReason.value||'任务已提交，无需重复提交')
    return
  }
  if (taskMode.value === 'homework' && !submitText.value.trim() && !uploadedFile.value) {
    ElMessage.warning(!acceptsFile.value?'请填写作答内容':!acceptsText.value?'请上传作业附件':'请上传文件或填写提交内容')
    return
  }

  const studentId = getCurrentStudentId()
  if (!studentId) {
    ElMessage.warning('请先登录后再提交')
    return
  }

  if(editingSubmission.value){
    const remove = currentSubmission.value?.submitFileUrl && !uploadedFile.value
    if(!await ElMessageBox.confirm(remove?'本次未选择附件，提交后原附件将被移除。':'新内容将替换上次提交，请确认已核对。','确认重新提交？',
        {confirmButtonText:'替换上次提交',cancelButtonText:'返回检查',closeOnClickModal:false}).then(()=>true,()=>false))return
  }
  submitting.value = true
  try {
    await submitTask(task.value.id, {
      studentId,
      submitText: buildSubmitText(),
      submitFileUrl: uploadedFile.value?.fileUrl,
      submitFileName: uploadedFile.value?.fileName,
    })
    editingSubmission.value=false
    ElMessage.success('提交成功')
    submitText.value = ''
    uploadedFile.value = null
    await fetchTask()
  } catch {
    // handled by interceptor
  } finally {
    submitting.value = false
  }
}
onMounted(fetchTask)
</script>

<template>
  <section v-if="loading" class="task-detail-page">
    <TaskDetailHeader back-label="返回任务中心" back-to="/student/tasks">
      <div style="padding: 40px 0; text-align: center; color: var(--text-secondary);">
        <p>加载中...</p>
      </div>
    </TaskDetailHeader>
  </section>

  <section v-else-if="currentTask" class="task-detail-page">
    <TaskDetailHeader back-label="返回任务中心" back-to="/student/tasks"
      :title="currentTask.title" :status="statusMeta[currentTask.status].label" :tone="statusMeta[currentTask.status].className"
      :kind="currentTask.taskType" :deadline="currentTask.deadline" :score="currentTask.totalScore"
      :unscored="!!task?.videoThreshold && task.scoreComponent===''" :allow-late="currentTask.allowLateSubmit" />

    <div class="detail-grid" :class="{ 'video-grid':taskMode==='video' }">
      <main class="detail-main">
        <article class="detail-card content-card">
          <div class="card-title">
            <el-icon><Document /></el-icon>
            <h2>任务说明</h2>
          </div>
          <p v-if="currentTask.requirements.length < 2" class="summary">{{ currentTask.summary }}</p>
          <ul v-else class="requirement-list">
            <li v-for="item in currentTask.requirements" :key="item">
              <span class="dot"></span>
              {{ item }}
            </li>
          </ul>
          <section v-if="taskAttachments.length" class="task-attachment-section">
            <h3>任务附件</h3>
            <div class="task-attachment-list">
              <button v-for="resource in taskAttachments" :key="resource.id" class="task-attachment-card" type="button" @click="openLinkedResourcePreview(resource)">
                <el-icon><Document /></el-icon>
                <span><strong>{{ resourceTitle(resource) }}</strong><em>{{ resourceTypeName(resource) }} · {{ formatFileSize(resource.fileSize) }}</em></span>
              </button>
            </div>
          </section>
        </article>
      </main>

      <aside class="detail-side">
        <article class="detail-card submit-card">
          <div class="card-title">
            <el-icon><UploadFilled /></el-icon>
            <h2>{{ taskMode==='homework' && currentSubmission&&!editingSubmission?'我的提交':sideTitle }}</h2>
          </div>

          <p v-if="lockedReason&&!currentSubmission" class="task-notice">{{lockedReason}}</p>
          <template v-if="taskMode === 'exam'">
            <div class="task-action-panel">
              <strong>进入测验后按试卷要求作答</strong>
              <span>提交后需等待教师发布成绩，成绩发布前不计入成绩分析。</span>
            </div>
            <RouterLink class="primary-action primary-link primary" :to="`/student/tasks/${currentTask.id}/quiz`">
              进入测验
            </RouterLink>
          </template>

          <template v-else-if="taskMode === 'checkin'">
            <div class="task-action-panel">
              <strong>当前任务为签到</strong>
              <span>点击确认后会记录你的签到提交时间。</span>
            </div>
            <button class="primary-action success" type="button" :disabled="isSubmitDisabled" @click="handleSubmit">
              {{ primaryActionLabel }}
            </button>
          </template>

          <template v-else-if="taskMode === 'reading'">
            <div class="linked-resource-list">
              <button
                v-for="resource in linkedResources"
                :key="resource.id"
                class="linked-resource-card"
                type="button"
                @click="openLinkedResourcePreview(resource)"
              >
                <strong>{{ resourceTitle(resource) }}</strong>
                <span>{{ resourceTypeName(resource) }} · {{ formatFileSize(resource.fileSize) }}</span>
              </button>
              <div v-if="!linkedResources.length" class="task-action-panel">
                <strong>暂无关联资源</strong>
                <span>请按教师在任务说明中的要求完成阅读。</span>
              </div>
            </div>
            <el-input v-model="submitText" type="textarea" :rows="3" placeholder="可填写阅读备注（选填）" />
            <button class="primary-action success" type="button" :disabled="isSubmitDisabled" @click="handleSubmit">
              {{ primaryActionLabel }}
            </button>
          </template>

          <template v-else-if="taskMode === 'video'">
            <StudyPlayer v-if="currentVideo" :class-id="studentScope.classId" :asset="'RESOURCE:'+currentVideo.id" :task-id="task?.id"
              @completed="task && loadCurrentSubmission(task.id)" />
            <div v-else class="task-action-panel">
              <strong>暂无可播放视频</strong>
              <span>请按教师在任务说明中的要求完成观看。</span>
            </div>
            <div v-if="taskVideos.length > 1" class="linked-resource-list compact">
              <button
                v-for="resource in taskVideos"
                :key="resource.id"
                class="linked-resource-card"
                :aria-pressed="currentVideo?.id===resource.id"
                type="button"
                @click="selectedVideo=resource.id"
              >
                <strong>{{ resourceTitle(resource) }}</strong>
                <span>{{ resourceTypeName(resource) }} · {{ formatFileSize(resource.fileSize) }}</span>
              </button>
            </div>
            <p class="video-rule" v-if="task?.videoThreshold">所有关联视频在任务期内覆盖达到 {{task.videoThreshold}}% 后自动提交。{{currentSubmission?'已提交，正式成绩以发布为准。':''}}</p>
            <template v-else>
            <el-input v-model="submitText" type="textarea" :rows="3" placeholder="可填写观看备注（选填）" />
            <button class="primary-action success" type="button" :disabled="isSubmitDisabled" @click="handleSubmit">
              {{ primaryActionLabel }}
            </button>
            </template>
          </template>

          <template v-else>
            <template v-if="currentSubmission && !editingSubmission">
              <div class="submitted-summary">
                <div class="submitted-summary-head">
                  <el-icon><Check /></el-icon>
                  <span>已提交</span><strong v-if="currentSubmission.score!=null" class="release">{{currentSubmission.score}} / {{currentTask.totalScore}} 分</strong>
                  <span class="submitted-time" v-if="currentSubmission.submitAt">
                    {{ formatSubmittedTime(currentSubmission.submitAt) }}
                  </span>
                </div>
                <div v-if="currentSubmission.submitFileUrl" class="submitted-file-row">
                  <el-icon><Document /></el-icon>
                  <a
                    :href="resolveResourceUrl(currentSubmission.submitFileUrl)"
                    target="_blank"
                    rel="noreferrer"
                  >
                    {{ currentSubmission.submitFileName || '查看已提交附件' }}
                  </a>
                </div>
                <div
                  v-if="currentSubmission.submitText"
                  class="submitted-text"
                >{{ currentSubmission.submitText }}</div>
                <div v-if="currentSubmission.teacherComment" class="submitted-feedback">
                  <strong>教师批语：</strong>
                  <span>{{ currentSubmission.teacherComment }}</span>
                </div>
              </div>
              <button
                v-if="canResubmit"
                class="primary-action"
                :class="statusMeta[currentTask.status].className"
                type="button"
                @click="enableResubmit"
              >
                重新提交
              </button>
            </template>
            <template v-else-if="!lockedReason||editingSubmission">
              <p class="task-notice">{{!acceptsText?'仅接收文件':!acceptsFile?'仅接收文字':'可填写文字或上传文件，也可一起提交'}}</p>
              <p v-if="editingSubmission">提交后将替换原有内容和附件，请重新选择需要保留的文件。
                <el-button link :disabled="uploadingFile || submitting" @click="cancelEdit">取消重新提交</el-button>
              </p>
              <input
                ref="uploadInputRef"
                class="hidden-file-input"
                type="file"
                accept=".py,.doc,.docx,.pdf,.zip,.ppt,.pptx,.xls,.xlsx,.png,.jpg,.jpeg"
                @change="handleFileChange"
              />
              <button v-if="acceptsFile" class="upload-box" type="button" :disabled="uploadingFile || submitting" @click="openFilePicker">
                <el-icon><UploadFilled /></el-icon>
                <strong>{{ checkingFile ? '本机核对中…' : uploadingFile ? '上传中…' : '点击选择文件' }}</strong>
                <span>支持 Python、文档、压缩包和图片，选择后先在本机检查格式</span>
              </button>
              <div v-if="uploadedFile" class="uploaded-file-card">
                <div>
                  <strong>{{ uploadedFile.fileName }}</strong>
                  <span>{{ formatFileSize(uploadedFile.fileSize) }} · 已上传，提交后生效</span>
                </div>
                <button type="button" :disabled="submitting" @click="removeUploadedFile">移除</button>
              </div>
              <el-input v-if="acceptsText"
                :disabled="submitting" aria-label="作答内容"
                v-model="submitText"
                type="textarea"
                :rows="4"
                :placeholder="acceptsFile?'输入提交内容（可与附件一起提交）':'在这里填写作答内容'"
                style="margin-top: 12px;"
              />
              <button
                class="primary-action"
                :class="statusMeta[currentTask.status].className"
                type="button"
                :disabled="isSubmitDisabled"
                @click="handleSubmit"
              >
                {{ primaryActionLabel }}
              </button>
            </template>
          </template>
        </article>
      </aside>
    </div>
  </section>

  <section v-else class="task-detail-page">
    <TaskDetailHeader back-label="返回任务中心" back-to="/student/tasks">
      <div style="padding: 40px 0; text-align: center; color: var(--text-secondary);">
        <p>任务不存在</p>
      </div>
    </TaskDetailHeader>
  </section>
  <el-dialog
    v-model="resourcePreviewVisible"
    :title="activePreviewResource ? resourceTitle(activePreviewResource) : '资源预览'"
    width="960px"
    class="task-resource-preview-dialog"
  >
    <section v-if="activePreviewResource" class="task-resource-preview-stage">
      <StudyPlayer v-if="isVideoCourseResource(activePreviewResource) && activePreviewResourceUrl" :class-id="studentScope.classId" :asset="'RESOURCE:'+activePreviewResource.id" />
      <img
        v-else-if="isImageCourseResource(activePreviewResource) && activePreviewResourceUrl"
        class="task-resource-image-preview"
        :src="activePreviewResourceUrl"
        :alt="resourceTitle(activePreviewResource)"
      />
      <iframe
        v-else-if="canRenderPreviewFrame"
        class="task-resource-frame"
        :src="activePreviewResourceUrl"
        :title="resourceTitle(activePreviewResource)"
      />
      <div v-else-if="resourcePreviewLoading" class="task-resource-placeholder">
        <el-icon><Document /></el-icon>
        <strong>{{ showStudentFileName(activePreviewResource.fileName) ? activePreviewResource.fileName : activePreviewResource.resourceTitle }}</strong>
        <span>正在生成 Office 在线预览</span>
      </div>
      <div v-else-if="canRenderPreviewOffice" class="task-office-preview">
        <article v-if="resourcePreviewData?.previewType === 'DOCX'" class="task-word-page">
          <h2>{{ resourcePreviewData.title || resourceTitle(activePreviewResource) }}</h2>
          <p v-for="(paragraph, index) in resourcePreviewData.paragraphs" :key="`${paragraph}-${index}`">{{ paragraph }}</p>
        </article>
        <div v-else class="task-ppt-deck">
          <article v-for="slide in resourcePreviewData?.slides" :key="slide.number" class="task-ppt-slide">
            <div class="task-ppt-number">{{ slide.number }}</div>
            <h2>{{ slide.title }}</h2>
            <ul>
              <li v-for="(line, index) in slide.lines.slice(1)" :key="`${slide.number}-${index}`">{{ line }}</li>
            </ul>
          </article>
        </div>
      </div>
      <div v-else class="task-resource-placeholder">
        <el-icon><Document /></el-icon>
        <strong>{{ showStudentFileName(activePreviewResource.fileName) ? activePreviewResource.fileName : activePreviewResource.resourceTitle }}</strong>
        <span>{{ resourcePreviewMessage }}</span>
      </div>
    </section>
    <template #footer>
      <el-button @click="resourcePreviewVisible = false">关闭</el-button>
      <el-button type="primary" :icon="Document" :disabled="!activePreviewResourceUrl" @click="openActivePreviewOriginal">打开原文件</el-button>
    </template>
  </el-dialog>
</template>

<style scoped src="../../components/shared/submission.css"></style>
<style scoped src="../../components/shared/task-detail.css"></style>
<style scoped>
h1,
h2,
h3,
p {
  margin: 0;
}

.primary-action.warning {
  color: #ffffff;
  background: var(--warning-color);
}

.primary-action.primary {
  color: #ffffff;
  background: var(--primary-color);
}

.primary-action.success {
  color: #ffffff;
  background: var(--success-color);
}

.primary-action.danger {
  color: #ffffff;
  background: var(--danger-color);
}

.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 20px;
}

.detail-main,
.detail-side {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.task-attachment-section {
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px solid var(--border-light);
}

.task-attachment-section h3 {
  margin: 0 0 12px;
  color: var(--text-main);
  font-size: 15px;
}

.task-attachment-list {
  display: grid;
  gap: 10px;
}

.task-attachment-card {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 56px;
  padding: 10px 12px;
  border: 1px solid var(--border-light);
  border-radius: 10px;
  font: inherit;
  text-align: left;
  cursor: pointer;
  color: var(--text-main);
  background: #f8fbff;
  text-decoration: none;
}

.task-attachment-card:hover {
  border-color: var(--primary-color);
  background: #f0f4ff;
}

.task-attachment-card .el-icon {
  flex-shrink: 0;
  color: var(--primary-color);
  font-size: 20px;
}

.task-attachment-card span {
  display: grid;
  min-width: 0;
  gap: 4px;
}

.task-attachment-card strong,
.task-attachment-card em {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.task-attachment-card strong {
  font-size: 14px;
}

.task-attachment-card em {
  color: var(--text-secondary);
  font-size: 12px;
  font-style: normal;
}
.content-card,
.submit-card,
.feedback-card {
  padding: 24px;
}

.card-title {
  margin-bottom: 18px;
}

.summary {
  color: var(--text-regular);
  font-size: 14px;
  line-height: 1.8;
}

.requirement-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 22px 0 0;
  padding: 0;
  list-style: none;
}

.requirement-list li {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  color: var(--text-main);
  font-size: 14px;
}

.dot {
  width: 8px;
  height: 8px;
  flex-shrink: 0;
  margin-top: 6px;
  border-radius: 50%;
  background: var(--primary-color);
}

.resource-list,
.attachment-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.resource-item,
.attachment-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
  border-radius: 12px;
  background: var(--bg-soft);
}

.resource-icon {
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  border-radius: 12px;
  color: var(--primary-color);
  background: #eef3ff;
}

.resource-item h3,
.attachment-item h3 {
  color: var(--text-main);
  font-size: 14px;
}

.resource-item p,
.attachment-item p,
.feedback-card p {
  margin-top: 4px;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.icon-btn {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  margin-left: auto;
  border: 1px solid #e5e6eb;
  border-radius: 10px;
  color: var(--text-regular);
  background: #ffffff;
  cursor: pointer;
}

.hidden-file-input {
  display: none;
}
.upload-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 150px;
  width: 100%;
  border: 1px dashed #c9d8ff;
  border-radius: 14px;
  color: var(--primary-color);
  background: #f7f9ff;
  cursor: pointer;
  transition: all 0.2s ease;
}

.upload-box:hover {
  border-color: var(--primary-color);
  background: #f0f4ff;
}

.upload-box:disabled {
  cursor: not-allowed;
  opacity: 0.75;
}

.upload-box .el-icon {
  margin-bottom: 10px;
  font-size: 32px;
}

.upload-box strong {
  color: var(--text-main);
  font-size: 15px;
}

.upload-box span {
  margin-top: 6px;
  color: var(--text-secondary);
  font-size: 12px;
}


.uploaded-file-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
  padding: 12px;
  border-radius: 12px;
  background: var(--bg-soft);
}

.uploaded-file-card div {
  min-width: 0;
}

.uploaded-file-card strong,
.uploaded-file-card span {
  display: block;
}

.uploaded-file-card strong {
  overflow: hidden;
  color: var(--text-main);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.uploaded-file-card span {
  margin-top: 4px;
  overflow: hidden;
  color: var(--text-secondary);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.uploaded-file-card button {
  flex-shrink: 0;
  border: none;
  color: var(--danger-color);
  background: transparent;
  cursor: pointer;
  font-weight: 700;
}

.task-action-panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px;
  border: 1px solid #e5e6eb;
  border-radius: 12px;
  width: 100%;
  font: inherit;
  text-align: left;
  cursor: pointer;
  background: var(--bg-soft);
}

.task-action-panel strong {
  color: var(--text-main);
  font-size: 14px;
}

.task-action-panel span {
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.linked-resource-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 12px;
}

.linked-resource-list.compact {
  margin-top: 12px;
}

.linked-resource-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  border: 1px solid #e5e6eb;
  border-radius: 12px;
  width: 100%;
  font: inherit;
  text-align: left;
  cursor: pointer;
  color: inherit;
  background: #ffffff;
  text-decoration: none;
}

.linked-resource-card:hover {
  border-color: var(--primary-color);
}

.linked-resource-card strong {
  overflow: hidden;
  color: var(--text-main);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.linked-resource-card span {
  color: var(--text-secondary);
  font-size: 12px;
}


.task-resource-preview-stage {
  min-height: 520px;
  border: 1px solid var(--border-light);
  border-radius: 12px;
  overflow: hidden;
  background: #f8fbff;
}

.task-resource-frame,
.task-resource-video-preview,
.task-resource-image-preview {
  display: block;
  width: 100%;
  height: min(70vh, 620px);
  min-height: 520px;
  border: 0;
  background: #ffffff;
}

.task-resource-video-preview {
  background: #0f172a;
  object-fit: contain;
}

.task-resource-image-preview {
  padding: 16px;
  box-sizing: border-box;
  object-fit: contain;
}

.task-office-preview {
  height: min(70vh, 620px);
  min-height: 520px;
  overflow-y: auto;
  padding: 24px;
  box-sizing: border-box;
  background: #eef3f8;
}

.task-word-page,
.task-ppt-slide {
  max-width: 760px;
  margin: 0 auto 18px;
  padding: 28px 32px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #ffffff;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.06);
}

.task-word-page h2,
.task-ppt-slide h2 {
  margin: 0 0 18px;
  color: var(--text-main);
  font-size: 22px;
  line-height: 1.35;
}

.task-word-page p {
  margin: 0 0 12px;
  color: var(--text-regular);
  font-size: 15px;
  line-height: 1.85;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.task-ppt-deck {
  display: grid;
  gap: 18px;
}

.task-ppt-slide {
  position: relative;
  min-height: 300px;
}

.task-ppt-number {
  position: absolute;
  top: 18px;
  right: 22px;
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: #eff6ff;
  color: var(--primary-color);
  font-weight: 800;
}

.task-ppt-slide ul {
  display: grid;
  gap: 10px;
  margin: 0;
  padding-left: 20px;
  color: var(--text-regular);
  font-size: 15px;
  line-height: 1.7;
}

.task-resource-placeholder {
  min-height: 520px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 24px;
  text-align: center;
  color: var(--text-secondary);
}

.task-resource-placeholder .el-icon {
  font-size: 46px;
  color: var(--primary-color);
}

.task-resource-placeholder strong {
  max-width: 100%;
  overflow-wrap: anywhere;
  color: var(--text-main);
  font-size: 18px;
}

:global(.task-resource-preview-dialog .el-dialog) {
  max-width: calc(100vw - 32px);
  border-radius: 12px;
}

:global(.task-resource-preview-dialog .el-dialog__body) {
  padding: 18px 20px;
  background: #f8fbff;
}
.task-video-player {
  width: 100%;
  margin-bottom: 12px;
  border-radius: 12px;
  background: #0f172a;
}

.primary-link {
  display: grid;
  place-items: center;
  color: #ffffff;
  text-decoration: none;
}

/* 已提交内容摘要 */
.submitted-summary-head {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--success-color);
  font-size: 14px;
  font-weight: 600;
}
.submitted-summary-head .submitted-time {
  margin-left: auto;
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 400;
}
.submitted-file-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--text-regular);
  word-break: break-all;
}
.submitted-file-row a {
  color: var(--primary-color);
  text-decoration: none;
}
.submitted-file-row a:hover { text-decoration: underline; }
.primary-action {
  width: 100%;
  height: 42px;
  margin: 16px 0;
  border: none;
  border-radius: 12px;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
}

.attachment-item {
  align-items: flex-start;
}

.attachment-item .el-icon {
  margin-top: 2px;
  color: var(--primary-color);
}

.feedback-card {
  background: #fff;
}

.feedback-card .card-title .el-icon {
  color: var(--warning-color);
}

.video-grid .detail-side { order:-1; min-width:0; }
.video-grid .linked-resource-card[aria-pressed=true] { border-color:var(--primary-color); background:#f0f4ff; }
.video-grid .video-rule { border-top:1px solid #e5e9f1; color:#536876; font-size:14px; line-height:1.75; padding-top:12px; margin:8px 0 0; }
.video-grid .submit-card { padding:18px 22px; }
.video-grid .card-title { margin-bottom:12px; }
@media (min-width:1101px) {
  .detail-grid.video-grid { grid-template-columns:minmax(0,1fr) minmax(280px,27%); }
  .video-grid :deep(.study-player video) { max-height:50vh; }
}

@media (max-width: 1100px) {
  .detail-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 720px) {
  .task-office-preview { padding: 14px; min-height: 420px; }
  .task-word-page,
  .task-ppt-slide { padding: 20px; }
  .task-resource-frame,
  .task-resource-video-preview,
  .task-resource-image-preview,
  .task-resource-placeholder { min-height: 420px; }
  .content-card,
  .submit-card,
  .feedback-card {
    padding: 18px;
  }


}
.task-notice{margin:10px 0;line-height:1.6;color:#496769;font-size:14px}.release{color:var(--el-color-primary);font-variant-numeric:tabular-nums}
.submitted-summary-head{flex-wrap:wrap}.submitted-text,.submitted-file-row,.summary,.submitted-feedback,.uploaded-file-card{overflow-wrap:anywhere;min-width:0}
@media(max-width:680px){.detail-main,.detail-side{min-width:0}}
</style>




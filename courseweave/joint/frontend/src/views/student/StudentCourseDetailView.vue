<script setup lang="ts">
import DirectoryHeading from '../../components/shared/DirectoryHeading.vue'
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { showStudentFileName } from '../../utils/studentFileLabel'
import StudyPlayer from '../../components/video/StudyPlayer.vue'
import { studentScope } from '../../stores/studentClass'
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import {

  Check,
  Clock,
  Document,
  Files,
  Reading,
  VideoPlay,
  Aim,
  List,
} from '@element-plus/icons-vue'
import { getCourseOutline } from '../../api/student'
import type { CourseOutline } from '../../api/student'

type ContentMode = 'video' | 'ppt' | 'resource'
type VideoItem = CourseOutline['videos'][number]
type ResourceItem = CourseOutline['resources'][number]
type TaskItem = CourseOutline['tasks'][number]

interface CatalogNode {
  id: number | null
  parentId: number | null
  title: string
  videos: VideoItem[]
  ppts: ResourceItem[]
  resources: ResourceItem[]
  tasks: TaskItem[]
}

const route = useRoute()
const loading = ref(true)
const outline = ref<CourseOutline | null>(null)
const mainArea = ref<HTMLElement>()
const activeVideoId = ref<number | null>(null)
const activeResourceId = ref<number | null>(null)
const activeMode = ref<ContentMode>('video')

const resourceTypeIcons: Record<string, typeof VideoPlay> = {
  VIDEO: VideoPlay,
  PPT: Reading,
  PDF: Document,
  DOC: Files,
  CODE: List,
  LINK: Aim,
}

const resourceTypeLabels: Record<string, string> = {
  VIDEO: '视频',
  PPT: '课件',
  PDF: '文档',
  DOC: '文档',
  CODE: '代码',
  LINK: '链接',
}

async function fetchOutline() {
  const classId = studentScope.classId
  if (!classId) return
  loading.value = true
  try {
    const res = await getCourseOutline(classId)
    outline.value = res.data
    const lessonId = Number(route.params.lessonId || 0)
    if (lessonId && res.data.videos.some(video => video.id === lessonId)) {
      activeVideoId.value = lessonId
      activeMode.value = 'video'
    } else if (res.data.videos.length > 0) {
      activeVideoId.value = res.data.videos[0].id
      activeMode.value = 'video'
    }
    const firstResource = res.data.resources.find(resource => isPptResource(resource)) ?? res.data.resources[0]
    if (firstResource) {
      activeResourceId.value = firstResource.id
      if (!res.data.videos.length) activeMode.value = isPptResource(firstResource) ? 'ppt' : 'resource'
    }
  } catch {
    // handled by interceptor
  } finally {
    loading.value = false
  }
}


const currentVideo = computed(() => {
  if (!outline.value) return null
  return outline.value.videos.find(v => v.id === activeVideoId.value) ?? outline.value.videos[0]
})

const pptResources = computed(() => outline.value?.resources.filter(isPptResource) ?? [])
const currentResource = computed(() => {
  if (!outline.value) return null
  const pool = activeMode.value === 'ppt' ? pptResources.value : outline.value.resources
  return pool.find(resource => resource.id === activeResourceId.value) ?? pool[0] ?? null
})

const contentTabs = computed(() => [
  { id: 'video' as ContentMode, label: '课程视频', count: outline.value?.videos.length ?? 0, icon: VideoPlay },
  { id: 'ppt' as ContentMode, label: 'PPT课件', count: pptResources.value.length, icon: Reading },
  { id: 'resource' as ContentMode, label: '全部资源', count: outline.value?.resources.length ?? 0, icon: Files },
])

const catalogNodes = computed<CatalogNode[]>(() => {
  if (!outline.value) return []
  const rawNodes = Array.isArray(outline.value.course.courseInfo?.catalogNodes)
    ? outline.value.course.courseInfo.catalogNodes as Array<{ id?: number; title?: string; parentId?: number | null }>
    : []
  const nodes = rawNodes.map((node, index) => ({
    id: node.id ?? null,
    parentId: node.parentId ?? null,
    title: node.title || `第 ${index + 1} 章`,
    videos: [] as VideoItem[],
    ppts: [] as ResourceItem[],
    resources: [] as ResourceItem[],
    tasks: [] as TaskItem[],
  }))
  const fallback: CatalogNode = {
    id: null,
    parentId: null,
    title: '整门课程',
    videos: [],
    ppts: [],
    resources: [],
    tasks: [],
  }

  const findNode = (catalogNodeId?: number | null, chapterTitle?: string | null) => {
    const byId = catalogNodeId == null ? undefined : nodes.find(node => node.id === catalogNodeId)
    if (byId) return byId
    const normalizedChapter = (chapterTitle || '').trim()
    if (normalizedChapter) {
      const matches = nodes.filter(node => node.title.trim() === normalizedChapter)
      if (matches.length === 1) return matches[0]!
    }
    return fallback
  }

  for (const video of outline.value.videos) {
    findNode(video.catalogNodeId, video.chapterTitle).videos.push(video)
  }
  for (const resource of outline.value.resources) {
    const node = findNode(resource.catalogNodeId, resource.chapterTitle)
    if (isPptResource(resource)) node.ppts.push(resource)
    else node.resources.push(resource)
  }
  for (const task of outline.value.tasks) {
    findNode(task.catalogNodeId, task.chapterTitle).tasks.push(task)
  }

  const visibleNodes = nodes.filter(node => node.parentId == null)
    .flatMap(chapter => [chapter, ...nodes.filter(node => node.parentId === chapter.id)])
  if (fallback.videos.length || fallback.ppts.length || fallback.resources.length || fallback.tasks.length) {
    visibleNodes.push(fallback)
  }
  return visibleNodes
})

const chapterCount = computed(() => catalogNodes.value.filter(n => n.id != null && n.parentId == null).length)
const taskNames: Record<string,string> = {
  HOMEWORK: '作业', EXAM: '考试', QUIZ: '测验', READING: '阅读', READ: '阅读',
  FILE_READING: '文件阅读', VIDEO: '视频', VIDEO_READING: '视频学习', SIGN_IN: '签到', SIGN: '签到',
}

function isPptResource(resource: ResourceItem): boolean {
  return resource.type === 'PPT' || /\.(ppt|pptx)$/i.test(resource.fileName || '')
}

function isVideoResource(resource: ResourceItem | null): boolean {
  return !!resource && (resource.type === 'VIDEO' || /\.(mp4|webm|ogg|mov|m4v)$/i.test(resource.fileName || resource.fileUrl || ''))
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

function selectVideo(video: VideoItem) {
  activeMode.value = 'video'
  activeVideoId.value = video.id
}

function selectResource(resource: ResourceItem) {
  activeMode.value = isPptResource(resource) ? 'ppt' : 'resource'
  activeResourceId.value = resource.id
}
function switchMode(mode: ContentMode) {
  activeMode.value = mode
  if (mode === 'video' && !currentVideo.value && outline.value?.videos[0]) {
    activeVideoId.value = outline.value.videos[0].id
  }
  if (mode === 'ppt' && pptResources.value.length > 0 && !pptResources.value.some(resource => resource.id === activeResourceId.value)) {
    activeResourceId.value = pptResources.value[0].id
  }
  if (mode === 'resource' && outline.value?.resources.length && !outline.value.resources.some(resource => resource.id === activeResourceId.value)) {
    activeResourceId.value = outline.value.resources[0].id
  }
}

function openResource(resource: ResourceItem | null) {
  if (!resource?.fileUrl || isVideoResource(resource)) return
  window.open(resolveResourceUrl(resource.fileUrl), '_blank', 'noopener,noreferrer')
}
function formatDuration(seconds: number | null): string {
  if (!seconds) return ''
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

function formatSize(bytes: number | null): string {
  if (!bytes) return ''
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / (1024 * 1024)).toFixed(1) + ' MB'
}

function statusLabel(status: string): string {
  switch (status) {
    case 'completed': return '已完成'
    case 'in-progress': return '学习中'
    case 'overdue': return '已逾期'
    default: return '待学习'
  }
}

function statusClass(status: string): string {
  switch (status) {
    case 'completed': return 'done'
    case 'in-progress': return 'learning'
    case 'overdue': return 'overdue'
    default: return 'todo'
  }
}

onMounted(fetchOutline)
watch(() => [route.params.id, route.params.courseId, route.params.lessonId], fetchOutline)
watch([activeMode, activeVideoId, activeResourceId], () => {
  if (mainArea.value) mainArea.value.scrollTop = 0
}, { flush: 'post' })
</script>

<template>
  <section v-if="loading" class="wenshu-lesson-container">
    <div style="padding: 60px 0; text-align: center; color: var(--text-secondary);">加载中...</div>
  </section>

  <section v-else-if="outline" class="wenshu-lesson-container">
    <WorkspaceHeading title="我的课程">
      <div class="lesson-counts">
        <span>视频 <strong>{{ outline.videos.length }}</strong></span>
        <span>资源 <strong>{{ outline.resources.length }}</strong></span>
      </div>
    </WorkspaceHeading>

    <div class="lesson-layout-grid">
      <main ref="mainArea" class="lesson-main-area modern-card">
        <div class="toolbar-area">
          <SegmentedControl label="课程内容切换" :options="contentTabs" :model-value="activeMode"
            @update:model-value="switchMode" />
        </div>

        <section v-if="activeMode === 'video' && currentVideo" class="content-panel video-panel">
          <StudyPlayer :class-id="studentScope.classId" :asset="'VIDEO:'+currentVideo.id" />

          <div class="current-lesson-info">
            <div class="info-text">
              <h2 class="lesson-title">{{ currentVideo.title }}</h2>
              <p v-if="currentVideo.description && currentVideo.description !== currentVideo.title" class="lesson-desc">{{ currentVideo.description }}</p>
            </div>
            <div class="info-status">
              <div class="status-chip" :class="statusClass(currentVideo.status)">
                <el-icon v-if="currentVideo.status === 'completed'"><Check /></el-icon>
                <el-icon v-else-if="currentVideo.status === 'in-progress'"><Clock /></el-icon>
                <span>{{ statusLabel(currentVideo.status) }}</span>
              </div>
            </div>
          </div>
        </section>

        <section v-else-if="activeMode === 'video'" class="content-panel empty-content">
          <el-icon><VideoPlay /></el-icon>
          <p>暂无课程视频</p>
        </section>

        <section v-else-if="currentResource" class="content-panel resource-panel">
          <div v-if="isVideoResource(currentResource)" class="resource-video-stage">
            <StudyPlayer :class-id="studentScope.classId" :asset="'RESOURCE:'+currentResource.id" />
          </div>
          <div v-else class="resource-stage">
            <div class="resource-file-icon">
              <el-icon><component :is="resourceTypeIcons[currentResource.type] || Document" /></el-icon>
            </div>
            <div class="resource-stage-copy">
              <span>{{ resourceTypeLabels[currentResource.type] || currentResource.type }}</span>
              <h2>{{ currentResource.title }}</h2>
              <p v-if="showStudentFileName(currentResource.fileName, currentResource.title)">{{ currentResource.fileName }}</p>
            </div>
            <button class="resource-open-btn" type="button" :disabled="!currentResource.fileUrl" @click="openResource(currentResource)">
              打开资源
            </button>
          </div>

          <div class="resource-detail-grid">
            <div class="detail-cell">
              <span>所属章节</span>
              <strong>{{ currentResource.chapterTitle || '整门课程' }}</strong>
            </div>
            <div class="detail-cell">
              <span>文件大小</span>
              <strong>{{ formatSize(currentResource.fileSize) || '未知' }}</strong>
            </div>
            <div class="detail-cell">
              <span>资源类型</span>
              <strong>{{ resourceTypeLabels[currentResource.type] || currentResource.type }}</strong>
            </div>
          </div>
        </section>

        <section v-else class="content-panel empty-content">
          <el-icon><Document /></el-icon>
          <p>{{ activeMode === 'ppt' ? '暂无 PPT 课件' : '暂无课程资源' }}</p>
        </section>

        <section v-if="outline.tasks.length > 0" class="tasks-panel">
          <div class="panel-title-row">
            <h3>课程任务</h3>
            <span>{{ outline.tasks.length }} 项</span>
          </div>
          <RouterLink v-for="task in outline.tasks" :key="task.id" class="task-row" :to="`/student/tasks/${task.id}`">
            <div class="task-info">
              <strong>{{ task.title }}</strong>
              <span>{{ taskNames[task.taskType] || '任务' }} · {{ task.deadlineAt ? task.deadlineAt.replace('T', ' ').substring(0, 16) : '无截止日期' }}</span>
            </div>
            <div class="task-status">
              <span :class="'status-' + task.status">{{ statusLabel(task.status) }}</span>
              <span v-if="task.score != null" class="task-score">{{ task.score }}分</span>
            </div>
          </RouterLink>
        </section>
      </main>

      <aside class="catalog-sidebar modern-card">
        <DirectoryHeading title="课程目录" :count="'共 ' + chapterCount + ' 章'" />
        <div class="catalog-scroll-area">
          <div v-if="catalogNodes.length === 0" class="catalog-empty">
            暂无课程目录
          </div>

          <div v-for="node in catalogNodes" :key="node.id ?? node.title" class="chapter-group" :class="{ section: node.parentId != null }">
            <div class="chapter-heading">
              <h3 class="chapter-title">{{ node.title }}</h3>
              <span>{{ node.videos.length + node.ppts.length + node.resources.length + node.tasks.length }} 项</span>
            </div>

            <div class="lesson-list">
              <button
                v-for="video in node.videos"
                :key="`video-${video.id}`"
                class="lesson-item"
                :class="{ 'is-active': activeMode === 'video' && video.id === activeVideoId }"
                type="button"
                @click="selectVideo(video)"
              >
                <div class="lesson-icon-box video-icon">
                  <el-icon><VideoPlay /></el-icon>
                </div>
                <div class="lesson-meta">
                  <strong class="lesson-name">{{ video.title }}</strong>
                  <span class="lesson-duration">
                    <span v-if="video.durationSeconds"><el-icon><Clock /></el-icon> {{ formatDuration(video.durationSeconds) }}</span>
                    <span v-else>课程视频</span>
                  </span>
                </div>
                <div class="lesson-status-icon">
                  <el-icon v-if="video.status === 'completed'" class="icon-success"><Check /></el-icon>
                  <div v-else-if="video.status === 'in-progress'" class="learning-dot"></div>
                </div>
              </button>

              <button
                v-for="resource in node.ppts"
                :key="`ppt-${resource.id}`"
                class="lesson-item"
                :class="{ 'is-active': activeMode === 'ppt' && resource.id === activeResourceId }"
                type="button"
                @click="selectResource(resource)"
              >
                <div class="lesson-icon-box ppt-icon">
                  <el-icon><Reading /></el-icon>
                </div>
                <div class="lesson-meta">
                  <strong class="lesson-name">{{ resource.title }}</strong>
                  <span class="lesson-duration">PPT课件 · {{ formatSize(resource.fileSize) || '未知大小' }}</span>
                </div>
              </button>

              <button
                v-for="resource in node.resources"
                :key="`resource-${resource.id}`"
                class="lesson-item"
                :class="{ 'is-active': activeMode === 'resource' && resource.id === activeResourceId }"
                type="button"
                @click="selectResource(resource)"
              >
                <div class="lesson-icon-box resource-icon">
                  <el-icon><component :is="resourceTypeIcons[resource.type] || Document" /></el-icon>
                </div>
                <div class="lesson-meta">
                  <strong class="lesson-name">{{ resource.title }}</strong>
                  <span class="lesson-duration">{{ resourceTypeLabels[resource.type] || resource.type }} · {{ formatSize(resource.fileSize) || '未知大小' }}</span>
                </div>
              </button>

              <RouterLink
                v-for="task in node.tasks"
                :key="`task-${task.id}`"
                class="lesson-item"
                :to="`/student/tasks/${task.id}`"
              >
                <div class="lesson-icon-box task-icon">
                  <el-icon><List /></el-icon>
                </div>
                <div class="lesson-meta">
                  <strong class="lesson-name">{{ task.title }}</strong>
                  <span class="lesson-duration">{{ taskNames[task.taskType] || '任务' }} · {{ statusLabel(task.status) }}</span>
                </div>
              </RouterLink>
            </div>
          </div>
        </div>
      </aside>
    </div>
  </section>

  <section v-else class="wenshu-lesson-container">
    <div style="padding: 60px 0; text-align: center; color: var(--text-secondary);">课程不存在</div>
  </section>
</template>

<style scoped>
/* =========== 全局锁死原生滚动 =========== */
:global(body) {
  margin: 0; padding: 0; overflow: hidden; 
}

/* =========== 核心设计系统变量 =========== */
.wenshu-lesson-container {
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
  --bg-page: transparent;
  --card-shadow: 0 4px 18px rgb(25 40 74 / 4%);

  width: 100%;
  height: 100%; 
  display: flex;
  flex-direction: column;
  gap: 20px;
  overflow: hidden; /* 防止内部溢出挤大容器 */
}

/* 基础卡片规范 */
.modern-card {
  background: var(--bg-white);
  border-radius: 20px;
  box-shadow: var(--card-shadow);
  border: 1px solid var(--border-light);
}

/* =========== 1. 顶部导航区 =========== */
.lesson-counts { display: flex; gap: 20px; font-size: 14px; color: var(--text-regular); }
.lesson-counts strong { margin-left: 4px; font-size: 18px; color: var(--primary-color); }

/* =========== 2. 主体布局 =========== */
.lesson-layout-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(290px, 26vw, 360px);
  min-height: 0;
  gap: 20px;
  flex: 1;
  overflow: hidden; /* 保证内部不会撑破这个容器 */
}

/* --- 左侧主区 (禁止整体滚动，完全依赖弹性布局) --- */
.lesson-main-area {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
}

.toolbar-area {
  padding: 16px 24px;
  border-bottom: 1px solid var(--border-light);
  flex-shrink: 0;
}


.content-panel {
  flex: 1 0 auto;
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
}

.video-panel :deep(.study-player) { flex: none }

.premium-video-stage {
  width: 100%;
  flex: 1; /* 播放器占据面板内除标题外的所有空间 */
  min-height: 0; /* 关键：允许 Flex 子项在需要时缩小，而不是撑开父容器 */
  background: linear-gradient(135deg, #0F172A 0%, #1E1B4B 100%);
  border-radius: 16px;
  position: relative;
  display: flex; align-items: center; justify-content: center;
  overflow: hidden;
  box-shadow: 0 10px 30px rgba(0,0,0,0.1);
}

.glass-play-btn {
  width: 80px; height: 80px; border-radius: 50%;
  background: rgba(255, 255, 255, 0.1); backdrop-filter: blur(8px);
  border: 1px solid rgba(255, 255, 255, 0.2);
  display: flex; align-items: center; justify-content: center;
  color: white; font-size: 36px; cursor: pointer; transition: 0.3s;
  z-index: 2;
}
.glass-play-btn:hover { background: rgba(255, 255, 255, 0.2); transform: scale(1.05); }

.video-overlay-bottom {
  position: absolute; bottom: 0; left: 0; right: 0;
  padding: 40px 24px 20px;
  background: linear-gradient(to top, rgba(0,0,0,0.8), transparent);
  color: white; z-index: 1;
}
.video-overlay-title { margin: 0 0 6px 0; font-size: 18px; font-weight: 600; }
.video-overlay-meta { margin: 0; font-size: 13px; color: rgba(255,255,255,0.7); display: flex; align-items: center; gap: 6px; }

/* 当前课时详情 */
.current-lesson-info {
  display: flex; justify-content: space-between; align-items: flex-start; gap: 20px;
  flex-shrink: 0; /* 防止底部文字区域被视频压缩 */
}
.info-text { flex: 1; }
.lesson-title { margin: 0 0 8px 0; font-size: 20px; font-weight: 700; color: var(--text-main); }
.lesson-desc { margin: 0; font-size: 14px; color: var(--text-regular); line-height: 1.6; }

.status-chip {
  display: flex; align-items: center; gap: 6px; padding: 6px 14px;
  border-radius: 8px; font-size: 13px; font-weight: 600;
}
.status-chip.done { background: #E6FFF7; color: var(--success-color); }
.status-chip.learning { background: #f0f4ff; color: var(--primary-color); }
.status-chip.todo { background: #f0f2f6; color: var(--text-secondary); }

.resource-panel {
  justify-content: space-between;
}

.resource-video-stage {
  flex: 1;
  min-height: 320px;
  border-radius: 16px;
  overflow: hidden;
  background: #0f172a;
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.1);
}

.resource-video-player {
  display: block;
  width: 100%;
  height: 100%;
  min-height: 320px;
  max-height: min(62vh, 620px);
  background: #0f172a;
  object-fit: contain;
}

.resource-stage {
  flex: 1;
  min-height: 260px;
  display: grid;
  grid-template-columns: 88px minmax(0, 1fr) auto;
  align-items: center;
  gap: 24px;
  padding: 32px;
  border-radius: 16px;
  background:
    linear-gradient(135deg, rgba(59, 108, 255, 0.08), rgba(117, 144, 252, 0.05)),
    #F7F8FA;
}

.resource-file-icon {
  width: 88px;
  height: 88px;
  border-radius: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-white);
  color: var(--primary-color);
  font-size: 42px;
  box-shadow: 0 8px 18px rgba(29, 33, 41, 0.06);
}

.resource-stage-copy {
  min-width: 0;
}

.resource-stage-copy span {
  display: inline-flex;
  margin-bottom: 10px;
  color: var(--primary-color);
  font-size: 13px;
  font-weight: 700;
}

.resource-stage-copy h2 {
  margin: 0 0 8px;
  color: var(--text-main);
  font-size: 22px;
  font-weight: 800;
}

.resource-stage-copy p {
  margin: 0;
  color: var(--text-secondary);
  font-size: 14px;
  overflow-wrap: anywhere;
}

.resource-open-btn {
  border: none;
  border-radius: 10px;
  padding: 10px 18px;
  background: var(--primary-color);
  color: white;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  transition: background 0.2s, transform 0.2s;
}

.resource-open-btn:hover:not(:disabled) {
  background: var(--primary-hover);
  transform: translateY(-1px);
}

.resource-open-btn:disabled {
  cursor: not-allowed;
  background: #C9CDD4;
}

.resource-detail-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  flex-shrink: 0;
}

.detail-cell {
  padding: 16px;
  border-radius: 12px;
  background: #F7F8FA;
}

.detail-cell span {
  display: block;
  margin-bottom: 6px;
  color: var(--text-secondary);
  font-size: 12px;
}

.detail-cell strong {
  color: var(--text-main);
  font-size: 14px;
  overflow-wrap: anywhere;
}

.empty-content {
  align-items: center;
  justify-content: center;
  color: var(--text-secondary);
}

.empty-content .el-icon {
  margin-bottom: 8px;
  font-size: 36px;
  color: #C9CDD4;
}

.empty-content p {
  margin: 0;
  font-size: 14px;
}

/* 课程简介面板 (内容较多，允许内部滚动) */
.intro-panel { 
  flex: 1; 
  padding: 32px 24px; 
  overflow-y: auto; 
}
.intro-panel::-webkit-scrollbar { width: 5px; }
.intro-panel::-webkit-scrollbar-thumb { background: #E5E6EB; border-radius: 10px; }

.section-title { margin: 0 0 16px 0; font-size: 20px; font-weight: 700; color: var(--text-main); }
.intro-desc { font-size: 15px; color: var(--text-regular); line-height: 1.8; margin-bottom: 32px; }

.intro-cards-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; }
.intro-card { padding: 20px; border-radius: 16px; display: flex; flex-direction: column; gap: 8px; }
.card-icon { font-size: 24px; margin-bottom: 4px; }
.primary-light { background: #f0f4ff; }
.primary-light .card-icon { color: var(--primary-color); }
.warning-light { background: #FFF7E8; }
.warning-light .card-icon { color: var(--warning-color); }
.success-light { background: #E6FFF7; }
.success-light .card-icon { color: var(--success-color); }
.intro-card strong { font-size: 15px; color: var(--text-main); }
.intro-card span { font-size: 13px; color: var(--text-regular); line-height: 1.5; }


/* --- 右侧目录区 --- */
.catalog-sidebar {
  display: flex; flex-direction: column; overflow: hidden;
}

.section-divider {
  padding: 12px 0 8px;
  margin-top: 8px;
  border-top: 1px solid var(--border-light);
}
.section-divider span {
  font-size: 13px; font-weight: 600; color: var(--text-secondary);
}

.catalog-scroll-area {
  flex: 1; overflow-y: auto; padding: 16px;
}
.catalog-scroll-area::-webkit-scrollbar { width: 5px; }
.catalog-scroll-area::-webkit-scrollbar-thumb { background: #E5E6EB; border-radius: 10px; }

.chapter-group { margin-bottom: 16px; }
.chapter-group.section { margin-left: 14px; padding-left: 12px; }
.chapter-group.section .chapter-title { color: #2955d9; }
.chapter-group:last-child { margin-bottom: 0; }
.chapter-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 0 4px 10px;
}
.chapter-title { margin: 0; font-size: 14px; font-weight: 700; color: var(--text-main); }
.chapter-heading span { flex-shrink: 0; color: var(--text-secondary); font-size: 12px; }

.lesson-list { display: flex; flex-direction: column; gap: 6px; }

.lesson-item {
  display: flex; align-items: center; gap: 12px; padding: 12px;
  border-radius: 12px; text-decoration: none; transition: 0.2s;
  background: transparent; border: 1px solid transparent;
  width: 100%;
  color: inherit;
  cursor: pointer;
  font: inherit;
  text-align: left;
}
.lesson-item:hover { background: #F7F8FA; }
.lesson-item.is-active { background: #f0f4ff; border-color: #DCE5FF; }

.lesson-icon-box {
  width: 32px; height: 32px; border-radius: 8px; background: #f0f2f6;
  color: var(--text-secondary); display: flex; align-items: center; justify-content: center; font-size: 16px; flex-shrink: 0;
}
.lesson-item.is-active .lesson-icon-box { background: var(--primary-color); color: white; }
.ppt-icon { background: #FFF7E8; color: var(--warning-color); }
.resource-icon { background: #f0f2f6; color: var(--text-secondary); }
.task-icon { background: var(--el-color-primary-light-9); color: var(--el-color-primary); }

.lesson-meta { flex: 1; display: flex; flex-direction: column; gap: 4px; min-width: 0; }
.lesson-name { font-size: 13px; font-weight: 600; color: var(--text-main); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.lesson-item.is-active .lesson-name { color: var(--primary-color); }
.lesson-duration { font-size: 13px; color: var(--text-secondary); display: flex; align-items: center; gap: 4px; }

.lesson-status-icon { width: 20px; display: flex; justify-content: center; }
.icon-success { color: var(--success-color); font-size: 16px; font-weight: bold; }
.learning-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--primary-color); }
.catalog-empty {
  padding: 32px 12px;
  color: var(--text-secondary);
  font-size: 14px;
  text-align: center;
}

/* =========== 任务列表 =========== */
.tasks-panel { flex: none; border-top: 1px solid var(--border-light); padding: 20px 24px 24px; }
.panel-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.panel-title-row h3 { margin: 0; font-size: 16px; font-weight: 700; color: var(--text-main); }
.panel-title-row span { color: var(--text-secondary); font-size: 12px; }
.task-row {
  display: flex; align-items: center; justify-content: space-between;
  padding: 14px 16px; border-radius: 10px; margin-bottom: 8px;
  background: #F7F8FA; transition: 0.2s;
  color: inherit;
  text-decoration: none;
}
.task-row:hover { background: #f0f4ff; }
.task-info { display: flex; flex-direction: column; gap: 4px; }
.task-info strong { font-size: 14px; color: var(--text-main); }
.task-info span { font-size: 12px; color: var(--text-secondary); }
.task-status { display: flex; align-items: center; gap: 8px; font-size: 13px; font-weight: 600; }
.status-completed { color: var(--success-color); }
.status-in-progress { color: var(--primary-color); }
.status-overdue { color: var(--danger-color); }
.status-todo { color: var(--text-secondary); }
.task-score { color: var(--warning-color); font-size: 14px; }

/* =========== 响应式 =========== */
@media (max-width: 1024px) {
  .wenshu-lesson-container { overflow-y: auto }
  .lesson-layout-grid { grid-template-columns: 1fr; overflow: visible; flex: none }
  .lesson-main-area { min-height: 480px; height: 68vh }
  .catalog-sidebar { max-height: 400px; flex: none; }
}

@media (max-width: 768px) {
  .intro-cards-grid { grid-template-columns: 1fr; }
  .current-lesson-info { flex-direction: column; }
  .toolbar-area { overflow-x: auto; }
  .resource-stage { grid-template-columns: 1fr; text-align: center; justify-items: center; }
  .resource-detail-grid { grid-template-columns: 1fr; }
  .task-row { align-items: flex-start; flex-direction: column; gap: 10px; }
}
</style>


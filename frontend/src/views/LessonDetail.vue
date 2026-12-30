<template>
  <StudyPlayer v-if="isLearner" :key="$route.fullPath" />
  <template v-else>
  <div>
    <el-button @click="$router.back()" style="margin-bottom:20px">← 返回</el-button>
    <div v-loading="loading" style="min-height:200px">
      <el-card v-if="lesson" class="detail-card">
        <template #header>
          <h2 style="margin:0">{{ lesson.lessonTitle }}</h2>
        </template>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="课程名称">{{ lesson.courseName }}</el-descriptions-item>
          <el-descriptions-item label="授课教师">{{ lesson.teacherName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="资源类型">
            <el-tag :type="resourceTag(lesson.resourceType)">{{ lesson.resourceType }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="课时编号">{{ lesson.lessonNo }}</el-descriptions-item>
          <el-descriptions-item label="内容简介" :span="2">{{ lesson.description || '暂无简介' }}</el-descriptions-item>
          <el-descriptions-item label="资源文件" :span="2">
            <el-link v-if="lesson.resourceUrl" :href="'/practical-training/' + lesson.resourceUrl" target="_blank" type="primary">
              📎 {{ lesson.resourceUrl.split('/').pop() }}
            </el-link>
            <span v-else>无附件</span>
          </el-descriptions-item>
        </el-descriptions>

        <!-- 视频播放区 -->
        <div v-if="lesson.resourceType === 'video' && lesson.resourceUrl" style="margin-top:20px">
          <h4>视频播放</h4>
          <p v-if="segment.hasSegment" class="video-segment-hint" data-testid="lesson-segment-hint">
            已定位到片段 {{ formatSegmentClock(segment.start ?? 0) }} –
            {{ segment.end !== null ? formatSegmentClock(segment.end) : '结尾' }}，播放到片段末尾会自动暂停。
          </p>
          <video ref="videoRef" :src="'/practical-training/' + lesson.resourceUrl" controls
            style="width:100%;max-width:800px;border-radius:8px"
            @loadedmetadata="onVideoLoadedMetadata"
            @timeupdate="onVideoTimeUpdate"
            @play="onVideoPlay" @pause="onVideoPause" @seeked="onVideoSeek" @ended="onVideoEnd" />
          <div v-if="segment.hasSegment" class="video-segment-actions">
            <el-button size="small" type="warning" plain @click="replaySegment">重播片段</el-button>
          </div>
        </div>

        <!-- 文档类型：记录浏览 -->
        <div v-if="isDocType && lesson.resourceUrl" style="margin-top:20px">
          <el-alert title="资源已打开" type="info" :closable="false" show-icon>
            <template #default>
              正在浏览{{ lesson.resourceType?.toUpperCase() }}资源：
              <el-link :href="'/practical-training/' + lesson.resourceUrl" target="_blank" type="primary" @click="onResourceOpen">
                {{ lesson.resourceUrl.split('/').pop() }}
              </el-link>
            </template>
          </el-alert>
        </div>
      </el-card>
      <el-empty v-if="!lesson && !loading" description="课时不存在" />
    </div>
  </div>
  </template>
</template>

<script setup>
import StudyPlayer from '../student/study/StudyPlayer.vue'
import {getCurrentUser as studyUser} from '../utils/authContext'
const isLearner=studyUser().role==='student'

import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getLessonDetail, reportBehaviorLog } from '../api'
import { getCurrentUser, getStudentId, getTeacherId } from '../utils/authContext'
import { resolveSegment, formatSegmentClock } from '../utils/videoSegment'

const route = useRoute()
const lesson = ref(null)
const loading = ref(true)
const videoRef = ref(null)
const videoStartTime = ref(null)
const progressTimer = ref(null)
const logged = ref(false)

const segment = computed(() => resolveSegment(route.query.startSec, route.query.endSec))
const boundedEnd = video => {
  const end = segment.value.end
  if (end === null) return null
  const duration = Number(video?.duration)
  return Number.isFinite(duration) && duration > 0 ? Math.min(end, duration) : end
}
const applySegmentPosition = () => {
  const video = videoRef.value
  if (!video || segment.value.start === null) return
  const duration = Number(video.duration)
  const start = Number.isFinite(duration) && duration > 0 ? Math.min(segment.value.start, duration) : segment.value.start
  try { video.currentTime = start } catch { /* 视频尚未就绪时忽略 */ }
}
const onVideoLoadedMetadata = () => {
  applySegmentPosition()
}
const onVideoTimeUpdate = () => {
  const video = videoRef.value
  if (!video) return
  const end = boundedEnd(video)
  if (end !== null && video.currentTime >= end - 0.05 && !video.paused) {
    video.pause()
  }
}
const replaySegment = () => {
  const video = videoRef.value
  if (!video) return
  applySegmentPosition()
  const playing = video.play?.()
  if (playing && typeof playing.catch === 'function') playing.catch(() => {})
}
watch(() => [route.query.startSec, route.query.endSec], () => {
  applySegmentPosition()
})

const user = getCurrentUser()
const isDocType = computed(() => ['ppt', 'doc', 'pdf'].includes(lesson.value?.resourceType))

const resourceTag = (type) => {
  switch (type) { case 'video': return 'success'; case 'ppt': return 'warning'; case 'doc': return 'info'; case 'img': return 'danger'; default: return 'info' }
}

const logAction = (actionType, duration) => {
  if (!lesson.value) return
  reportBehaviorLog({
    userId: user.role === 'student' ? getStudentId(user) : getTeacherId(user),
    userType: user.role || 'student',
    resourceType: lesson.value.resourceType || 'unknown',
    resourceId: lesson.value.lessonNo,
    actionType: actionType,
    duration: duration || 0,
    completionStatus: actionType === 'video_end' || actionType === 'doc_close' ? 'completed' : 'partial'
  }).catch(() => { /* 静默失败，不影响主流程 */ })
}

// 打开资源时记录一次日志
const logInitialView = () => {
  if (logged.value) return
  logged.value = true
  const type = lesson.value?.resourceType
  if (type === 'video') logAction('video_view')
  else if (type === 'ppt') logAction('ppt_view')
  else if (type === 'doc' || type === 'pdf') logAction('doc_view')
}

// 视频事件
const onVideoPlay = () => {
  const video = videoRef.value
  const end = boundedEnd(video)
  if (video && segment.value.hasSegment) {
    if (end !== null && video.currentTime >= end - 0.05) {
      applySegmentPosition()
    } else if (segment.value.start !== null && video.currentTime < segment.value.start - 0.05) {
      applySegmentPosition()
    }
  }
  videoStartTime.value = Date.now()
  logAction('video_play')
  // 每30秒上报一次播放进度
  progressTimer.value = setInterval(() => {
    if (videoRef.value && !videoRef.value.paused) {
      logAction('video_progress', 30)
    }
  }, 30000)
}

const onVideoPause = () => {
  clearInterval(progressTimer.value)
  const duration = videoStartTime.value ? Math.round((Date.now() - videoStartTime.value) / 1000) : 0
  logAction('video_pause', duration)
  videoStartTime.value = null
}

const onVideoSeek = () => {
  logAction('video_seek')
}

const onVideoEnd = () => {
  clearInterval(progressTimer.value)
  const duration = videoStartTime.value ? Math.round((Date.now() - videoStartTime.value) / 1000) : 0
  logAction('video_end', duration)
  videoStartTime.value = null
}

const onResourceOpen = () => {
  const type = lesson.value?.resourceType
  if (type === 'ppt') logAction('ppt_view')
  else if (type === 'doc' || type === 'pdf') logAction('doc_view')
}

onMounted(async () => {
  if (isLearner) return

  try {
    const res = await getLessonDetail(route.params.lessonNo)
    if (res.data.code === 200) {
      lesson.value = res.data.data
      logInitialView()
    }
  } finally { loading.value = false }
})

onBeforeUnmount(() => {
  clearInterval(progressTimer.value)
  if (videoRef.value && !videoRef.value.paused) {
    const duration = videoStartTime.value ? Math.round((Date.now() - videoStartTime.value) / 1000) : 0
    logAction('video_pause', duration)
  }
})
</script>

<style scoped>
.detail-card h2 { font-size:22px; }
.video-segment-hint { margin: 8px 0 10px; padding: 8px 12px; border-left: 3px solid #e0a84f; border-radius: 0 6px 6px 0; background: rgba(232, 184, 91, .12); color: #6b4a1f; font-size: 13px; line-height: 1.6; }
.video-segment-actions { margin-top: 10px; }
</style>

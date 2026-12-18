<template>
  <StudyShell :title="title || '学习材料'" :course="course" :error="error" @retry="load">
    <div class="st-stack">
      <p v-if="warning" class="st-alert" role="status">{{ warning }}</p>
      <div v-if="loading">正在打开材料…</div>
      <article class="st-panel st-stack" v-else-if="src">
        <div v-if="range" class="st-row">
          <span class="st-tag learning">推荐片段 {{ time(start) }} – {{ time(end) }}</span>
          <button @click="jump">重新看这段</button>
        </div>
        <video
          v-if="type === 'video'"
          :key="src"
          ref="video"
          controls
          playsinline
          preload="metadata"
          :src="src"
          v-on="handlers"
          @error="error = '视频暂时无法播放，可下载或返回知识地图。'"
        ></video>
        <iframe
          v-else-if="['text', 'pdf'].includes(type)"
          :src="src"
          title="学习文档"
          sandbox="allow-same-origin allow-downloads"
          @load="open"
        ></iframe>
        <img v-else-if="['image', 'img'].includes(type)" :src="src" alt="课程图片" @load="open" />
        <p v-else>当前格式不支持在线预览，可下载后阅读。</p>
        <div class="st-row spread">
          <small v-if="type === 'video'"
            >已覆盖 {{ Math.floor(unique) }} 秒{{
              duration ? ' / ' + Math.ceil(duration) + ' 秒' : ''
            }}</small
          >
          <a :href="fileUrl" target="_blank" rel="noopener" @click="download">下载原文件</a>
          <a
            v-if="!['video', 'text', 'pdf', 'img', 'image'].includes(type)"
            :href="fileUrl"
            target="_blank"
            rel="noopener"
            @click="open"
            >打开文档</a
          >
        </div>
        <div v-for="t in bound" :key="t.taskNo" class="st-row">
          <router-link :to="taskLink(local, t.taskNo)">{{ t.taskName || t.taskType }}</router-link>
          <span v-if="t.state === 'completed'" class="st-tag completed">已完成</span>
          <small v-else-if="t.videoRatio">{{
            duration
              ? '有效覆盖 ' + Math.round(t.videoRatio * 100) + '% 自动完成'
              : '缺少已核验视频时长，暂不自动完成'
          }}</small>
          <button class="primary" v-else-if="opened" @click="finish">完成阅读</button>
          <small v-else>请先打开文档</small>
        </div>
      </article>
      <div class="st-panel st-row" v-if="kp">
        <strong v-if="reached">已看完推荐内容</strong>
        <router-link :to="pointLink(local, kp, true)" class="primary">去练三题</router-link>
        <button v-if="reached && video" @click="video.play()">继续观看</button>
        <router-link :to="graphLink(local, kp)">返回知识地图</router-link>
      </div>
    </div>
  </StudyShell>
</template>
<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute } from 'vue-router'
import { getCourseResourcePreview, getLessonDetail, recordCourseResourceView } from '../../api'
import { snapshot, unwrap, context, taskLink, pointLink, graphLink } from './api'
import { useStudyPlayback } from './useStudyPlayback'
import StudyShell from './StudyShell.vue'
const route = useRoute(),
  course = context(route).courseId
const kind = route.params.lessonNo ? 'lesson' : 'upload',
  id = route.params.lessonNo || route.params.resourceId
const local = { params: { code: course }, query: route.query }
const loading = ref(true),
  error = ref(''),
  title = ref(''),
  type = ref(''),
  src = ref(''),
  fileUrl = ref('')
const bound = ref([]),
  unique = ref(0),
  duration = ref(0),
  kp = ref(route.query.kpId)
const start = Number(route.query.startSec),
  end = Number(route.query.endSec)
const range = computed(
  () => type.value === 'video' && start >= 0 && end > start && (!duration.value || end <= duration.value)
)
const time = (n) =>
  String(Math.floor(n / 60)).padStart(2, '0') + ':' + String(Math.floor(n % 60)).padStart(2, '0')
const jump = () => {
  if (video.value && start < video.value.duration) video.value.currentTime = start
}
const { video, handlers, warning, reached, opened, open, finish, download } = useStudyPlayback({
  courseCode: course,
  kind,
  id,
  recId: route.query.recId,
  startSec: route.query.startSec,
  endSec: route.query.endSec,
  onProgress(result, event) {
    unique.value = result.uniqueSec
    if (result.completed?.length)
      bound.value.forEach((t) => {
        if (result.completed.includes(t.taskNo)) t.state = 'completed'
      })
    else if (event === 'finish_reading' && !bound.value.some((t) => t.state === 'completed'))
      warning.value = '阅读已记录，未找到可完成的有效分配。'
  },
})
let started = 0
const path = (url) => (url ? '/practical-training/' + url.replace(/^\/+/, '') : '')
async function load() {
  loading.value = true
  error.value = ''
  src.value = ''
  try {
    const item = await unwrap(kind === 'lesson' ? getLessonDetail(id) : getCourseResourcePreview(id))
    if (!item || (item.courseCode && String(item.courseCode) !== course))
      throw new Error('材料已下架或不属于当前课程')
    title.value = item.lessonTitle || item.title
    type.value = item.previewType || item.resourceType
    src.value = path(item.previewUrl || item.resourceUrl || item.downloadUrl)
    fileUrl.value = path(item.downloadUrl || item.resourceUrl)
    if (!src.value) throw new Error('材料尚未上传')
    if (kind === 'upload' && !started) {
      started = Date.now()
      recordCourseResourceView(id, { action: 'start' }).catch(() => {})
    }
    snapshot(course)
      .then((data) => {
        const material = data.resources.find((r) => r.kind === kind && r.id === id)
        if (!material) return
        title.value = material.title || title.value
        if (kp.value && !material.kpIds.includes(kp.value)) kp.value = null
        if (!kp.value && material.kpIds.length === 1) kp.value = material.kpIds[0]
        unique.value = Math.max(unique.value, material.uniqueSec || 0)
        duration.value = material.durationSec || 0
        bound.value = data.tasks.filter((t) => t.material?.id === id && t.material?.kind === kind)
      })
      .catch(() => {
        warning.value = '学习记录暂不可用，仍可查看材料。'
      })
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
onMounted(load)
onBeforeUnmount(() => {
  if (started)
    recordCourseResourceView(id, { action: 'end', durationMs: Date.now() - started }).catch(() => {})
})
</script>
<style scoped>
video,
iframe,
img {
  width: 100%;
  max-height: 65vh;
  object-fit: contain;
  border: 0;
  border-radius: 6px;
}
iframe {
  height: 64vh;
}
video {
  background: #152624;
}
</style>

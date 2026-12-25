<template>
  <StudyShell :title="title || '学习材料'" :course="course" :point="kp" :error="error" @retry="load">
    <template #summary>
      <router-link v-if="originTask" :to="taskLink(local, originTask.taskNo)">← 返回任务「{{ originTask.taskName || '任务详情' }}」</router-link>
      <span v-else-if="route.query.recId && point" class="muted">学习建议　›　{{ point.name }}</span>
    </template>
    <div class="st-stack">
      <p v-if="type==='video' && mediaLength && endRequested && !range" class="st-alert">推荐时间与当前视频不符，已从头打开整课。</p>
      <p v-if="warning" class="st-alert" role="status">{{ warning }}</p>
      <div v-if="loading">正在打开材料…</div>
      <div v-else-if="src" class="st-grid player-layout">
        <article class="st-panel st-stack">
          <div v-if="range && !mediaFailed" class="st-row clip-actions">
            <span class="st-tag learning">推荐片段 {{ time(start) }} – {{ time(end) }}</span>
            <button @click="jump">{{ reached ? '重看本段' : '从片段开头播放' }}</button>
            <button v-if="reached && video && !video.ended" class="secondary" @click="playVideo">继续整课</button>
            <router-link v-if="practiceHere" :to="pointLink(local, kp, true)" class="primary">
              <Icon name="sword" />去练三题
            </router-link>
          </div>
          <video
            v-if="type === 'video' && !mediaFailed"
            :key="src"
            ref="video"
            controls
            playsinline
            preload="metadata"
            :src="src"
            v-on="handlers"
            @timeupdate="current = $event.target.currentTime"
            @loadedmetadata="mediaLength = $event.target.duration"
            @error="mediaFailed=true"
          ></video>
          <div v-else-if="mediaFailed" class="st-stack">
            <h2>视频暂时不可用</h2><p>{{point?.description || '可以先查看课程知识点和其他材料。'}}</p>
            <router-link class="primary" :to="graphLink(local,kp)">查看知识地图</router-link>
            <button class="secondary" @click="load">重试播放</button>
          </div>
          <iframe
            v-else-if="['text', 'pdf'].includes(type)"
            :src="src"
            title="学习文档"
            sandbox="allow-same-origin allow-downloads"
            @load="open"
          ></iframe>
          <img v-else-if="['image', 'img'].includes(type)" :src="src" alt="课程图片" @load="open" />
          <p v-else>当前格式不支持在线预览，可下载后阅读。</p>
          <div v-if="type === 'video' && lengthSec && !mediaFailed" class="time-area">
            <div class="time-rail">
              <button
                v-if="range"
                class="interval"
                :style="{
                  left: (100 * start) / lengthSec + '%',
                  width: (100 * (end - start)) / lengthSec + '%',
                }"
                aria-label="跳到推荐区间"
                @click="seek(start)"
              />
              <i :style="{ left: Math.min(100, (current * 100) / lengthSec) + '%' }" />
            </div>
            <div class="st-row spread">
              <small>{{ time(current) }} / {{ time(lengthSec) }}</small
              ><small v-if="range">金色为推荐片段 · 点击可定位</small>
            </div>
          </div>
          <div class="st-row spread">
            <a v-if="!mediaFailed" :href="fileUrl" target="_blank" rel="noopener" @click="download">下载原文件</a>
            <a
              v-if="!['video', 'text', 'pdf', 'img', 'image'].includes(type)"
              :href="fileUrl"
              target="_blank"
              rel="noopener"
              @click="open"
              >打开文档</a
            >
          </div>
        </article>
        <aside class="st-stack">
          <div class="st-panel st-stack">
            <h3><Icon name="compass" />学习进度</h3>
            <div v-if="type === 'video'" class="st-stack">
              <div class="st-row spread">
                <span>已观看 {{ Math.round(unique) }} 秒<span v-if="duration"> / {{ Math.ceil(duration) }} 秒</span></span
                ><strong>{{
                  duration ? progress(unique, duration) + '%' : ''
                }}</strong>
              </div>
              <div v-if="duration" class="meter">
                <i :style="{ width: progress(unique, duration) + '%' }" />
              </div>
              <small>跳过的部分不计时，重复观看只算一次。</small>
              <div v-if="replays.length" class="st-line">
                <h3><Icon name="clock" />近七天回看</h3>
                <button
                  v-for="row in replays"
                  :key="row.startSec"
                  class="review-window"
                  @click="seek(row.startSec)"
                >
                  {{ segmentText(row) }} <b>回看 {{ row.replays }} 次</b>
                </button>
              </div>
            </div>
            <div v-for="t in bound" :key="t.taskNo" class="st-row">
              <router-link :to="taskLink(local, t.taskNo)">{{ t.taskName || t.taskType }}</router-link>
              <span v-if="t.state === 'completed'" class="st-tag completed">已完成</span>
              <small v-else-if="t.videoRatio">{{
                coverageHint(t.videoRatio, duration, unique)
              }}</small>
              <button class="primary" v-else-if="opened" @click="finish">完成阅读</button>
              <small v-else>请先打开文档</small>
            </div>
          </div>
          <div class="st-panel st-stack" v-if="kp">
            <h3><Icon name="flag" />{{ point?.name || '关联知识点' }}</h3>
            <p v-if="point?.description">{{ point.description }}</p>
            <strong v-if="reached">{{ range && !video?.ended ? '已到推荐片段末尾' : '视频已结束' }}</strong>
            <router-link v-if="point?.canDrill && !practiceHere" :to="pointLink(local, kp, true)" class="primary"
              ><Icon name="sword" />去练三题</router-link
            >
            <small v-else-if="point && !point.canDrill">目前练习题不足三道，可以继续复习材料。</small>
            <router-link :to="graphLink(local, kp)">← 查看知识地图</router-link>
          </div>
        </aside>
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
import { timeLabel as time, segmentText, progress, coverageHint } from './presentation'
import Icon from './TrailIcon.vue'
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
const originTask = computed(() => bound.value.find(t => String(t.taskNo) === route.query.taskNo))
const start = Number(route.query.startSec),
  end = Number(route.query.endSec)
const current = ref(0),
  mediaLength = ref(0),
  point = ref(),
  replays = ref([])
const lengthSec = computed(() =>
  Number.isFinite(mediaLength.value) && mediaLength.value > 0 ? mediaLength.value : duration.value
)
const endRequested = route.query.endSec != null
const range = computed(
  () => type.value === 'video' && start >= 0 && end > start && (!lengthSec.value || end <= lengthSec.value)
)
const seek = (sec) => {
  if (video.value && sec >= 0 && sec < video.value.duration) video.value.currentTime = sec
}
async function playVideo() {
  try { await video.value?.play() }
  catch { warning.value = '请点击播放器中的播放按钮继续。' }
}
function jump() {
  seek(start)
  if (video.value?.paused) playVideo()
}
function collectWindows(data) {
  replays.value = (data.behavior || []).filter((w) => w.id === id && w.kind === kind && w.replays > 0)
}
const { video, handlers, warning, reached, opened, open, finish, download } = useStudyPlayback({
  courseCode: course,
  kind,
  id,
  recId: route.query.recId,
  startSec: route.query.startSec,
  endSec: route.query.endSec,
  onProgress(result, event) {
    unique.value = Math.max(unique.value, result.uniqueSec || 0)
    if (Array.isArray(result.replayWindows)) replays.value = result.replayWindows
    if (result.completed?.length)
      bound.value.forEach((t) => {
        if (result.completed.includes(t.taskNo)) t.state = 'completed'
      })
    else if (event === 'finish_reading' && !bound.value.some((t) => t.state === 'completed'))
      warning.value = '已记下阅读进度，暂时没有关联的阅读任务。'
  },
})
const mediaFailed = ref(false)
const practiceHere = computed(() => range.value && reached.value && !mediaFailed.value && point.value?.canDrill)
let started = 0
const path = (url) => (url ? '/practical-training/' + url.replace(/^\/+/, '') : '')
async function load() {
  loading.value = true
  error.value = ''
  src.value = ''
  mediaFailed.value = false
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
        collectWindows(data)
        title.value = material.title || title.value
        if (kp.value && !material.kpIds.includes(kp.value)) kp.value = null
        if (!kp.value && material.kpIds.length === 1) kp.value = material.kpIds[0]
        unique.value = Math.max(unique.value, material.uniqueSec || 0)
        point.value = data.nodes?.find((p) => p.kpId === kp.value)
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
  aspect-ratio: 16/9;
}
.clip-actions { min-height: 42px; }
.clip-actions .primary { margin-left: auto; }
@media (min-width: 941px) {
  video { max-height: max(220px, calc(100dvh - 335px)); }
}
@media (min-width: 941px) and (max-height: 820px) {
  .player-layout .st-panel { padding: 16px 18px; }
  .player-layout .st-stack { gap: 11px; }
  .player-layout .st-line { padding-top: 10px; }
}
@media (max-width: 620px) {
  .clip-actions .st-tag { flex-basis: 100%; }
  .clip-actions .primary, .clip-actions .secondary { padding-inline: 9px; font-size: 14px; }
}
.time-rail {
  margin: 6px 0 11px;
  height: 10px;
  background: #dce3d7;
  border-radius: 4px;
  position: relative;
}
.time-rail .interval {
  position: absolute;
  top: -2px;
  height: 14px;
  border-radius: 4px;
  background: #d79735;
  border: 1px solid #aa7123;
}
.time-rail i {
  position: absolute;
  top: -5px;
  height: 20px;
  width: 4px;
  transform: translateX(-2px);
  background: #0c554d;
  border-radius: 3px;
  pointer-events: none;
}
.review-window {
  width: 100%;
  display: flex;
  justify-content: space-between;
  margin-top: 8px;
}
</style>

<template>
  <StudyShell title="资源补给站" :point="kp" :error="error" @retry="load">
    <template #summary
      ><div class="st-stat">
        学习材料 <strong>{{ visible.length }} / {{ data.resources.length }}</strong>
      </div></template
    >
    <div class="st-stack">
      <div class="st-row">
        <select class="st-input" v-model="kp" aria-label="选择知识点">
          <option value="">全部知识点</option>
          <option v-for="p in data.nodes" :key="p.kpId" :value="p.kpId">{{ p.name }}</option>
        </select>
        <select class="st-input" v-model="media" aria-label="选择资源类型">
          <option value="">全部类型</option>
          <option v-for="m in types" :key="m">{{ mediaName(m) }}</option>
        </select>
        <select class="st-input" v-model="filter" aria-label="学习记录">
          <option value="">全部资源</option>
          <option value="recent">最近看过</option>
          <option value="resume">继续学习</option>
        </select>
      </div>
      <p v-if="loading">正在读取课程材料…</p>
      <p v-else-if="!visible.length" class="st-panel">没有符合条件的资源</p>
      <div class="library">
        <article v-for="r in visible" :key="r.kind + r.id" class="st-panel supply">
          <component
            :is="r.canOpen ? 'router-link' : 'div'"
            :to="r.canOpen ? materialLink(route, r, kp) : undefined"
            :aria-label="r.canOpen ? '打开' + r.title : undefined"
            class="cover"
            :class="{ paper: r.media !== 'video', lesson: r.kind === 'lesson' }"
          >
            <span>{{ r.kind === 'lesson' ? '课时' : '上传资源' }} · {{ mediaName(r.media) }}</span>
            <Icon :name="r.media === 'video' ? 'play' : 'book'" />
            <small v-if="r.durationSec">{{ timeLabel(r.durationSec) }}</small>
          </component>
          <div class="supply-copy st-stack">
            <div>
              <h2>{{ r.title }}</h2>
              <small>{{
                data.nodes
                  .filter((n) => r.kpIds.includes(n.kpId))
                  .map((n) => n.name)
                  .join(' · ') || '未关联知识点'
              }}</small>
            </div>
            <div v-if="r.media === 'video'">
              <div v-if="r.durationSec" class="meter">
                <i :style="{ width: progress(r.uniqueSec, r.durationSec) + '%' }" />
              </div>
              <div class="st-row spread">
                <small
                  >已覆盖 {{ Math.floor(r.uniqueSec || 0) }} 秒
                  {{ r.durationSec ? '· ' + progress(r.uniqueSec, r.durationSec) + '%' : '' }}</small
                >
                <small v-if="replayed(r)">近七天有 {{ replayed(r) }} 个片段被回看</small>
              </div>
            </div>
            <small v-if="r.lastAt">上次打开　{{ dateLabel(r.lastAt) }}</small>
            <div v-if="r.canOpen" class="st-actions">
              <router-link class="primary" :to="materialLink(route, r, kp)">
                {{ segment(r) ? '定位 ' + timeLabel(segment(r).startSec) : '打开材料' }} <Icon name="arrow" />
              </router-link>
              <router-link
                v-if="r.lastSec > 0 && (!r.durationSec || r.lastSec < r.durationSec)"
                class="secondary"
                :to="materialLink(route, r, kp, true)"
                >从 {{ timeLabel(r.lastSec) }} 继续</router-link
              >
            </div>
            <div v-else class="st-row">材料暂时不可用
              <router-link v-if="r.kpIds.length" :to="{name:'KnowledgePointDetail',params:{knowledgePointId:r.kpIds[0]},query:{courseId:context(route).courseId,from:'resources'}}">阅读知识点讲解</router-link>
            </div>
          </div>
        </article>
      </div>
    </div>
  </StudyShell>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { timeLabel, dateLabel, progress } from './presentation'
import Icon from './TrailIcon.vue'
import StudyShell from './StudyShell.vue'
import { context, materialLink, snapshot } from './api'
const route = useRoute(),
  kp = ref(route.query.kpId || ''),
  media = ref(''),
  filter = ref(''),
  error = ref(''),
  loading = ref(true)
const data = ref({ nodes: [], resources: [] })
const segment = (r) => r.segments?.find((s) => s.kpId === kp.value)
const replayed = (r) =>
  data.value.behavior?.filter((w) => w.id === r.id && w.kind === r.kind && w.replays > 0).length
const mediaName = (m) =>
  ({ video: '视频', text: '文本', image: '图片', pdf: 'PDF', ppt: '幻灯片', word: '文档' }[m] || m)
const types = computed(() => [...new Set(data.value.resources.map((r) => r.media))])
const visible = computed(() =>
  data.value.resources
    .filter(
      (r) =>
        (!kp.value || r.kpIds.includes(kp.value)) &&
        (!media.value || r.media === media.value) &&
        (!filter.value || r.lastAt) &&
        (filter.value !== 'resume' || (r.lastSec > 0 && (!r.durationSec || r.lastSec < r.durationSec)))
    )
    .sort((a, b) => (new Date(b.lastAt).getTime() || 0) - (new Date(a.lastAt).getTime() || 0))
)
async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await snapshot(route.params.code)
    if (data.value.unavailable?.includes('resources')) error.value = '课程资源服务暂不可用'
    if (data.value.unavailable?.includes('graph')) kp.value = ''
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.library {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 338px), 1fr));
  gap: 20px;
}
.library .supply {
  padding: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.supply .cover {
  position: relative;
  height: 174px;
  display: grid;
  place-items: center;
  color: #fff9e4;
  background: linear-gradient(#07362d33, #072b2d5c), url('./valley.webp') center 26% / cover;
}
.supply .cover.lesson {
  background-position: center 90%;
  background-size: 140%;
}
.supply .cover.paper {
  background: repeating-linear-gradient(45deg, transparent, transparent 16px, #fff4c81a 17px 18px),
    linear-gradient(140deg, #7a4526, #bf883d);
}
.supply a.cover:hover > svg {
  transform: scale(1.08);
}
.cover > svg {
  transition: transform 0.15s;
  width: 64px;
  height: 64px;
  stroke-width: 1.35;
  filter: drop-shadow(0 2px 5px #082c23);
}
.cover span,
.cover small {
  font-size: 12px;
  position: absolute;
  background: #102e2bd9;
  padding: 4px 10px;
  border-radius: 6px;
  color: #fff8ec;
}
.cover span {
  left: 14px;
  top: 14px;
}
.cover small {
  right: 14px;
  bottom: 14px;
}
.supply-copy {
  padding: 21px;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.supply-copy .meter {
  margin-bottom: 6px;
}
.supply-copy .st-actions {
  margin-top: auto;
  font-size: 14px;
}
</style>

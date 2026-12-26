<template>
  <StudyShell title="资源中心" :point="kp" :error="error" @retry="load">
    <template #summary
      ><div class="st-stat" v-if="all.length">
        学习材料 <strong>{{ visible.length }} / {{ all.length }}</strong>
      </div></template
    >
    <div class="st-stack">
      <PersonalPath v-if="!loading && !term && !chapter && !media && !filter" library :data="data" :history="history" :focus="kp"/>
      <details v-if="!loading && archive.length && !term && !chapter && !media && !filter" class="st-panel archive">
        <summary>已掌握或已复习的错题切片 · {{ archive.length }} 个知识点</summary>
        <router-link v-for="entry in archive" :key="entry.point.kpId" :to="materialLink(route,entry.clip.video,entry.point.kpId)">
          <Icon name="play"/> {{entry.point.name}} · {{entry.clip.video.title}}　{{segmentText(entry.clip.segment)}}
        </router-link>
      </details>
      <h2 v-if="all.length">全部资源</h2>
      <div v-if="all.length" class="library-filters">
        <input type="search" v-model.trim="term" class="st-input" placeholder="搜索材料名称" aria-label="搜索材料名称" />
        <select v-if="chapters.length" class="st-input" v-model="chapter" aria-label="选择章节">
          <option value="">全部章节</option>
          <option v-for="name in chapters" :key="name">{{ name }}</option>
        </select>
        <select class="st-input" v-model="kp" aria-label="选择知识点">
          <option value="">全部知识点</option>
          <option v-for="p in data.nodes" :key="p.kpId" :value="p.kpId">{{ p.name }}</option>
        </select>
        <select class="st-input" v-model="media" aria-label="选择资源类型">
          <option value="">全部类型</option>
          <option v-for="m in types" :key="m" :value="m">{{ mediaName(m) }}</option>
        </select>
        <select class="st-input" v-model="filter" aria-label="学习记录">
          <option value="">全部资源</option>
          <option value="recent">最近看过</option>
          <option value="resume">继续学习</option>
        </select>
      </div>
      <p v-if="loading">正在读取课程材料…</p>
      <p v-else-if="!error && !visible.length" class="st-panel">
        {{ all.length ? '没有符合条件的材料。' : '本课还没有发布材料。' }}
        <button v-if="all.length" @click="clearFilters">清空筛选</button>
        <router-link v-else :to="{name:'KnowledgeGraph',params:{code:route.params.code}}">去知识图谱看看</router-link>
      </p>
      <div class="library">
        <article v-for="r in visible" :key="r.kind + r.id" class="st-panel supply">
          <component
            :is="r.canOpen ? 'router-link' : 'div'"
            :to="r.canOpen ? materialLink(route, r, kp) : undefined"
            :aria-label="r.canOpen ? '打开' + r.title : undefined"
            class="cover"
            :class="{ paper: r.media !== 'video', lesson: r.kind === 'lesson' }"
          >
            <span>{{ r.kind === 'lesson' ? '课时' : '课程资料' }} · {{ mediaName(r.media) }}</span>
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
                  >已观看 {{ Math.floor(r.uniqueSec || 0) }} 秒
                  {{ r.durationSec ? '· ' + progress(r.uniqueSec, r.durationSec) + '%' : '' }}</small
                >
                <small v-if="replayed(r)">近七天回看了 {{ replayed(r) }} 个片段</small>
              </div>
            </div>
            <details v-if="r.sources.length > 1" class="source-list">
              <summary>同一份材料的 {{ r.sources.length }} 个入口</summary>
              <small>观看进度按入口分别记录。完成任务时，请从任务指定的入口进入。</small>
              <div v-for="source in r.sources" :key="source.kind+source.id">
                <router-link v-if="source.canOpen" :to="materialLink(route, source, kp)">
                  {{ source.kind === 'lesson' ? '课时' : '课程资料' }} · {{ source.title }}
                  {{ boundTask(source) ? '（任务指定）' : '' }} ›
                </router-link>
                <small v-else>{{ source.title }} 暂不可用</small>
              </div>
            </details>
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
import { timeLabel, dateLabel, progress, materialGroups,segmentText } from './presentation'
import Icon from './TrailIcon.vue'
import StudyShell from './StudyShell.vue'
import { context, materialLink, snapshot } from './api'
import {mistakeHistory,clipFor,recommendations} from './personal'
import PersonalPath from './PersonalPath.vue'
const history=ref({rows:[]})
const route = useRoute(),
  kp = ref(route.query.kpId || ''),
  term = ref(''), chapter = ref(''),
  media = ref(''),
  filter = ref(''),
  error = ref(''),
  loading = ref(true)
const data = ref({ nodes: [], resources: [] })
const archive=computed(()=>{
  const active=new Set(recommendations(data.value,history.value.rows).map(x=>x.point.kpId))
  const mistakes=new Set(history.value.rows.map(row=>String(row.knowledgePointId)))
  return data.value.nodes.filter(n=>(!kp.value||n.kpId===kp.value)&&!active.has(n.kpId)&&mistakes.has(n.kpId))
    .map(point=>({point,clip:clipFor(data.value.resources,point.kpId)})).filter(row=>row.clip)
})
const segment = (r) => r.segments?.find((s) => s.kpId === kp.value)
const replayed = (r) =>
  data.value.behavior?.filter((w) => w.id === r.id && w.kind === r.kind && w.replays > 0).length
const mediaName = (m) =>
  ({ video: '视频', text: '文本', image: '图片', pdf: 'PDF', ppt: '幻灯片', word: '文档' }[m] || m)
const types = computed(() => [...new Set(data.value.resources.map((r) => r.media))])
const all = computed(() => materialGroups(data.value.resources, data.value.tasks))
const sections = computed(() => new Map(data.value.nodes.map(n => [n.kpId, n.chapter])))
const chaptersFor = row => [row.chapter, ...row.kpIds.map(id => sections.value.get(id))].filter(Boolean)
const chapters = computed(() => [...new Set(data.value.resources.flatMap(chaptersFor))])
const boundTask = row => data.value.tasks?.some(t => t.material?.kind===row.kind && t.material.id===row.id)
function clearFilters() { term.value = chapter.value = kp.value = media.value = filter.value = '' }
const visible = computed(() => materialGroups(
  data.value.resources
    .filter(
      (r) =>
        (!term.value || String(r.title).toLowerCase().includes(term.value.toLowerCase())) &&
        (!chapter.value || chaptersFor(r).includes(chapter.value)) &&
        (!kp.value || r.kpIds.includes(kp.value)) &&
        (!media.value || r.media === media.value) &&
        (!filter.value || r.lastAt) &&
        (filter.value !== 'resume' || (r.lastSec > 0 && (!r.durationSec || r.lastSec < r.durationSec)))
    )
    .sort((a, b) => (new Date(b.lastAt).getTime() || 0) - (new Date(a.lastAt).getTime() || 0)),
  data.value.tasks
))
async function load() {
  loading.value = true
  error.value = ''
  try {
    const [record,mistakes]=await Promise.all([snapshot(route.params.code),mistakeHistory(route.params.code)])
    data.value=record
    history.value=mistakes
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
.archive summary {cursor:pointer;font-weight:bold}
.archive a {display:block;margin-top:10px}
.library-filters {display:grid;grid-template-columns:1.6fr repeat(4,minmax(0,1fr));gap:12px}
.library-filters .st-input {width:100%;min-width:0}
.source-list {border-block:1px solid #b097603d;padding:10px 0;line-height:1.8;font-size:14px}
.source-list summary {cursor:pointer;color:#1a5649}
.source-list small {display:block;line-height:1.5;margin:6px 0}
@media (max-width:800px){.library-filters{grid-template-columns:1fr 1fr}.library-filters input{grid-column:1/-1}}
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
  background: linear-gradient(#381a1166, #190b06aa), url('../../assets/game/backgrounds/generated/bg-route-map-act1.jpg') center 40% / cover;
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

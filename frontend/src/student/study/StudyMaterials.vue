<template>
  <StudyShell title="资源中心" :error="error" @retry="load">
    <template #summary><span v-if="!loading && !error" class="st-stat">{{ count }} 份资料</span></template>
    <section class="library st-panel">
      <div class="tools">
        <input v-model="term" type="search" class="st-input" aria-label="搜索课程资源" placeholder="搜索章节、课时或资料名称" />
        <select v-model="media" class="st-input" aria-label="选择资源类型">
          <option value="">全部类型</option>
          <option v-for="type in types" :key="type" :value="type">{{ mediaName(type) }}</option>
        </select>
        <select v-model="record" class="st-input" aria-label="学习记录">
          <option value="">全部记录</option>
          <option value="seen">已查看</option>
          <option value="resume">可续播</option>
        </select>
        <button v-if="filtering" class="secondary" @click="clear">清空筛选</button>
      </div>
      <p v-if="loading" role="status">正在读取课程资料…</p>
      <template v-else-if="!error">
        <p v-if="!directory.length">本课程暂无资料。</p>
        <p v-else-if="!count" role="status">没有符合筛选条件的资料。</p>
        <section v-for="chapter in visible" :key="chapter.key" class="chapter">
          <button class="fold" :aria-expanded="expanded(chapter)" @click="toggle(chapter)">
            <Icon name="book" /> {{ chapter.title }} <small>{{ chapter.units.length }} 组</small>
          </button>
          <div v-show="expanded(chapter)">
            <section v-for="unit in chapter.units" :key="unit.key">
              <button class="fold unit" :aria-expanded="expanded(unit)" @click="toggle(unit)">
                {{ unit.title }} <small>{{ unit.rows.length }} 份</small>
              </button>
              <div v-show="expanded(unit)">
                <article v-for="row in unit.rows" :key="row.kind + ':' + row.id" class="supply">
                  <Icon :name="row.media === 'video' ? 'play' : 'book'" />
                  <div class="info">
                    <h2>{{ row.title }}</h2>
                    <small>{{ mediaName(row.media) }}<template v-if="row.durationSec"> · {{ timeLabel(row.durationSec) }}</template></small>
                  </div>
                  <template v-if="row.canOpen">
                    <router-link v-if="resumable(row)" class="resume" :to="link(row, true)">从 {{ timeLabel(row.lastSec) }} 继续</router-link>
                    <router-link class="secondary" :to="link(row)">{{ row.media === 'video' ? '播放' : '打开' }}</router-link>
                  </template>
                  <small v-else>暂不可用</small>
                </article>
              </div>
            </section>
          </div>
        </section>
      </template>
    </section>
  </StudyShell>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import StudyShell from './StudyShell.vue'
import Icon from './TrailIcon.vue'
import { materialLink, snapshot } from './api'
import { resourceDirectory, timeLabel } from './presentation'

const route = useRoute()
const router = useRouter()
const directory = ref([])
const loading = ref(true)
const error = ref('')
const term = ref(String(route.query.search || ''))
const media = ref(route.query.media || '')
const record = ref(route.query.record || '')
const collapsed = ref(String(route.query.closed || '').split(',').filter(Boolean))
const filteredClosed = ref(String(route.query.matchesClosed || '').split(',').filter(Boolean))
const keyword = computed(() => term.value.trim().toLowerCase())
const filtering = computed(() => Boolean(keyword.value || media.value || record.value))
const folds = computed(() => filtering.value ? filteredClosed.value : collapsed.value)
const expanded = item => !folds.value.includes(item.key)
function toggle(item) {
  const list = folds.value
  if (expanded(item)) list.push(item.key)
  else list.splice(list.indexOf(item.key), 1)
}
function clear() {
  term.value = media.value = record.value = ''
}
watch([term, media, record], () => { filteredClosed.value = [] })
watch([term, media, record, collapsed, filteredClosed], () => {
  router.replace({ query: {
    ...route.query, search: term.value || undefined, media: media.value || undefined,
    record: record.value || undefined, closed: collapsed.value.join(',') || undefined,
    matchesClosed: filteredClosed.value.join(',') || undefined
  } })
}, { deep: true })

const mediaName = type => ({
  video: '视频', text: '文本', image: '图片', img: '图片', pdf: 'PDF', ppt: 'PPT 课件', word: '文档'
}[type] || type || '其他')
const types = computed(() => [...new Set(directory.value.flatMap(c => c.units.flatMap(u => u.rows.map(r => r.media))))])
const resumable = row => row.canOpen && row.media === 'video' && row.lastSec > 0 &&
  (!row.durationSec || row.lastSec < row.durationSec)
// 同一内容的课时与上传入口分别记进度，续播必须回到有记录的那个入口。
function matchRow(row, nameMatched) {
  if (media.value && media.value !== row.media) return
  const matches = row.sources.filter(source =>
    (nameMatched || source.title?.toLowerCase().includes(keyword.value)) &&
    (record.value !== 'seen' || source.lastAt) &&
    (record.value !== 'resume' || resumable(source)))
  const available = matches.filter(source => source.canOpen)
  return available.find(resumable) || available.find(source => source.lastAt) || available[0] || matches[0]
}
const visible = computed(() => directory.value.map(chapter => ({
  ...chapter,
  units: chapter.units.map(unit => ({
    ...unit,
    rows: unit.rows.map(row => matchRow(row, !keyword.value ||
      [chapter.title, unit.title].some(title => title?.toLowerCase().includes(keyword.value)))).filter(Boolean)
  })).filter(u => u.rows.length)
})).filter(c => c.units.length))
const count = computed(() => visible.value.reduce((n, c) => n + c.units.reduce((m, u) => m + u.rows.length, 0), 0))
function link(row, resume = false) {
  return materialLink({ params: route.params, query: { from: 'resources' } }, row, undefined, resume)
}
async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await snapshot(route.params.code)
    if (data.unavailable.includes('resources')) error.value = '课程资源服务暂不可用'
    else directory.value = resourceDirectory(data.resources, data.nodes)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.library { padding: clamp(12px, 3vw, 30px); color: #412b18 }
.tools, .supply, .fold { display:flex; align-items:center; gap:12px }
.tools { flex-wrap:wrap; margin-bottom:18px }
.tools input { flex:1 1 240px; min-width:0 }
.tools select { width:auto; flex:0 1 auto }
.chapter { overflow:hidden; border:1px solid #ceb383; border-radius:10px; margin-top:14px }
.library .fold { width:100%; padding:15px 18px; font-size:18px; font-weight:700; text-align:left; background:linear-gradient(105deg,#352619,#594124); color:#fff1ce }
.fold small { color:inherit; margin-left:auto; font-size:13px; font-weight:400; white-space:nowrap }
.fold::after { content:''; border:solid currentColor; border-width:0 2px 2px 0; width:7px; height:7px; transform:rotate(-45deg); margin:0 4px }
.fold[aria-expanded=true]::after { transform:rotate(45deg) }
.library .unit { padding:13px 20px; font-size:16px; background:#efdfbd; color:#53371e; border-top:1px solid #c8ad77 }
.supply { padding:14px 22px; background:#fff9ec; border-top:1px solid #e4d5b7; flex-wrap:wrap }
.supply:hover { background:#fff2d7 }
.supply svg { color:#97521e; width:24px; height:24px }
.info { flex:1; min-width:100px; overflow-wrap:anywhere }
.info h2 { font-size:16px; margin:0 0 4px; color:#3e291a }
.supply small { color:#755537 }
.resume { color:#87441c; text-decoration:underline }
@media(max-width:600px) {
  .supply { padding:12px; gap:10px }
  .info { flex-basis:75% }
  .resume { margin-right:auto }
}
</style>

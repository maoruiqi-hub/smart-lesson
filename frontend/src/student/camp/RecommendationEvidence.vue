<template>
  <details class="evidence" @toggle="onToggle">
    <summary>查看相关学习记录</summary>
    <small v-if="loading" role="status">正在读取学习记录…</small>
    <small v-else-if="failed">暂时无法读取。<button type="button" class="link" @click="load">重新读取</button></small>
    <div v-if="point || grade || replay || reading || task" class="records">
      <router-link v-if="point" :to="graphLink(origin, point.kpId)">
        <span>{{ point.name }}<small>{{ day(point.updatedAt) }}</small></span>
        <strong>{{ point.mastery == null ? '还没练过' : `掌握度 ${point.mastery}%` }} ›</strong>
      </router-link>
      <router-link v-if="grade" :to="{name:'DataCenter',query:{courseId,tab:'grades',taskNo:grade.taskNo}}">
        <span>{{ grade.taskName }}<small>{{ day(grade.gradedAt) }}</small></span>
        <strong>得分率 {{ grade.scorePct }}% ›</strong>
      </router-link>
      <router-link v-if="replay" :to="replay.to">
        <span>{{ replay.title }}<small>近七天 · {{ replay.range }}</small></span>
        <strong>回看 {{ replay.count }} 次 ›</strong>
      </router-link>
      <router-link v-if="reading" :to="reading.to">
        <span>{{ reading.title }}</span><strong>阅读 {{ reading.count }} 次 ›</strong>
      </router-link>
      <router-link v-if="task" :to="taskLink(origin, task.taskNo)">
        <span>{{ task.taskName }}</span><strong>{{ labels[task.state] }} ›</strong>
      </router-link>
    </div>
    <small v-else-if="!loading && !failed">完成练习后，可以在这里查看记录。</small>
  </details>
</template>

<script setup>
import { computed, ref, onBeforeUnmount } from 'vue'
import { getStudentId } from '../../utils/authContext'
import { snapshot, graphLink, materialLink, taskLink, labels, context } from '../study/api'
import { timeLabel } from '../study/presentation'
import { normalizeTrend } from '../guide/model'

const props = defineProps({ courseId:String, focus:Object, trend:Array })
const student = getStudentId()
const study = ref(null), loading = ref(false), failed = ref(false)
let disposed = false
const origin = computed(() => ({params:{code:props.courseId}, query:{from:'home',kpId:props.focus.kpId}}))
const point = computed(() => study.value?.nodes.find(n => n.kpId === props.focus.kpId))
const grade = computed(() => normalizeTrend(props.trend).reverse().find(row =>
  row.taskNo && row.scorePct != null && row.kpIds?.map(String).includes(props.focus.kpId)))
const task = computed(() => study.value?.tasks.find(row =>
  ['pending','returned'].includes(row.state) && row.kpIds.includes(props.focus.kpId) &&
  (row.canSubmit || (row.automatic && row.material))))
const day = value => value && Number.isFinite(Date.parse(value)) ? new Date(value).toLocaleDateString('zh-CN') : ''

// Only link an event to the exact resource it came from, even if a replacement covers the same point.
function lastMaterial(field) {
  if (!study.value) return null
  const kpId = props.focus.kpId
  const rows = study.value.behavior.filter(row => String(row.kpId) === kpId && row[field] > 0)
    .sort((a,b) => b[field] - a[field])
  for (const row of rows) {
    const resource = study.value.resources.find(r => r.canOpen && r.kind === row.kind && r.id === String(row.id))
    if (!resource) continue
    const to = materialLink(origin.value,resource,kpId)
    const item = { to, title:resource.title, count:row[field] }
    if (field === 'replays') {
      if (!(row.startSec >= 0 && row.endSec > row.startSec) || (resource.durationSec && row.endSec > resource.durationSec)) continue
      to.query = context(origin.value,{startSec:String(row.startSec),endSec:String(row.endSec)})
      item.range = `${timeLabel(row.startSec)}–${timeLabel(row.endSec)}`
    } else if (resource.media === 'video') continue
    return item
  }
  return null
}
const replay = computed(() => lastMaterial('replays'))
const reading = computed(() => lastMaterial('visits'))
function onToggle(event) {
  if (event.target.open && !study.value) load()
}
async function load() {
  if (loading.value) return
  loading.value = true
  failed.value = false
  try {
    const result = await snapshot(props.courseId)
    if (!disposed && getStudentId() === student) study.value = result
  } catch { failed.value = true }
  finally { loading.value = false }
}
onBeforeUnmount(() => { disposed = true })
</script>

<style scoped>
.evidence {border-block:1px solid #c7a96648;font-size:14px;line-height:1.5;color:#f1d6a0}
summary {padding:10px 0;cursor:pointer}
.records {display:grid;gap:2px;padding-bottom:10px}
.records a {display:flex;gap:10px;align-items:center;justify-content:space-between;text-decoration:none;color:#f2ebda;padding:7px 8px;background:#ccbf9210}
.records a:hover,.records a:focus-visible {background:#ccbf9227}
.records small {display:block;color:#c1b79d;font-size:12px}
.records strong {flex-shrink:0;color:#f1d293;font-weight:500}
.records span {overflow-wrap:anywhere}
</style>

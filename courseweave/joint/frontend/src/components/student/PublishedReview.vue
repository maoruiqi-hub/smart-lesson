<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ArrowRight, Document, VideoPlay } from '@element-plus/icons-vue'
import type { EChartsOption } from 'echarts'
import { path, read, type Dimension } from '../../api/grading'
import { clock } from '../../api/videoStudy'
import { gradeText } from '../../utils/studentScores'
import ChartFrame from '../ChartFrame.vue'
import StudyPlayer from '../video/StudyPlayer.vue'

interface Resource {
  asset:string; title:string; node?:string; start?:number; end?:number; video?:boolean
}
interface Result {
  chapter?:string; weighted?:number; score?:number
  dimensions?:Partial<Dimension>[]
  points?:{questionId:number; name:string; score:number; maxScore:number}[]
  coverage?:{name:string; status:string; suggestion:string}[]
  questions?:{questionId:number}[]
  strengths?:string[]; issues?:string[]; improvements?:string[]; resources?:Resource[]
}
const props = defineProps<{tid:number; cid?:number|null}>()
const data = ref<Result>()
const video = ref<Resource>()
const error = ref(false)
const content = (s?:string) => s?.trim() === '无' ? '' : s?.trim() || ''
const percentage = (n?:number): n is number => n != null && Number.isFinite(n) && n >= 0 && n <= 100

async function load(){
  error.value = false
  try { data.value = await read<Result>(path(props.tid)+'/feedback') }
  catch { error.value = true }
}
onMounted(load)

const dimensions = computed(() => (data.value?.dimensions ?? []).map((d,i)=>({
  name: content(d.dimensionName),
  label: content(d.dimensionName) || '维度 '+(i+1),
  score: percentage(d.score) ? d.score : null,
  weight: percentage(d.weight) ? d.weight : null,
  reason: content(d.reason),
  improvement: content(d.improvement),
})))
const comments = computed(() => dimensions.value.filter(d=>d.reason || d.improvement))
const adjusted = computed(() => Number.isFinite(data.value?.weighted) && Number.isFinite(data.value?.score)
  && data.value?.weighted !== data.value?.score)
const radar = computed<EChartsOption | null>(() => {
  const rows = dimensions.value
  if (rows.length !== 4 || new Set(rows.map(d=>d.name)).size !== 4 ||
      rows.some(d=>!d.name || d.score == null || d.weight == null)) return null
  return {
    color: ['#315fda'],
    radar: {
      indicator: rows.map(d=>({name:d.name, min:0, max:100})),
      radius: '63%', splitNumber: 4, axisNameGap: 8,
      axisName: {color:'#364760', fontSize:14},
      splitArea: {areaStyle:{color:['#f5f8ff','#fff']}},
      axisLine: {lineStyle:{color:'#d5def1'}},
      splitLine: {lineStyle:{color:'#d5def1'}},
    },
    series: [{
      type: 'radar', silent: true, symbol: 'circle', symbolSize: 7,
      lineStyle: {width:2}, areaStyle: {opacity:0.16},
      data: [{value:rows.map(d=>d.score!)}],
    }],
  }
})
const summary = computed(() => [
  {title:'亮点', text:data.value?.strengths},
  {title:'待改进', text:data.value?.issues},
  {title:'下一步练习', text:data.value?.improvements},
].map(group=>({title:group.title, lines:(group.text ?? []).map(content).filter(Boolean)}))
  .filter(group=>group.lines.length))
const coverage = computed(() => (data.value?.coverage ?? []).map(item=>({
  name:content(item.name), status:content(item.status), suggestion:content(item.suggestion),
})).filter(item=>item.name))
const points = computed(() => {
  const order = new Map(data.value?.questions?.map((q,i)=>[q.questionId, i+1]))
  return data.value?.points?.map(point=>({...point, number:order.get(point.questionId)})) ?? []
})
</script>

<template>
  <section v-if="data" class="published">
    <p v-if="content(data.chapter)" class="chapter">{{ data.chapter }}</p>
    <template v-if="dimensions.length || adjusted">
      <header>
        <h3>{{ dimensions.length === 4 ? '四维表现' : '维度评分' }}</h3>
        <div v-if="adjusted" class="adjustment">
          <span>加权得分 {{ data.weighted }} 分</span>
          <strong>正式成绩 {{ data.score }} 分</strong>
        </div>
      </header>
      <div v-if="dimensions.length" class="performance" :class="{ compared: radar }">
        <ChartFrame v-if="radar" :options="radar" class="radar" role="img"
          :aria-label="dimensions.map(d=>d.name+' '+d.score+' 分').join('，')" />
        <div>
          <article v-for="(d,i) in dimensions" :key="i">
            <strong>{{ d.label }}</strong>
            <span v-if="d.weight != null">权重 {{ d.weight }}%</span>
            <span class="score"><strong>{{ gradeText(d.score) }}</strong> / 100</span>
          </article>
        </div>
      </div>
      <details v-if="comments.length">
        <summary><el-icon><ArrowRight /></el-icon>各维度评语</summary>
        <div v-for="(d,i) in comments" :key="i" class="comment">
          <strong>{{ d.label }}</strong>
          <p v-if="d.reason">{{ d.reason }}</p>
          <p v-if="d.improvement">{{ d.improvement }}</p>
        </div>
      </details>
    </template>
    <div v-for="group in summary" :key="group.title" class="summary">
      <strong>{{ group.title }}</strong>
      <div><p v-for="(line,i) in group.lines" :key="i">{{ line }}</p></div>
    </div>
    <template v-if="coverage.length">
      <h3>知识点表现</h3>
      <div v-for="(item,i) in coverage" :key="i" class="coverage">
        <strong>{{ item.name }}</strong><span v-if="item.status">{{ item.status }}</span>
        <p v-if="item.suggestion">{{ item.suggestion }}</p>
      </div>
    </template>
    <template v-if="points.length">
      <h3>主观题评分明细</h3>
      <div v-for="(point,i) in points" :key="i" class="point">
        <strong v-if="point.number">第 {{ point.number }} 题</strong>
        <span>{{ content(point.name) || '得分点' }}</span>
        <span class="score"><strong>{{ gradeText(point.score) }}</strong> / {{ gradeText(point.maxScore) }}</span>
      </div>
    </template>
    <template v-if="data.resources?.length">
      <h3>建议复习</h3>
      <template v-for="r in data.resources" :key="r.asset">
        <button v-if="r.video || r.start != null || r.asset.startsWith('VIDEO:')" type="button"
          class="resource" @click="video=r">
          <el-icon><VideoPlay /></el-icon>
          <span>{{ r.title || '复习视频' }}<span v-if="r.node"> · {{ r.node }}</span></span>
          <span v-if="r.start != null" class="time">{{ clock(r.start) }}<template v-if="r.end != null"> – {{ clock(r.end) }}</template></span>
        </button>
        <router-link v-else class="resource" :to="{name:'student-resources',query:{resourceId:r.asset.split(':')[1]}}">
          <el-icon><Document /></el-icon>{{ r.title || '复习资料' }}
        </router-link>
      </template>
    </template>
    <el-dialog v-if="video" :model-value="true" :title="video.title || '复习视频'" append-to-body
      width="min(900px,94vw)" @close="video=undefined">
      <StudyPlayer :class-id="cid" :asset="video.asset" :start="video.start" />
    </el-dialog>
  </section>
  <el-button v-else-if="error" link type="primary" @click="load">重新读取评分明细</el-button>
</template>

<style scoped>
.published {
  container-type:inline-size;
  min-width:0;
  color:#24334a;
  font-size:14px;
  line-height:1.7;
  font-variant-numeric:tabular-nums;
  overflow-wrap:anywhere;
}
.published:empty { display:none }
h3 { margin:22px 0 8px; font-size:17px }
p, header h3 { margin:0 }
header, .adjustment, article, .point, .resource { display:flex; align-items:baseline; gap:12px }
header { margin:22px 0 8px; justify-content:space-between; flex-wrap:wrap; gap:6px }
.adjustment { flex-wrap:wrap; gap:4px 12px }
.chapter, .adjustment, article span, .coverage span { color:#52637a }
.adjustment strong, .score strong { color:#315fda }
.compared { display:grid; grid-template-columns:minmax(280px,1fr) minmax(0,1.08fr); gap:20px; align-items:center }
.performance .radar { height:218px }
article, .point { padding:10px 0 }
article + article, .point + .point { border-top:1px solid #e6ebf3 }
article > strong { margin-right:auto; font-size:15px }
article span, .score { white-space:nowrap }
.score { min-width:84px; text-align:right; color:#52637a }
.score strong { font-size:17px }
.point .score { margin-left:auto }
summary { display:flex; align-items:center; gap:6px; width:fit-content; cursor:pointer; padding:8px 0; color:#315fda }
summary::-webkit-details-marker { display:none }
details[open] summary .el-icon { transform:rotate(90deg) }
.comment, .coverage { margin:8px 0 12px }
.coverage span { margin-left:12px }
.summary { display:grid; grid-template-columns:5em 1fr; gap:12px; margin:10px 0 }
.summary p + p { margin-top:4px }
.resource {
  align-items:center;
  width:100%;
  padding:7px 0;
  background:none;
  border:0;
  color:#315fda;
  text-align:left;
  font:inherit;
  cursor:pointer;
  text-decoration:none;
}
.resource .el-icon { flex:none; font-size:18px }
.resource:hover, summary:hover { text-decoration:underline; text-underline-offset:4px }
.resource:focus-visible, summary:focus-visible { outline:2px solid #315fda; outline-offset:2px }
.time { margin-left:auto; white-space:nowrap }
@container (max-width:590px) {
  .compared { grid-template-columns:1fr; gap:0 }
  article, .point { gap:8px }
}
@container (max-width:320px) {
  .performance .radar { height:198px }
  .resource { flex-wrap:wrap; gap:4px 8px }
  .time { margin-left:26px }
  .summary { display:block }
  .score { min-width:auto }
}
</style>

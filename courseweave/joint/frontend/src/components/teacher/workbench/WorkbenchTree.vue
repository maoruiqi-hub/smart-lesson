<script setup lang="ts">
import { computed, ref, shallowRef, watch, type Component } from 'vue'
import { useRoute, useRouter, type RouteLocationRaw } from 'vue-router'
import { ArrowRight, Calendar, ChatDotRound, Connection, Document, Files, Notebook, TrendCharts, User } from '@element-plus/icons-vue'
import type { TeachingClass } from '../../../api/classes'
import { getKnowledgeAssociations, type KnowledgeAssociations } from '../../../api/knowledge'
import type { MasteryDashboard, MasteryMetric } from '../../../api/mastery'
import type { DashboardOverview } from '../../../api/teacherDashboard'
import type { Row } from '../../../api/teaching'
import { masteryHelp, percentage } from '../../grades/mastery'
import { bloomFor, branchesForPage, classLinks, orderedPoints, pageSize } from './branches'
import { navTips } from './arbor'
import { growthTips } from './sakura'
import GroveCanopy from './GroveCanopy.vue'
import PointDetail from './PointDetail.vue'
import WorkbenchGuide from './WorkbenchGuide.vue'
import { modules, type ModuleId } from './habits'
import { names, rankActions, type ClassContext, type Recommendation } from './recommendations'
import type { useWorkbenchHistory } from './useWorkbenchHistory'

const props = defineProps<{
  growth: boolean
  history: ReturnType<typeof useWorkbenchHistory>
  scope?: string
  now: number
  dashboard?: DashboardOverview
  room?: TeachingClass
  mastery?: MasteryDashboard
  failed: boolean
  lessons?: Row[]
  others: ClassContext[]
  pending: boolean
  partial: boolean
  openQuestions?: number
}>()
const emit = defineEmits<{
  retry: []
  submissions: [id: number, recommended?: boolean]
  lessonTasks: [ids: Set<number> | 'loading' | 'error' | undefined]
}>()
const router = useRouter()
const route = useRoute()
const hover = ref(-1)
const suggested = ref<ModuleId>()
const highlight = computed(() => !props.growth && suggested.value ? modules.indexOf(suggested.value) : -1)
const points = computed(() => orderedPoints(props.mastery?.nodes ?? []))
const byId = computed(() => new Map(points.value.map(point => [point.id, point])))
const roomLabel = computed(() => props.room?.className.replace(/^Python\s*数据分析\s*·\s*/, '') || props.room?.className)
const linkedLessons = computed(() => props.lessons?.filter(({lesson}) => lesson.nodeId && byId.value.has(lesson.nodeId)) ?? [])
const lesson = computed(() => linkedLessons.value.find(row => row.key === route.query.treeLesson))
function chooseLesson(key?: string) {
  const row = linkedLessons.value.find(item => item.key === key)
  void router.replace({ query: { ...route.query, treeLesson: row?.key, point: row?.lesson.nodeId } })
}
const current = computed(() => props.growth
  ? byId.value.get(Number(route.query.point)) ?? points.value[0]
  : byId.value.get(lesson.value?.lesson.nodeId ?? 0))
function choose(point?: MasteryMetric) {
  if (!point) return
  void router.replace({ query: { ...route.query, view:'growth', point:point.id } })
}
const page = computed(() => current.value ? Math.floor(points.value.indexOf(current.value) / pageSize) : 0)
const visible = computed(() => branchesForPage(points.value, page.value))
const selected = computed(() => props.growth ? visible.value.findIndex(n => n && n === current.value) : -1)
const links = shallowRef<KnowledgeAssociations>()
const linkError = ref(false)
const retry = ref(0)
watch([() => current.value?.id, () => props.room?.id, retry], async ([id,classId], _, onCleanup) => {
  links.value = undefined
  linkError.value = false
  if (!id || !classId) return
  let stale = false
  onCleanup(() => { stale = true })
  try {
    const {data} = await getKnowledgeAssociations(id)
    if (!stale) links.value = classLinks(data, classId)
  } catch { if (!stale) linkError.value = true }
}, { immediate:true })
watch([links, linkError, lesson, () => props.growth], () => {
  if (props.growth || !lesson.value) return emit('lessonTasks', undefined)
  emit('lessonTasks', links.value ? new Set(links.value.tasks.map(task => task.id)) : linkError.value ? 'error' : 'loading')
})

// Only attach parameters the destination actually reads. Without a lesson,
// modules keep the header's class/semester selection, including "all classes".
const nav = computed(() => {
  const knowledgeNodeId = current.value?.id
  const classId = lesson.value ? props.room?.id : undefined
  const query = { knowledgeNodeId, classId }
  const count = props.dashboard?.kpiCards.find(card => card.label === '学生总人数')?.value
  const entries: Record<ModuleId, { name?:string; icon:Component; to:RouteLocationRaw; count?:string|number; unit?:string }> = {
    students:{ icon:User, to:{path:'/teacher/students',query:{classId}}, count:classId ? undefined : count, unit:'人' },
    resources:{ icon:Files, to:{path:'/teacher/resources',query}, count:links.value?.resources.length, unit:'份' },
    graph:{ icon:Connection, to:{path:'/teacher/knowledge-graph',query:{knowledgeNodeId}} },
    prep:lesson.value
      ? { name:'课堂反馈', icon:ChatDotRound, to:{path:'/teacher/assistant',query:{tab:'checks',classId,lesson:lesson.value.key}} }
      : { icon:Calendar, to:{path:'/teacher/assistant',query:{tab:'today'}} },
    exams:{ icon:Document, to:{path:'/teacher/exams',query:{knowledgeNodeId}}, count:links.value?.questions.length, unit:'题' },
    tasks:{ icon:Notebook, to:{path:'/teacher/tasks',query},
      count:lesson.value ? links.value?.tasks.length : props.dashboard?.recentTasks.length, unit:'项' },
    grades:{ icon:TrendCharts, to:{path:'/teacher/grades',query:{classId}} },
    qa:{ icon:ChatDotRound, to:{path:'/teacher/qa',query:{status:'OPEN'}}, count:props.openQuestions, unit:'条待回复' },
  }
  return modules.map(id => ({ name:names[id], ...entries[id] }))
})
const tips = computed(() => props.growth ? growthTips : navTips)
const enabled = computed(() => props.growth ? visible.value.map(Boolean) : nav.value.map(() => true))
const blooms = computed(() => props.growth ? visible.value.map(bloomFor) : [])
const ranked = computed(() => rankActions({
  now:props.now, visits:props.history.visits.value, room:props.room, lessons:props.lessons,
  feedback:props.history.feedback.value, others:props.others,
  selected:lesson.value, links:links.value, nodes:props.mastery?.nodes,
  tasks:props.dashboard?.recentTasks, openQuestions:props.openQuestions,
  studentCount:Number(props.dashboard?.kpiCards.find(card => card.label === '学生总人数')?.value),
}))
function follow(item: Recommendation) {
  if (item.submission != null) {
    props.history.respond(item.id, 'adopt', item.features)
    return emit('submissions',item.submission,true)
  }
  const to = item.to ?? nav.value[modules.indexOf(item.id)]?.to
  if (!to) return
  props.history.respond(item.id, 'adopt', item.features)
  void router.push(to)
}
function activate(i: number) {
  if (props.growth) choose(visible.value[i])
  else if (nav.value[i] && modules[i]) {
    props.history.record(modules[i])
    void router.push(nav.value[i].to)
  }
}
watch([() => props.growth, page], () => { hover.value = -1 })
</script>

<template>
  <section class="grove" :class="{ empty:growth && !current }" :aria-label="growth ? '知识点成长树' : '功能导航树'">
    <header>
      <h2>{{growth ? roomLabel || '成长树' : '教学导航'}}</h2>
      <el-select v-if="growth && current" :model-value="current.id" filterable aria-label="查找知识点" placeholder="查找知识点"
        @change="choose(byId.get($event))">
        <el-option v-for="p in points" :key="p.id" :value="p.id" :label="p.name">
          {{p.name}} · {{p.code || p.chapter}}
        </el-option>
      </el-select>
      <el-select v-else-if="!growth && linkedLessons.length" :model-value="lesson?.key" clearable @change="chooseLesson"
        aria-label="按课次联动" placeholder="按课次联动">
        <el-option v-for="row in linkedLessons" :key="row.key" :value="row.key" :label="row.lesson.title">
          {{roomLabel}} · {{row.lesson.start.slice(5,16).replace('T',' ')}} · {{row.lesson.title}}
        </el-option>
      </el-select>
    </header>
    <div v-if="growth && !current" class="notice" role="status">
      <template v-if="!room">当前范围暂无开放的教学班</template>
      <template v-else-if="failed">无法加载本班学情<el-button @click="emit('retry')">重新加载</el-button></template>
      <template v-else-if="mastery">本班暂无可查看的知识点</template>
      <el-skeleton v-else animated />
    </div>
    <template v-else>
      <div class="canvas">
        <div class="crown" @mouseleave="hover=-1">
          <GroveCanopy :growth="growth" :hover="hover" :selected="growth ? selected : highlight" :enabled="enabled" :blooms="blooms"
            @activate="activate" @hover="hover=$event" />
          <template v-for="([x,y],i) in tips" :key="i">
            <button v-if="enabled[i]" type="button" class="branch"
              :class="{active:hover===i, point:growth, recommended:highlight===i, 'top-left':i===3, 'top-right':i===4}"
              :style="{'--x':x/8+'%', '--y':(y+35)/6.1+'%', '--row':Math.min(i,7-i)}"
              :aria-pressed="growth ? selected===i : undefined"
              :title="growth && visible[i] ? masteryHelp(visible[i], false) : undefined"
              @click="activate(i)" @focus="hover=i" @blur="hover=-1" @mouseenter="hover=i" @mouseleave="hover=-1">
              <template v-if="growth && visible[i]">
                <span>{{visible[i].name}}</span>
                <small>{{visible[i].stats.valid ? percentage(visible[i].stats.average) : '暂无成绩'}}</small>
              </template>
              <template v-else-if="nav[i]">
                <svg v-if="highlight===i" class="spark" aria-hidden="true" viewBox="0 0 20 20">
                  <circle cx="10" cy="10" r="9" fill="#08796d" stroke="white" stroke-width="1.5"/>
                  <path d="M10 4Q11 9 16 10Q11 11 10 16Q9 11 4 10Q9 9 10 4" fill="#fff2b4"/>
                </svg>
                <el-icon aria-hidden="true"><component :is="nav[i].icon" /></el-icon>
                <span>{{nav[i].name}}</span>
                <b v-if="nav[i].count != null">{{nav[i].count}}<span class="sr-only">{{nav[i].unit}}</span></b>
              </template>
            </button>
          </template>
          <WorkbenchGuide v-if="!growth" :ranked="ranked" :scope="scope" :history="history" :now="now"
            :pending="!lesson && pending" :partial="!lesson && partial"
            @choose="follow" @highlight="suggested=$event" />
        </div>
      </div>
      <footer v-if="growth">
        <span>花开越多，平均得分率越高</span>
        <el-pagination size="small" :current-page="page+1" :page-size="pageSize" :total="points.length"
          layout="prev, slot, next" @current-change="choose(points[($event-1)*pageSize])">
          <span>{{page+1}} / {{Math.ceil(points.length/pageSize)}}</span>
        </el-pagination>
      </footer>
      <footer v-else-if="lesson && current">
        <button type="button" class="lesson-link" @click="choose(current)">
          <span>{{roomLabel}} · {{current.name}}</span> 查看成长树 <el-icon><ArrowRight /></el-icon>
        </button>
        <el-button v-if="linkError" link type="primary" @click="retry++">重试关联</el-button>
        <el-button link type="primary" @click="chooseLesson()">全部课次</el-button>
      </footer>
    </template>
  </section>
  <PointDetail v-if="growth && current && room" :point="current" :class-id="room.id" :links="links"
    :failed="linkError" :tasks="dashboard?.recentTasks" :lessons="linkedLessons"
    @retry="retry++" @submissions="emit('submissions',$event)" @visit="history.record" />
</template>

<style scoped>
.grove {
  display:flex; flex-direction:column; min-width:0; border:1px solid var(--paper-edge);
  background:white; border-radius:16px; padding:14px 18px; overflow:hidden; container-type:inline-size;
}
header, footer { display:flex; align-items:center; justify-content:space-between; gap:10px; min-height:36px }
h2 { margin:0; font-size:16px; color:#20363e; text-overflow:ellipsis; white-space:nowrap; overflow:hidden }
.el-select { width:52%; max-width:240px }
.canvas, .notice { flex:1 0 auto; display:grid; place-items:center; min-width:0; min-height:230px }
.grove.empty { grid-column:1/-1 }
.canvas { container-type:size; flex-basis:clamp(260px,64cqw,388px); grid-template-columns:minmax(0,1fr) }
.crown { position:relative; width:min(100%, 131cqh); min-width:0; aspect-ratio:800 / 610; min-height:246px; container-type:inline-size }
.branch {
  left:var(--x); top:var(--y);
  position:absolute; translate:-50% -50%; display:flex; align-items:center; justify-content:center;
  gap:5px; padding:8px 10px; font-size:14px; line-height:20px; font-weight:600; color:#19483f;
  white-space:nowrap; border:1px solid #c9e3dc; background:white; border-radius:10px;
  box-shadow:0 2px 7px rgb(20 73 66 / 12%); font-variant-numeric:tabular-nums;
  transition:transform .16s ease-out, background-color .16s, color .16s;
}
.branch .el-icon { color:var(--action); font-size:16px }
.branch.recommended { background:#edfcf6; border-color:var(--action); box-shadow:0 0 0 3px rgb(12 147 117 / 13%),0 2px 8px rgb(10 97 79 / 12%) }
.spark { position:absolute; width:18px; height:18px; right:-6px; top:-9px; pointer-events:none }
.branch b { padding:0 5px; background:#e7f6f2; color:var(--action); border-radius:6px; font-size:12px }
.sr-only { position:absolute; clip-path:inset(50%); width:1px; height:1px; overflow:hidden }
.branch.point { display:grid; gap:0; width:min(29%,132px); padding:4px 7px; top:calc(72% - var(--row) * 20%) }
.branch.top-left { left:33% }
.branch.top-right { left:67% }
.point span { overflow:hidden; text-overflow:ellipsis }
.point small { font-weight:500; line-height:17px; color:var(--muted) }
.branch:is(.active,:focus-visible,[aria-pressed=true]) { color:white; background:var(--action); border-color:var(--action) }
.branch:is(.active,:focus-visible,[aria-pressed=true]) :is(small,.el-icon) { color:inherit }
.branch:focus-visible, .lesson-link:focus-visible { outline:2px solid var(--action); outline-offset:3px }
@media (prefers-reduced-motion:no-preference) {
  .branch.recommended { animation:recommend .7s ease-out }
  @keyframes recommend {
    35% { box-shadow:0 0 0 5px rgb(12 147 117 / 20%),0 0 18px rgb(12 147 117 / 25%) }
  }
  .branch.active { transform:translateY(-2px) }
  .branch:active { transform:scale(.97) }
}
footer, .notice { color:var(--muted); font-size:13px }
footer :deep(.el-pagination) { margin:0; font-variant-numeric:tabular-nums }
.lesson-link { display:flex; gap:6px; align-items:center; background:none; border:none; padding:6px 0; color:var(--action); white-space:nowrap; min-width:0 }
.lesson-link span { color:var(--muted); overflow:hidden; text-overflow:ellipsis }
@container (max-width:440px) {
  .branch { padding:7px 8px; font-size:13px; gap:4px; top:calc(68% - var(--row) * 20%) }
  .branch.point { width:29%; font-size:13px }
}
@container (max-width:365px) {
  .branch { padding:6px; font-size:12px; gap:3px; min-height:38px }
  .branch .el-icon { display:none }
  .branch.point { padding:2px 3px; font-size:12px }
  .point small { font-size:11px }
  footer { font-size:12px; gap:4px }
}
@container (max-width:280px) {
  .branch { left:clamp(15%,var(--x),85%) }
  .branch b { padding:0 2px }
  footer { flex-wrap:wrap }
}
@container (max-width:246px) {
  .branch { left:clamp(17%,var(--x),83%) }
  .branch b { display:none }
  .branch.point { width:32% }
}
</style>

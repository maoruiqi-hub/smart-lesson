<script setup lang="ts">
import { attention } from '../../components/grades/attention'
import ListOverview from '../../components/shared/ListOverview.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import WorkbenchTree from '../../components/teacher/workbench/WorkbenchTree.vue'
import { useClassSignals } from '../../components/teacher/workbench/useClassSignals'
import { classLabel, priorityGrade, teachingSlots, type ClassContext } from '../../components/teacher/workbench/recommendations'
import { useWorkbenchHistory } from '../../components/teacher/workbench/useWorkbenchHistory'
import { useUserStore } from '../../stores/user'
import { useListTable, useTableWidth } from '../../composables/useListTable'
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { ArrowDown, Plus, Tickets, OfficeBuilding, User, EditPen, DataLine } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { getDashboardOverview, type DashboardOverview } from '../../api/teacherDashboard'
import { getTeacherQaQuestions } from '../../api/qa'
import { getMastery, type MasteryDashboard } from '../../api/mastery'
import { get, studio, type Row } from '../../api/teaching'
import { scopedClasses, teaching } from '../../stores/teaching'

const router = useRouter()
const route = useRoute()
const user = useUserStore()
const scope = computed(() => {
  const teacher = user.state.user
  if (teacher?.userType !== 'TEACHER' || !teaching.course) return
  return JSON.stringify([teacher.id, teaching.course.id, teaching.semester, teaching.classId])
})
const history = useWorkbenchHistory(() => scope.value)
const now = ref(Date.now())
const tick = () => { now.value = Date.now() }
watch([history.visits, history.feedback], tick)
let timer: number
onMounted(() => {
  timer = window.setInterval(tick, 30_000)
  document.addEventListener('visibilitychange', tick)
})
onBeforeUnmount(() => {
  window.clearInterval(timer)
  document.removeEventListener('visibilitychange', tick)
})
const views = [
  { id:'nav', label:'导航树' },
  { id:'growth', label:'成长树' },
  { id:'tasks', label:'任务列表' },
] as const
const view = computed(() => views.find(v => v.id === route.query.view)?.id ?? 'nav')
function changeView(id: typeof views[number]['id']) {
  void router.replace({ query: { ...route.query, view: id === 'nav' ? undefined : id } })
}
const dashboard = ref<DashboardOverview>()
const indicators = {
  '教学班': { icon: OfficeBuilding, tone: 'blue' },
  '学生总人数': { icon: User, tone: 'primary' },
  '待批改任务': { icon: EditPen, tone: 'warning' },
  '本周到期任务提交率': { icon: DataLine, tone: 'success' },
} as const
const stats = computed(() => (dashboard.value?.kpiCards ?? []).map(card => ({
  label: card.label==='学生总人数'?'学生人数（去重）':card.label,
  value: card.value,
  unit: card.unit,
  noteTitle: '本周一至周日截止的任务，按已提交人次与应交人次计算',
  note: card.expected ? card.submitted + ' / ' + card.expected + ' 人次' : undefined,
  ...(indicators[card.label as keyof typeof indicators] ?? { icon: Tickets, tone: 'primary' as const }),
})))
const failed = ref(false)
const page = ref(Math.max(1, Number.parseInt(String(route.query.page)) || 1))
const filter = ref(['待批改','待发布'].includes(String(route.query.filter)) ? String(route.query.filter) : '')
function submissions(id:number, recommended = false) {
  if (!recommended) history.record('tasks')
  void router.push({path:'/teacher/tasks/'+id+'/submissions',query:{
    fromWorkbench:'1',filter:filter.value || undefined,page:page.value,classId:teaching.classId || undefined,
  }})
}
const lessonTaskIds = shallowRef<Set<number> | 'loading' | 'error'>()
watch(view, () => { lessonTaskIds.value = undefined })
watch(lessonTaskIds, () => { page.value = 1 })
const tasks = computed(() => {
  const all = dashboard.value?.recentTasks ?? []
  const ids = lessonTaskIds.value
  if (typeof ids === 'string') return []
  return ids ? all.filter(t => ids.has(t.id)) : all
})
const filtered = computed(() => tasks.value.filter(t => !filter.value || t.status === filter.value))
const statusFilters = computed(() => {
  const count = (status:string, total?:number) => {
    if (typeof lessonTaskIds.value === 'string') return undefined
    return lessonTaskIds.value ? tasks.value.filter(t => t.status === status).length : total
  }
  return [
    { id:'', label:'全部' },
    { id:'待批改', label:'待批改', count:count('待批改',dashboard.value?.todoCount) },
    { id:'待发布', label:'待发布', count:count('待发布',dashboard.value?.readyCount) },
  ]
})
const emptyTasks = computed(() => {
  if (lessonTaskIds.value === 'loading') return '正在读取关联任务…'
  if (lessonTaskIds.value === 'error') return '未能读取关联任务，请在导航树重试'
  if (filter.value) return '暂无'+filter.value+'任务'
  return lessonTaskIds.value ? '本班暂无关联此知识点的任务' : '当前范围暂无教学任务'
})
async function load() {
  failed.value = false
  try {
    dashboard.value = (await getDashboardOverview({classId:teaching.classId || undefined, semester:teaching.semester || undefined})).data
    page.value = Math.min(page.value, Math.max(1,Math.ceil(filtered.value.length/8)))
  } catch { failed.value = true }
}
const openClasses = computed(() => scopedClasses.value.filter(c => c.status === 'OPEN'))
const prepClass = computed(() => openClasses.value[0])
const { others, pending, partial } = useClassSignals(() => openClasses.value)
const lessons = ref<Row[]>()
const lessonFailed = ref(false)
const mastery = shallowRef<MasteryDashboard>()
const masteryFailed = ref(false)
const overviewClasses = computed<ClassContext[]>(() => prepClass.value
  ? [{room:prepClass.value, lessons:lessons.value, nodes:mastery.value?.nodes}, ...others.value] : [])
const slots = computed(() => teachingSlots(overviewClasses.value))
const next = computed(() => slots.value.find(slot => slot.end > now.value))
const prepLabel = computed(() => {
  const room = next.value?.group.room ?? prepClass.value
  return room ? classLabel(room,overviewClasses.value) : '备课中心'
})
function prepLink(tab:'today'|'evidence', id?:number) {
  // Preparation already defaults to the primary class without changing the global filter.
  return { path:'/teacher/assistant', query:{tab, classId:id !== prepClass.value?.id ? id : undefined} }
}
const lesson = computed(() => {
  const item = next.value?.row.lesson
  if (item) return item.start.slice(5,16).replace('T',' ') + ' · ' + item.title
  if (lessonFailed.value || partial.value) return '查看教学日程'
  return !lessons.value || pending.value ? '教学日程' : '暂无近期课次'
})
const openQuestions = ref<number>()
const questions = ref('待回复')
const grade = computed(() => priorityGrade(overviewClasses.value))
const focus = computed(() => {
  if (!grade.value) {
    if (masteryFailed.value || partial.value) return '查看学情'
    return !mastery.value || pending.value ? '学情与补讲' : '暂无逐题成绩'
  }
  const weak = grade.value.weak
  return weak ? attention(weak)+' · '+weak.name
    : '查看学情'
})
async function loadMastery() {
  const classId = prepClass.value?.id
  if (!classId) return
  masteryFailed.value = false
  try {
    const { data } = await getMastery({classId})
    if (data.classId === classId) mastery.value = data
    else masteryFailed.value = true
  } catch { masteryFailed.value = true }
}
function loadPriorities() {
  const scope = new Set(scopedClasses.value.map(c => c.id))
  getTeacherQaQuestions({status:'OPEN'}).then(({data}) => {
    openQuestions.value = data.filter(q => scope.has(q.classId) && q.status === 'OPEN').length
    questions.value = '待回复 ' + openQuestions.value + ' 条'
  }).catch(() => { questions.value = '查看答疑' })
  const classId = prepClass.value?.id
  if (!classId) return
  get<Row[]>(studio+'/lessons?classId='+classId).then(rows => {
    lessons.value = rows.filter(row => row.lesson.classId === classId)
      .sort((a,b) => a.lesson.start.localeCompare(b.lesson.start))
  }).catch(() => { lessonFailed.value = true })
  void loadMastery()
}
onMounted(() => { void load(); loadPriorities() })
const actions = [
  { label: '查看成绩', path: '/teacher/grades', module:'grades' },
  { label: '上传资源', path: '/teacher/resources?action=upload', module:'resources' },
  { label: '创建试卷', path: '/teacher/exams/compose', module:'exams' },
  { label: '创建教学班', path: '/teacher/classes?action=create' },
] as const
function runAction(path:string) {
  const action = actions.find(item => item.path === path)
  if (action && 'module' in action) history.record(action.module)
  void router.push(path)
}
const repeatedNames = computed(() => {
  const seen = new Set<string>()
  const duplicates = new Set<string>()
  for (const item of teaching.classes) {
    if (seen.has(item.className)) duplicates.add(item.className)
    seen.add(item.className)
  }
  return duplicates
})
const tableWidth = useTableWidth(useListTable(page, filtered))
</script>
<template>
  <section class="sc-page list-page teaching-surface workbench">
    <ListOverview compact title="教学工作台" inline :stats="stats" />
    <div class="sc-head page-band">
      <SegmentedControl label="工作台视图" variant="inline" :options="views" :model-value="view" @update:model-value="changeView" />
      <nav class="priorities" aria-label="近期教学安排">
        <RouterLink :to="prepLink('today',next?.group.room.id)" :title="prepLabel+' · '+lesson" @click="history.record('prep')"><span>{{ prepLabel }}</span>{{ lesson }}</RouterLink>
        <RouterLink :to="prepLink('evidence',grade?.room.id)" :title="grade ? classLabel(grade.room,overviewClasses)+' · '+focus : focus" @click="history.record('grades')">{{ grade && !teaching.classId ? classLabel(grade.room,overviewClasses)+' · ' : '' }}{{ focus }}</RouterLink>
        <RouterLink to="/teacher/qa?status=OPEN" @click="history.record('qa')">{{ questions }}</RouterLink>
      </nav>
      <div class="sc-tools">
        <el-dropdown trigger="click" @command="runAction">
          <el-button text>更多操作<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-for="action in actions" :key="action.path" :command="action.path">
                {{ action.label }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-button type="primary" :icon="Plus" @click="history.record('tasks'); router.push('/teacher/tasks?action=publish')">发布任务</el-button>
      </div>
    </div>
    <div class="desk" :class="{ split:view !== 'tasks' }">
      <WorkbenchTree v-if="view !== 'tasks'" :growth="view === 'growth'" :dashboard="dashboard"
        :history="history" :scope="scope" :now="now"
        :others="others" :pending="pending" :partial="partial || lessonFailed || masteryFailed"
        :room="prepClass" :mastery="mastery" :failed="masteryFailed" :lessons="lessons" :open-questions="openQuestions"
        @retry="loadMastery" @submissions="submissions" @lesson-tasks="lessonTaskIds=$event" />
      <section v-if="view !== 'growth' && dashboard" class="surface-card list-stack">
        <div class="sc-head">
          <h2 v-if="view === 'nav'">{{lessonTaskIds ? '关联任务' : '教学任务'}}</h2>
          <SegmentedControl class="segments" :variant="view === 'nav' ? 'inline' : undefined" label="按任务状态筛选" :model-value="filter"
            :options="statusFilters" @update:model-value="filter = $event; page = 1" />
        </div>
        <el-table ref="listTable" class="list-table" height="100%" scrollbar-always-on :data="filtered.slice((page-1)*8,page*8)"
          :empty-text="emptyTasks" row-key="id">
          <el-table-column label="任务名称" class-name="task-name" min-width="126">
            <template #default="{row}">
              <div class="work-title" :title="row.title">{{row.title}}</div>
              <template v-if="tableWidth < 720">
                <div class="task-meta sc-secondary">
                  <span v-if="!teaching.classId" :title="row.className">{{row.className.replace(/^Python\s*数据分析\s*·\s*/, '') || row.className}}<template v-if="!teaching.semester && repeatedNames.has(row.className)"> · {{ row.semester }}</template></span>
                  <span>{{row.deadline}}</span>
                </div>
                <div v-if="tableWidth < 425" class="task-meta sc-secondary">
                  <span class="state" :data-status="row.status">{{row.status}}</span>
                  <span>已交 {{row.submitted}} / {{row.total}} 人<template v-if="row.rate != null"> · {{row.rate}}%</template></span>
                </div>
              </template>
            </template>
          </el-table-column>
          <template v-if="tableWidth >= 720">
          <el-table-column v-if="!teaching.classId" label="教学班" min-width="125" show-overflow-tooltip>
            <template #default="{ row }">
              <span :title="row.className">{{ row.className.replace(/^Python\s*数据分析\s*·\s*/, '') || row.className }}</span><span v-if="!teaching.semester && repeatedNames.has(row.className)"> · {{ row.semester }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="deadline" label="截止时间" width="124"/>
          <el-table-column label="提交人数" :width="tableWidth < 790 ? 112 : 96">
            <template #default="{row}">{{row.submitted}} / {{row.total}}<span v-if="tableWidth < 790 && row.rate != null" class="sc-secondary">{{row.rate}}%</span></template>
          </el-table-column>
          <el-table-column v-if="tableWidth >= 790" label="提交率" min-width="120"><template #default="{row}"><el-progress v-if="row.rate!==null" :percentage="row.rate" :stroke-width="6" color="#128577"/><span v-else>暂无成员</span></template></el-table-column>
          <el-table-column prop="status" label="状态" width="84">
            <template #default="{row}"><span class="state" :data-status="row.status">{{row.status}}</span></template>
          </el-table-column>
          </template>
          <template v-else-if="tableWidth >= 425">
            <el-table-column label="提交人数" width="98">
              <template #default="{row}">
                {{row.submitted}} / {{row.total}}
                <el-progress v-if="row.rate != null" :percentage="row.rate" :show-text="false" :stroke-width="5" :title="row.rate+'%'" />
              </template>
            </el-table-column>
            <el-table-column label="状态" width="76">
              <template #default="{row}"><span class="state" :data-status="row.status">{{row.status}}</span></template>
            </el-table-column>
          </template>
          <el-table-column width="96" label="操作" fixed="right"><template #default="{row}"><el-button link type="primary" @click="submissions(row.id)">查看提交</el-button></template></el-table-column>
        </el-table>
        <el-pagination v-if="filtered.length>8" v-model:current-page="page" :total="filtered.length" :page-size="8" layout="total, prev, pager, next" />
      </section>
      <el-result v-else-if="view !== 'growth' && failed" icon="warning" title="无法获取教学数据"><template #extra><el-button @click="load">重新加载</el-button></template></el-result>
      <el-skeleton v-else-if="view !== 'growth'" animated />
    </div>
  </section>
</template>
<style scoped src="./teaching-surface.css"></style>
<style scoped>
.priorities { display:flex; flex:1; min-width:0; gap:18px; align-items:center }
.priorities a { font-size:14px; color:var(--el-color-primary); font-weight:600; text-decoration:none; overflow:hidden; white-space:nowrap; text-overflow:ellipsis }
.priorities span { margin-right:8px; font-weight:500; color:#526273 }
.priorities a:last-child { flex:none }
.priorities a:first-child { flex-shrink:.7 }
.priorities a:hover { text-decoration:underline }
@media(max-width:760px) {
  .priorities { flex-basis:100%; display:grid; grid-template-columns:minmax(0,1fr) auto; gap:6px 12px }
  .priorities a:first-child { grid-column:1/-1 }
  .priorities a { max-width:100%; font-size:13px }
}
.workbench.sc-page {
  gap:var(--page-gap); color:var(--ink);
  container: workbench / inline-size;
}
.desk { display:grid; flex:1 0 auto; grid-template-columns:minmax(0,1fr); gap:var(--page-gap) }
.desk.split { grid-template-columns:minmax(0, 47fr) minmax(0, 53fr) }
.split .list-stack { padding-inline:clamp(12px,1.5vw,20px) }
.task-meta { display:flex; gap:2px 10px; flex-wrap:wrap; font-weight:400; font-size:13px; line-height:20px; margin-top:2px }
.task-meta span { overflow-wrap:anywhere }
@container (max-width:900px) {
  .priorities { flex-basis:100%; order:1 }
}
@container (max-width:770px) {
  .desk.split { grid-template-columns:minmax(0,1fr) }
  .split .list-stack { min-height:396px }
}
@container (max-width:540px) {
  .priorities { order:0 }
  .split .list-stack { padding-inline:8px }
  .split .sc-head h2 { display:none }
}
.list-stack { padding:0 var(--gutter) 14px; border-radius:16px }
.page-band :deep(.el-button) { height:36px }
.list-stack > .sc-head { padding:14px 0; margin:0 }
.sc-head h2 { display:flex; align-items:center; gap:8px; font-size:16px; font-weight:700; color:#20363e }
.workbench .el-table {
  --el-table-header-text-color:#40565f;
  --el-table-text-color:#34474f;
}
.workbench :deep(.el-table .cell) { line-height:23px }
.work-title { display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:2; overflow:hidden; overflow-wrap:anywhere }
:deep(.task-name .cell) { font-weight:600; color:var(--ink) }
:deep(.el-progress__text) { font-size:13px !important; color:#4e5969; min-width:36px }
:deep(.el-button.is-link) { font-weight:600 }
.state { font-size:13px; font-weight:600 }
.state[data-status="待批改"] { color:#ae5600 }
.state[data-status="已完成"] { color:#078661 }
.state[data-status="进行中"] { color:#315cbf }
@media (max-width:800px) {
  .sc-tools { gap:6px }
}
@media (max-width:600px) {
  .sc-tools { display:grid; width:100%; grid-template-columns:repeat(2,minmax(0,1fr)) }
  .sc-tools :deep(.el-dropdown .el-button) { width:100% }
  .list-stack > .sc-head { padding:12px 0 }
  .list-stack { padding-inline:8px }
  .list-stack :deep(.el-pagination) { justify-content:center }
}

@media (max-height:600px) and (min-width:761px) {
  .list-stack > .sc-head { padding:4px 0 }
  .list-stack { padding-bottom:6px }
  .list-stack > .el-table.list-table { flex-basis:128px }
  .page-band :deep(.el-button) { height:30px }
}
</style>

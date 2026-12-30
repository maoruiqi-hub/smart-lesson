<script setup lang="ts">
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'
import ListOverview from '../../components/shared/ListOverview.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { User, DataLine, CircleCheck, Medal, EditPen } from '@element-plus/icons-vue'

import { useListTable } from '../../composables/useListTable'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { Download, Refresh, Search, Promotion, Filter } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { teaching, scopedClasses, selectScope } from '../../stores/teaching'
import { useUserStore } from '../../stores/user'
import { getBook, downloadBook, type BookFilter, type BookStudent, type BookTask, type Book, type GradeRecord } from '../../api/gradebook'
import { errorText, type ReviewRef } from '../../api/gradeActions'
import { fmt, pct, dateTime, states, statusChoices, taskTypes, validRange } from '../../components/grades/gradeLabels'
import GradeAnalytics from '../../components/grades/GradeAnalytics.vue'
import GradeRecordDialog from '../../components/grades/GradeRecordDialog.vue'
import GradeReview from '../../components/grades/GradeReview.vue'
import StudentGradeDrawer from '../../components/grades/StudentGradeDrawer.vue'
import WeightForm from '../../components/grades/WeightForm.vue'
import PublishGrades from '../../components/grades/PublishGrades.vue'
import MasteryPanel from '../../components/grades/MasteryPanel.vue'

const tabs={student:'学生成绩',tasks:'任务成绩',analysis:'班级学情',mastery:'知识点分析',weights:'成绩组成'}
type Tab = keyof typeof tabs
const tabOptions = (Object.keys(tabs) as Tab[]).map((id, i) => ({
  id, label: tabs[id], short: ['学生','任务','学情','知识点','组成'][i],
}))
type Target = ReviewRef & {name:string}
const route=useRoute(),router=useRouter(),user=useUserStore()
const classId=computed(()=>teaching.classId || (scopedClasses.value.length===1 ? scopedClasses.value[0]?.id : null))
const tab=ref<Tab>('student')
const book=ref<Book>()
const current=ref<BookFilter>({}), draft=ref<BookFilter>({})
const pending=ref(false),downloading=ref(false), error=ref('')
const expanded=ref(false)
const selected=ref<BookTask[]>([]), targets=ref<number[]>([])
const studentId=ref<number|null>(null),detail=ref<Target|null>(null),review=ref<Target|null>(null)
const revision=ref(0)
const stats=computed(()=>book.value?.stats)
const task=computed(()=>book.value?.tasks.find(r=>r.taskId===current.value.taskId))
const tasks=computed(()=>(book.value?.tasks ?? []).filter(r=>!draft.value.taskType || r.taskType===draft.value.taskType))
const taskRows=computed(()=>(book.value?.tasks ?? []).filter(t=>{
  const f=current.value
  if (f.taskType&&t.taskType!==f.taskType || f.taskId&&t.taskId!==f.taskId) return false
  if (f.status==='PUBLISHED')return t.published
  if (f.status==='UNPUBLISHED')return !t.published
  return true
}).slice().reverse())
const tableMode=computed(()=>tab.value==='student' || tab.value==='tasks' && !!task.value)
const rangeValid=computed(()=>validRange(draft.value.minScore,draft.value.maxScore))
const possibleTypes=computed(()=>[...new Set(book.value?.tasks.map(t=>t.taskType) || [])])
const canExport=computed(()=>tableMode.value || tab.value==='analysis')
const statusList=computed(()=>tab.value==='tasks'&&!draft.value.taskId
  ? statusChoices.filter(s=>s.value==='PUBLISHED'||s.value==='UNPUBLISHED') : statusChoices)
const taskPage=ref(1)
const page=ref(1),pageSize=ref(10)
function paginate(next:number,size:number){
  if (pending.value || next===book.value?.page && size===book.value?.pageSize)return
  apply({...current.value,page:next,pageSize:size})
}
let epoch=0
function changeClass(id:number){
  if(user.state.user) selectScope(user.state.user.id,teaching.semester,id)
}
function syncUrl(){
  const query:LocationQueryRaw={tab:tab.value}
  for(const [key,value] of Object.entries(current.value)) {
    if(value!=null&&value!=='')query[key]=String(value)
  }
  void router.replace({path:'/teacher/grades',query})
}
function initial(){
  const q=route.query
  const filter:BookFilter={}
  const num=(key:string)=>q[key]!=null && Number.isFinite(Number(q[key])) ? Number(q[key]) : undefined
  filter.page=Number.isInteger(num('page')) && num('page')!>0 ? num('page') : 1
  filter.pageSize=[10,20,50,100].includes(Number(q.pageSize))?Number(q.pageSize):10
  filter.keyword=typeof q.keyword==='string'?q.keyword:undefined
  filter.taskType=typeof q.taskType==='string'?q.taskType:undefined
  filter.taskId=num('taskId')
  filter.status=statusChoices.find(v=>v.value===q.status)?.value
  filter.minScore=num('minScore')
  filter.maxScore=q.action==='risk'?59.99:num('maxScore')
  filter.sort=q.sort==='asc'||q.sort==='desc'?q.sort:undefined
  const requested=String(q.tab)
  tab.value=Object.hasOwn(tabs,requested)?requested as Tab:'student'
  if(tab.value==='analysis')filter.keyword=undefined
  if (num('studentId')) studentId.value=num('studentId')!
  draft.value={...filter}
  current.value=filter
}
async function load() {
  const ticket=++epoch,id=classId.value
  error.value=''
  selected.value=[]
  if(!id){book.value=undefined;return}
  pending.value=true
  try {
    const result=await getBook(id,current.value)
    if(ticket!==epoch || id!==classId.value)return
    if(result.classId!==id) throw new Error('班级数据不匹配，请重新选择。')
    page.value=result.page
    pageSize.value=result.pageSize
    book.value=result
    if(result.total && !result.students.length && result.page>1) apply({...current.value,page:1})
  }catch(e){
    if(ticket===epoch) error.value=errorText(e)
  }finally{if(ticket===epoch)pending.value=false}
}
watch(classId,(id,previous)=>{
  book.value=undefined
  studentId.value=null
  review.value=null
  detail.value=null
  targets.value=[]
  if(!previous) initial()
  else {current.value={page:1,pageSize:10};draft.value={...current.value}}
  if(id) void load()
},{immediate:true})
onBeforeUnmount(()=>{epoch++})
function apply(filters:BookFilter) {
  taskPage.value=1
  current.value={...filters}
  draft.value={...filters}
  syncUrl()
  void load()
}
function search(){
  if(!rangeValid.value)return
  expanded.value=false
  const next={...draft.value,page:1}
  if(tab.value==='tasks' && !next.taskId) {
    next.keyword=undefined
    next.minScore=next.maxScore=undefined
    if(!['PUBLISHED','UNPUBLISHED'].includes(next.status || '')) next.status=undefined
  }
  apply(next)
}
function reset(){
  expanded.value=false
  apply({page:1,pageSize:current.value.pageSize})
}
function publicationHint(t: BookTask) {
  if (t.published) return '成绩已发布'
  if (t.pending) return '还有 ' + t.pending + ' 份待批改'
  if (t.startAt && Date.parse(t.startAt.replace(' ','T')) > Date.now()) return '任务尚未开始'
  if (t.submitted < t.expected && (!t.deadlineAt || Date.parse(t.deadlineAt.replace(' ','T')) > Date.now())) return '仍有学生未提交，请等待截止'
  return ''
}
const hasFinal=computed(()=>book.value?.students.some(s=>s.finalScore!=null))
const scoreText=(n?:number|null)=>n==null?'—':n.toFixed(2)
function switchTab(name:Tab){
  if(tab.value===name)return
  expanded.value=false
  tab.value=name
  const old=current.value
  if (name==='analysis' && old.keyword) {apply({...old,keyword:undefined,page:1});return}
  if (name==='analysis' || name==='student') {draft.value={...old};syncUrl();return}
  if (name==='mastery') {syncUrl();return}
  if(old.taskId||old.status||old.keyword||old.minScore!=null||old.maxScore!=null||old.taskType||old.sort||old.page!==1) reset()
  else {draft.value={...old};syncUrl()}
}
function showTask(id:number) {
  tab.value='tasks'
  apply({page:1,pageSize:current.value.pageSize,taskId:id})
}
function selectRange(min:number,max:number){
  tab.value='student'
  apply({...current.value,page:1,minScore:Math.max(min,current.value.minScore ?? 0),
    maxScore:Math.min(max<100 ? max-0.01 : max,current.value.maxScore ?? 100)})
}
function sortColumn(data:{order:string|null}) {
  apply({...current.value,page:1,sort:data.order==='descending'?'desc':data.order==='ascending'?'asc':undefined})
}
function target(r:GradeRecord,student:BookStudent) {return {taskId:r.taskId,studentId:student.studentId,name:student.name}}
function correction(r:GradeRecord,s:BookStudent){review.value=target(r,s)}
function answer(r:GradeRecord,s:BookStudent){detail.value=target(r,s)}
function submissions(id:number,student?:number){
  void router.push({path:'/teacher/tasks/'+id+'/submissions',query:{fromGrades:'1',studentId:student?.toString()}})
}
function changed(){
  revision.value++
  void load()
}
function saved(bookAfter:Book){
  if(bookAfter.classId!==classId.value)return
  book.value=bookAfter
  changed()
}
async function download() {
  if(!classId.value || downloading.value)return
  downloading.value=true
  try {await downloadBook(classId.value,current.value)}
  catch(e){ElMessage.error(errorText(e))}
  finally{downloading.value=false}
}
const panel = ref<HTMLElement>()
const panelWidth = ref(1200)
const panelHeight = ref(720)
const fitMastery = computed(() => tab.value === 'mastery' && panelHeight.value >= 390 && !narrow.value)
const secondaryCount = computed(() => [
  draft.value.taskType, draft.value.status, draft.value.minScore!=null || draft.value.maxScore!=null,
].filter(Boolean).length)
const narrow = computed(() => panelWidth.value < 660)
const foldTask = computed(() => panelWidth.value < 1020)
const concise = computed(() => panelWidth.value < 1175)
const foldWeights = computed(() => concise.value && panelWidth.value < 362 + (hasFinal.value ? 102 : 0) + 112*(book.value?.weights.length || 0))
const compact = computed(() => panelWidth.value < 1300)
const pinColumns = computed(() => panelWidth.value >= 810)
watch(panel, (element, _, cleanup) => {
  if (!element || typeof ResizeObserver === 'undefined') return
  const observer = new ResizeObserver(([box]) => {
    if (box) {
      panelWidth.value = box.contentRect.width
      panelHeight.value = box.contentRect.height
    }
  })
  observer.observe(element)
  cleanup(() => observer.disconnect())
}, {flush:'post'})
useListTable(tab, page, pageSize, taskPage, book, taskRows)
</script>

<template>
  <div class="sc-page grades list-page">
    <ListOverview v-if="classId && !error && book && stats" title="成绩分析" analytics class="totals" :stats="[
      { label:'有效成绩 / 班级人数', value:stats.count, unit:'/ ' + stats.size + ' 人', icon:User, tone:'blue' },
      { label:task ? '任务平均分' : '阶段平均分', value:scoreText(stats.average), icon:DataLine, tone:'primary' },
      { label:'及格率', value:pct(stats.passRate), icon:CircleCheck, tone:'success' },
      { label:'优秀率', value:pct(stats.excellentRate), icon:Medal, tone:'warning' },
      { label:'待批改', value:stats.pending, second:{label:'待发布',value:stats.ready}, icon:EditPen, tone:'warning' },
    ]" />
    <WorkspaceHeading v-else title="成绩分析" />
    <section v-if="!classId" ref="panel" class="sc-panel list-stack">
      <div class="sc-head"><h2>选择教学班</h2></div>
      <el-table ref="listTable" class="list-table" height="100%" scrollbar-always-on :data="scopedClasses" row-key="id" empty-text="当前学期暂无可管理的教学班">
        <el-table-column v-if="panelWidth<710" label="教学班" min-width="110">
          <template #default="{row}"><b>{{row.className}}</b><div>{{row.semester}} · {{fmt(row.studentCount)}} 人 · {{row.status==='OPEN'?'开放中':'已结课'}}</div></template>
        </el-table-column>
        <template v-else>
        <el-table-column label="教学班" prop="className" min-width="195"/>
        <el-table-column label="学期" prop="semester" min-width="120" />
        <el-table-column label="班级人数" width="120" align="right"><template #default="{row}">{{fmt(row.studentCount)}}</template></el-table-column>
        <el-table-column label="状态" width="110"><template #default="{row}">{{row.status==='OPEN'?'开放中':'已结课'}}</template></el-table-column>
        </template>
        <el-table-column width="100" align="right" label="操作"><template #default="{row}">
          <el-button link type="primary" @click="changeClass(row.id)">查看成绩</el-button>
        </template></el-table-column>
      </el-table>
    </section>
    <el-result v-else-if="error" icon="warning" title="成绩加载失败" :sub-title="error">
      <template #extra><el-button @click="load">重新加载</el-button><el-button @click="reset">清空筛选</el-button></template>
    </el-result>
    <el-skeleton v-else-if="!book || !stats" :rows="9" animated class="sc-panel"/>
    <template v-else>
      <div class="grade-tools">
        <nav aria-label="成绩管理功能">
          <SegmentedControl label="成绩视图" :options="tabOptions" :model-value="tab" @update:model-value="switchTab" />
        </nav>
      <div class="sc-tools">
        <el-popover v-if="book" placement="bottom-end" :width="315" trigger="click" title="成绩统计口径">
          <template #reference><el-button class="method-button" link>统计说明</el-button></template>
          <div class="grade-method">
            <p v-if="task">概览统计当前任务「{{task.taskTitle}}」。</p>
            <p>阶段成绩按已发布分数和有效权重计算。完成全部考核后才显示最终成绩。</p>
            <p>任务成绩按已批改的记录折算成百分制。均分、及格率和优秀率只统计有效成绩，60 分及格，90 分优秀。</p>
            <p>待批改和待发布按提交份数统计。</p>
          </div>
        </el-popover>
        <el-button v-if="book && canExport" :icon="Download" :loading="downloading" :disabled="!!error || pending" @click="download">{{ task?'导出任务成绩':'导出成绩' }}</el-button>
        <el-button v-if="book && tab==='tasks' && task && !task.published" type="primary" :icon="Promotion" :disabled="!!publicationHint(task)" :title="publicationHint(task)" @click="targets=[task.taskId]">发布成绩</el-button>
      </div>
      </div>
      <section ref="panel" class="sc-panel grid-panel list-stack">
        <div :key="tab" class="grade-content" :class="{ 'table-pane': tab==='student'||tab==='tasks'||fitMastery }">
        <template v-if="tab==='mastery'">
          <MasteryPanel :fit-list="fitMastery" :key="revision" :class-id="classId" :task-id="current.taskId"/>
        </template>
        <WeightForm v-else-if="tab==='weights'" :book="book" @saved="saved" />
        <div v-else v-loading="pending" class="results" :class="{ 'list-stack': tab!=='analysis' }">
          <div v-if="tab==='tasks' && task" class="sc-head">
            <h2>{{task.taskTitle}}</h2>
            <div class="sc-tools">
              <span>已交 {{task.submitted}} / {{task.expected}} 人　已批 {{task.graded}} 人</span>
              <el-button type="primary" link @click="submissions(task.taskId)">查看提交与批改</el-button>
              <el-button @click="reset">返回任务列表</el-button>
            </div>
          </div>
          <form class="filters" @submit.prevent="search">
            <div class="primary-fields">
              <el-input v-if="tab==='student' || (tab==='tasks' && task)" v-model="draft.keyword" clearable placeholder="姓名或学号" aria-label="姓名或学号" :prefix-icon="Search" @clear="search"/>
              <el-select v-model="draft.taskId" filterable clearable placeholder="教学任务" aria-label="教学任务" class="task-choice">
                <el-option v-for="item in tasks" :key="item.taskId" :label="item.taskTitle" :value="item.taskId">{{item.taskTitle}} · #{{item.taskId}}</el-option>
              </el-select>
              <div class="sc-tools">
                <el-button :icon="Filter" :aria-expanded="expanded" @click="expanded=!expanded">{{expanded?'收起筛选':'更多筛选'}}{{secondaryCount?' ('+secondaryCount+')':''}}</el-button>
                <el-button native-type="submit" :disabled="!rangeValid">查询</el-button>
                <el-button :icon="Refresh" @click="reset">重置</el-button>
              </div>
            </div>
            <div v-show="expanded" class="secondary-fields">
              <el-select v-model="draft.taskType" placeholder="考核类型" clearable aria-label="考核类型" @change="draft.taskId=undefined">
                <el-option v-for="kind in possibleTypes" :key="kind" :label="taskTypes[kind]||kind" :value="kind"/>
              </el-select>
              <el-select v-model="draft.status" clearable placeholder="成绩状态" aria-label="成绩状态">
                <el-option v-for="option in statusList" :key="option.label" :label="option.label" :value="option.value!"/>
              </el-select>
              <div v-if="tab!=='tasks' || task" class="range">
                <el-input-number v-model="draft.minScore" :controls="false" :precision="2" placeholder="最低分" aria-label="最低分"/>
                <span>至</span><el-input-number v-model="draft.maxScore" :controls="false" :precision="2" placeholder="最高分" aria-label="最高分"/>
              </div>
            </div>
          </form>
          <p v-if="!rangeValid" role="alert" class="invalid">请输入 0 到 100 的分数范围，最低分不能高于最高分。</p>
          <div v-if="task" class="scope"><el-icon><CircleCheck v-if="task.published"/><EditPen v-else/></el-icon>
            <span>{{task.published?'成绩已发布':'成绩未发布，仅教师可见'}}</span>
          </div>
          <GradeAnalytics v-if="tab==='analysis'" :book="book" :filters="current" @range="selectRange" @task="showTask" />
          <template v-else-if="tab==='tasks' && !task">
            <div class="scope">
              <span>共 {{taskRows.length}} 项任务</span>
              <el-button plain type="primary" :disabled="!selected.length" @click="targets=selected.map(t=>t.taskId)">批量发布成绩{{selected.length?'（'+selected.length+'）':''}}</el-button>
            </div>
            <el-table ref="listTable" class="list-table task-results" height="100%" scrollbar-always-on :data="taskRows.slice((taskPage-1)*10,taskPage*10)" row-key="taskId" empty-text="暂无符合条件的教学任务" @selection-change="selected=$event">
              <el-table-column type="selection" width="42" :selectable="(r:BookTask)=>!publicationHint(r)" />
              <el-table-column v-if="narrow" label="任务与成绩" min-width="160">
                <template #default="{row}">
                  <button class="text-button" type="button" @click="showTask(row.taskId)">{{row.taskTitle}}</button>
                  <span class="sc-secondary">{{taskTypes[row.taskType] || row.taskType}} · {{row.totalScore}} 分</span>
                  <span class="sc-secondary">截止 {{dateTime(row.deadlineAt)}}</span>
                  <div class="mobile-counts">
                    <span>已交 {{row.submitted}} / {{row.expected}}</span><span>待批 {{row.pending}} · 已批 {{row.graded}}</span>
                    <span>均分 {{scoreText(row.average)}}</span><span>高 {{scoreText(row.highest)}} · 低 {{scoreText(row.lowest)}}</span>
                  </div>
                  <span class="sc-secondary">{{row.published?'已发布':'未发布'}} · {{row.released}} 人</span>
                  <el-button link type="primary" @click="showTask(row.taskId)">详情</el-button>
                  <el-button link type="primary" @click="submissions(row.taskId)">{{row.published?'查看提交':'批改'}}</el-button>
                  <el-button v-if="!row.published" link type="primary" :title="publicationHint(row)" :disabled="!!publicationHint(row)" @click="targets=[row.taskId]">发布成绩</el-button>
                </template>
              </el-table-column>
              <template v-else>
              <el-table-column :fixed="pinColumns" prop="taskTitle" label="任务名称" min-width="186" show-overflow-tooltip>
                <template #default="{row}">
                  <button type="button" class="text-button" @click="showTask(row.taskId)">{{row.taskTitle}}</button>
                  <span class="sc-secondary">{{taskTypes[row.taskType] || row.taskType}} · {{row.totalScore}} 分</span>
                  <span v-if="compact" class="sc-secondary">截止 {{dateTime(row.deadlineAt)}}</span>
                </template>
              </el-table-column>
              <template v-if="compact">
                <el-table-column label="已交/应交" width="92" align="right"><template #default="{row}">{{row.submitted}} / {{row.expected}}</template></el-table-column>
                <el-table-column label="待批/已批" width="92" align="right"><template #default="{row}">{{row.pending}} / {{row.graded}}</template></el-table-column>
                <el-table-column label="均分" width="126" align="right"><template #default="{row}">
                  {{scoreText(row.average)}}<span class="sc-secondary extremes">高 {{scoreText(row.highest)}} · 低 {{scoreText(row.lowest)}}</span>
                </template></el-table-column>
                <el-table-column label="成绩发布" width="84" align="right"><template #default="{row}">
                  {{row.released}} 人<span class="sc-secondary">{{row.published?'已发布':'未发布'}}</span>
                </template></el-table-column>
              </template>
              <template v-else>
              <el-table-column label="应参加" prop="expected" align="right" width="78"/>
              <el-table-column label="已提交" prop="submitted" align="right" width="78"/>
              <el-table-column label="待批改" prop="pending" align="right" width="78"/>
              <el-table-column label="已批改" prop="graded" align="right" width="78"/>
              <el-table-column label="已发布" prop="released" align="right" width="78"/>
              <el-table-column label="平均分" width="80" align="right"><template #default="{row}">{{scoreText(row.average)}}</template></el-table-column>
              <el-table-column label="最高 / 最低" width="134" align="right"><template #default="{row}">{{scoreText(row.highest)}} / {{scoreText(row.lowest)}}</template></el-table-column>
              <el-table-column label="发布状态" width="98"><template #default="{row}">{{row.published?'已发布':'未发布'}}</template></el-table-column>
              <el-table-column label="截止时间" width="152"><template #default="{row}">{{dateTime(row.deadlineAt)}}</template></el-table-column>
              </template>
              <el-table-column label="操作" align="center" :fixed="pinColumns?'right':false" width="184">
                <template #default="{row}">
                  <div class="table-actions">
                    <el-button link type="primary" @click="showTask(row.taskId)">详情</el-button>
                    <el-button link type="primary" @click="submissions(row.taskId)">{{row.published?'查看提交':'批改'}}</el-button>
                    <el-button v-if="!row.published" link type="primary" :title="publicationHint(row)" :disabled="!!publicationHint(row)" @click="targets=[row.taskId]">发布成绩</el-button>
                  </div>
                </template>
              </el-table-column>
              </template>
            </el-table>
            <el-pagination v-if="taskRows.length>10" :total="taskRows.length" :page-size="10" v-model:current-page="taskPage" layout="total, prev, pager, next"/>
          </template>
          <template v-else>
            <el-table ref="listTable" class="list-table" height="100%" scrollbar-always-on :key="task?.taskId || 'student'" :data="book.students" row-key="studentId" empty-text="没有符合条件的学生"
              :default-sort="current.sort ? {prop:'metric',order:current.sort==='desc'?'descending':'ascending'} : undefined" @sort-change="sortColumn">
              <el-table-column v-if="concise" prop="name" label="姓名 / 学号" :fixed="pinColumns" width="136" show-overflow-tooltip>
                <template #default="{row}">
                  <button type="button" class="text-button" @click="studentId=row.studentId">{{row.name}}</button>
                  <span class="sc-secondary">{{row.studentNo}}</span>
                  <template v-if="!task && foldWeights">
                    <span v-for="(w,i) in book.weights" :key="w.label" class="sc-secondary">{{w.label}} {{w.value}}% · {{scoreText(row.components[i]?.percent)}}</span>
                  </template>
                </template>
              </el-table-column>
              <template v-else>
              <el-table-column prop="studentNo" label="学号" :fixed="pinColumns" width="132" show-overflow-tooltip/>
              <el-table-column prop="name" label="姓名" :fixed="pinColumns" width="115" show-overflow-tooltip>
                <template #default="{row}"><button type="button" class="text-button" @click="studentId=row.studentId">{{row.name}}</button></template>
              </el-table-column>
              </template>
              <template v-if="task">
                <el-table-column prop="metric" label="百分制" sortable="custom" align="right" :width="foldTask?128:112">
                  <template #default="{row}">
                    <b>{{scoreText(row.record?.percent)}}</b>
                    <span v-if="foldTask" class="sc-secondary">{{scoreText(row.record?.score)}} / {{task.totalScore}} 分</span>
                  </template>
                </el-table-column>
                <el-table-column v-if="!foldTask" label="得分 / 满分" align="right" width="130"><template #default="{row}">{{scoreText(row.record?.score)}} / {{task.totalScore}}</template></el-table-column>
                <el-table-column :label="foldTask?'成绩状态 / 提交时间':'提交时间'" width="154">
                  <template #default="{row}">
                    <template v-if="foldTask">{{states[row.record?.status as GradeRecord['status']] || '—'}}</template>
                    <span :class="{ 'sc-secondary':foldTask }">{{dateTime(row.record?.submittedAt)}}</span>
                  </template>
                </el-table-column>
                <el-table-column v-if="!foldTask" label="成绩状态" width="100"><template #default="{row}">{{states[row.record?.status as GradeRecord['status']] || '—'}}</template></el-table-column>
                <el-table-column label="教师评语" min-width="140" show-overflow-tooltip><template #default="{row}">{{row.record?.comment || '—'}}</template></el-table-column>
              </template>
              <template v-else>
                <template v-if="!foldWeights">
                <el-table-column v-for="(w,i) in book.weights" :key="w.label" :label="w.label+' · '+w.value+'%'" :min-width="concise?112:120" align="right" show-overflow-tooltip>
                  <template #default="{row}">{{scoreText(row.components[i]?.percent)}}</template>
                </el-table-column>
                </template>
                <el-table-column prop="metric" label="阶段成绩" sortable="custom" align="right" :min-width="concise?126:124">
                  <template #default="{row}"><b :class="{invalid:row.stageScore!=null && row.stageScore<60}">{{scoreText(row.stageScore)}}</b>
                    <span v-if="concise" class="sc-secondary">完成权重 {{pct(row.completedWeight)}}</span>
                    <template v-if="narrow">
                      <span v-if="hasFinal" class="sc-secondary">最终 {{scoreText(row.finalScore)}}</span>
                      <span class="sc-secondary">{{row.finalScore!=null?'已核算':row.stageScore!=null?'阶段成绩':'暂无成绩'}}</span>
                      <el-button link type="primary" @click="studentId=row.studentId">个人详情</el-button>
                    </template>
                  </template>
                </el-table-column>
                <el-table-column v-if="!concise" label="已完成权重" align="right" width="118"><template #default="{row}">{{pct(row.completedWeight)}}</template></el-table-column>
                <el-table-column v-if="!narrow && hasFinal" label="最终成绩" width="102" align="right">
                  <template #default="{row}">{{scoreText(row.finalScore)}}<span v-if="concise" class="sc-secondary">{{row.finalScore!=null?'已核算':row.stageScore!=null?'阶段成绩':'暂无成绩'}}</span></template>
                </el-table-column>
                <el-table-column v-if="!concise && hasFinal" label="核算状态" width="112"><template #default="{row}">{{row.finalScore!=null?'已核算':row.stageScore!=null?'阶段成绩':'暂无成绩'}}</template></el-table-column>
              </template>
              <el-table-column v-if="task || !narrow" :fixed="pinColumns?'right':false" label="操作" align="center" :width="task ? 190 : 96">
                <template #default="{row}">
                  <div class="table-actions">
                    <template v-if="task && row.record">
                      <el-button link type="primary" @click="answer(row.record,row)">详情</el-button>
                      <el-button link type="primary" @click="submissions(task.taskId,row.studentId)">{{task.published?'查看提交':'批改'}}</el-button>
                      <el-button v-if="task.published && row.record.sourceId && row.record.score!=null" link type="primary" @click="correction(row.record,row)">更正</el-button>
                    </template>
                    <el-button v-else link type="primary" @click="studentId=row.studentId">个人详情</el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
            <el-pagination v-if="book.total" v-model:current-page="page" v-model:page-size="pageSize" :page-sizes="[10,20,50,100]" :total="book.total"
               :layout="narrow?'sizes, prev, next':'total, sizes, prev, pager, next'" @change="paginate" />
          </template>
        </div>
        </div>
      </section>
      <PublishGrades v-model="targets" @published="changed" />
      <StudentGradeDrawer v-model="studentId" :class-id="classId" :revision="revision" @answer="answer" @correct="correction" />
      <GradeRecordDialog v-model="detail" :class-id="classId" :revision="revision" @correct="review=detail" @submissions="detail && submissions(detail.taskId,detail.studentId)"/>
      <GradeReview v-model="review" @saved="changed"/>
    </template>
  </div>
</template>

<style scoped>
.mobile-counts{display:flex;gap:0 12px;flex-wrap:wrap;font-size:12px}
.grid-panel :deep(.task-results th .cell){padding-inline:6px;white-space:nowrap}
.grades{font-variant-numeric:tabular-nums;gap:15px}
.grade-tools { display:flex; align-items:center; gap:10px; flex-wrap:wrap; justify-content:space-between }
.grade-tools :deep(.segment-btn) { padding-inline:clamp(6px, calc(5cqw - 32px), 21px) }
.grade-tools .sc-tools { gap:8px; flex-shrink:0 }
.grade-tools .el-button { margin:0 }
.grade-tools nav { min-width:0 }
@container (min-width:756px) and (max-width:920px) {
  .grade-tools :deep(.segment-btn) { font-size:13px; padding-inline:8px }
  .grade-tools .el-button { padding-inline:9px }
}
@container (max-width:850px) {
  .grade-tools .el-button { padding-inline:6px; font-size:13px }
}
@container (max-width:755px) {
  .grade-tools nav { width:100% }
  .grade-tools .sc-tools { min-height:32px; width:100%; justify-content:flex-end }
  .grade-tools :deep(.segmented-control) { width:100% }
  .grade-tools :deep(.segment-btn) { flex:1 }
  .grade-tools :deep(.segment-btn) { padding-inline:2px; white-space:nowrap }
}
@media (max-height:600px) {
  .grade-tools :deep(.segment-btn) { padding-block:5px }
}
.grade-method p{line-height:1.65;margin:0 0 10px}.grade-method p:last-child{margin:0}
.list-page .scope { margin:0 0 10px }
.text-button:hover { color:var(--el-color-primary) }
.filters { margin-bottom:12px }
.primary-fields,.secondary-fields,.range,.scope { display:flex; align-items:center; flex-wrap:wrap; gap:10px; font-size:13px }
.primary-fields>.el-input,.primary-fields>.el-select,.secondary-fields>.el-select { flex:1 1 145px; max-width:290px; min-width:0 }
.primary-fields .sc-tools { margin-left:auto; gap:8px }
.secondary-fields { margin-top:10px; background:#f6f8fa; padding:10px; border-radius:8px }
.range { gap:6px; color:#526971 }
.range .el-input-number { width:85px }
.scope { color:#526b72; line-height:1.65; gap:6px }
.scope .el-icon { color:var(--el-color-primary) }
.results .sc-tools{font-size:13px;color:#546a74}
.text-button{max-width:100%;overflow:hidden;text-overflow:ellipsis;display:block;white-space:nowrap;color:#056f66;font-weight:500;padding:0;border:0;text-align:left;background:none}
.invalid{color:#b34427}
.grid-panel :deep(.el-table){font-variant-numeric:tabular-nums}
.grid-panel :deep(.el-table td.el-table__cell){padding:11px 0}
.grid-panel :deep(.el-table .cell){padding-inline:10px}
.grid-panel :deep(.el-table .el-button+.el-button){margin-left:9px}
@media(max-width:1460px){
 .grid-panel :deep(.el-table td.el-table__cell){padding:8px 0}
}
.grades{container-type:inline-size}
.method-button{order:2}
.filters .el-button+.el-button { margin-left:0 }
.grades.list-page .grid-panel { flex:1 0 240px; overflow:hidden }
.grade-content{min-height:0;min-width:0;flex:1 1 0;overflow:auto;overscroll-behavior:contain}
.table-pane { display:flex; flex-direction:column }
.table-pane > .list-stack { flex:1 0 auto }
@media (max-height:600px) {
  .grades.list-page .grid-panel { flex-basis:190px; padding-block:8px }
  .results :deep(.el-table.list-table) { flex-basis:105px }
  .grid-panel :deep(.el-table td.el-table__cell) { padding-block:4px }
  .grid-panel :deep(.el-table th.el-table__cell) { padding-block:3px }
  .grades.list-page .grid-panel :deep(.el-table .cell){line-height:17px}
  .grades.list-page .grid-panel .sc-secondary{margin-top:0;line-height:16px}
  .grades.list-page .grid-panel .text-button{line-height:17px}
  .grades.list-page .grid-panel .el-pagination{margin-block:2px}
  .grades .grid-panel .scope { margin-bottom:4px }
  .grade-tools :deep(.segment-btn) { padding-inline:8px }
  .grades.list-page .grid-panel { min-height:0 }
  .results :deep(.el-pagination) { margin-top:4px }
}
.grade-content>.results{min-width:0}
.extremes{font-size:12px}
@container (max-width:665px) {
 .primary-fields,.secondary-fields { gap:6px }
 .primary-fields>.el-input,.primary-fields>.el-select,.secondary-fields>.el-select { max-width:none; flex-basis:45% }
 .primary-fields .sc-tools { margin:0; width:100% }
 .primary-fields .el-button { padding-inline:8px; flex:auto }
 .grades.list-page .grid-panel{padding-inline:10px;min-height:280px}
 .grades .scope{gap:5px}
}
</style>

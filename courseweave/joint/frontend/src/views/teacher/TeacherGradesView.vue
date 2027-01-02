<script setup lang="ts">
import '../../components/grades/assessment.css'
import TablePagination from '../../components/TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { useListTable } from '../../composables/useListTable'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router'
import { Download, Refresh, Search, Promotion } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { teaching, scopedClasses, selectScope } from '../../stores/teaching'
import { useUserStore } from '../../stores/user'
import { getBook, downloadBook, type BookFilter, type BookStudent, type BookTask, type Book, type GradeRecord } from '../../api/gradebook'
import { errorText, type ReviewRef } from '../../api/gradeActions'
import { fmt, pct, dateTime, states, gradeTagType, statusChoices, taskTypes, validRange } from '../../components/grades/gradeLabels'
import TaskCharts from '../../components/grades/TaskCharts.vue'
import ScoreDistribution from '../../components/grades/ScoreDistribution.vue'
import GradePlot from '../../components/grades/GradePlot.vue'
import GradePie from '../../components/grades/GradePie.vue'
import { submissionRate } from '../../components/grades/gradeCharts'
import GradeAnalytics from '../../components/grades/GradeAnalytics.vue'
import GradeRecordDialog from '../../components/grades/GradeRecordDialog.vue'
import GradeReview from '../../components/grades/GradeReview.vue'
import StudentGradeDrawer from '../../components/grades/StudentGradeDrawer.vue'
import WeightForm from '../../components/grades/WeightForm.vue'
import PublishGrades from '../../components/grades/PublishGrades.vue'
import MasteryPanel from '../../components/grades/MasteryPanel.vue'

const tabs={student:'学生成绩',tasks:'任务成绩',analysis:'班级学情',mastery:'知识点分析'}
type Tab = keyof typeof tabs
type Target = ReviewRef & {name:string}
const route=useRoute(),router=useRouter(),user=useUserStore()
const classId=computed(()=>teaching.classId || (scopedClasses.value.length===1 ? scopedClasses.value[0]?.id : null))
const tab=ref<Tab>('student')
const book=ref<Book>()
const current=ref<BookFilter>({}), draft=ref<BookFilter>({})
const pending=ref(false),downloading=ref(false), error=ref('')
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
const weightsOpen=ref(false)
const studentSeries=computed(()=>book.value?.students.map(s=>({
  label:s.name, value:task.value ? s.record?.percent ?? null : s.stageScore, detail:'学号 '+s.studentNo,
})) ?? [])
function openStudent(index:number){
  const student=book.value?.students[index]
  if(student) studentId.value=student.studentId
}
const tableMode=computed(()=>tab.value==='student' || tab.value==='tasks' && !!task.value)
const rangeValid=computed(()=>validRange(draft.value.minScore,draft.value.maxScore))
const possibleTypes=computed(()=>[...new Set(book.value?.tasks.map(t=>t.taskType) || [])])
const canExport=computed(()=>tableMode.value || tab.value==='analysis')
const statusList=computed(()=>tab.value==='tasks'&&!draft.value.taskId
  ? statusChoices.filter(s=>s.value==='PUBLISHED'||s.value==='UNPUBLISHED') : statusChoices)
const {page:classPage,pageSize:classSize,visibleRows:classes}=useTablePage(()=>scopedClasses.value)
const {page:taskPage,pageSize:taskSize,visibleRows:visibleTasks}=useTablePage(()=>taskRows.value)
const narrowScreen=window.matchMedia?.('(max-width: 1399px)')
const compactTasks=ref(narrowScreen?.matches ?? false)
const taskWidths=computed(()=>compactTasks.value
  ? {submission:116,metric:56,status:76,deadline:96}
  : {submission:120,metric:65,status:86,deadline:140})
function resizeTasks(event:MediaQueryListEvent) {
  compactTasks.value=event.matches
}
narrowScreen?.addEventListener('change',resizeTasks)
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
  filter.pageSize=[5,10,20,50,100].includes(Number(q.pageSize))?Number(q.pageSize):10
  filter.keyword=typeof q.keyword==='string'?q.keyword:undefined
  filter.taskType=typeof q.taskType==='string'?q.taskType:undefined
  filter.taskId=num('taskId')
  filter.status=statusChoices.find(v=>v.value===q.status)?.value
  filter.minScore=num('minScore')
  filter.maxScore=q.action==='risk'?59.99:num('maxScore')
  filter.sort=q.sort==='asc'||q.sort==='desc'?q.sort:undefined
  const requested=String(q.tab)
  tab.value=Object.hasOwn(tabs,requested)?requested as Tab:'student'
  weightsOpen.value=requested==='weights'
  if (num('studentId')) studentId.value=num('studentId')!
  draft.value={...filter}
  current.value=filter
}
const listTable=useListTable(tab, page, pageSize, taskPage, taskSize, classPage, classSize, book, taskRows)
async function load() {
  const ticket=++epoch,id=classId.value
  error.value=''
  if (tab.value==='tasks' && !task.value) listTable.value?.clearSelection()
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
  taskPage.value=1
  book.value=undefined
  weightsOpen.value=false
  studentId.value=null
  review.value=null
  detail.value=null
  targets.value=[]
  if(!previous) initial()
  else {current.value={page:1,pageSize:10};draft.value={...current.value}}
  if(id) void load()
},{immediate:true})
onBeforeUnmount(()=>{
  epoch++
  narrowScreen?.removeEventListener('change',resizeTasks)
})
function apply(filters:BookFilter) {
  taskPage.value=1
  current.value={...filters}
  draft.value={...filters}
  syncUrl()
  void load()
}
function search(){
  if(!rangeValid.value)return
  const next={...draft.value,page:1}
  if(tab.value==='tasks' && !next.taskId) {
    next.keyword=undefined
    next.minScore=next.maxScore=undefined
    if(!['PUBLISHED','UNPUBLISHED'].includes(next.status || '')) next.status=undefined
  }
  apply(next)
}
function reset(){
  apply({page:1,pageSize:current.value.pageSize})
}
function switchTab(name:Tab){
  if(tab.value===name)return
  selected.value=[]
  tab.value=name
  const old=current.value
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
  weightsOpen.value=false
  changed()
}
async function download() {
  if(!classId.value || downloading.value)return
  downloading.value=true
  try {await downloadBook(classId.value,current.value)}
  catch(e){ElMessage.error(errorText(e))}
  finally{downloading.value=false}
}
function publicationHint(t: BookTask) {
  if (t.published) return '成绩已发布'
  if (t.pending) return '还有 ' + t.pending + ' 份待批改'
  if (t.startAt && Date.parse(t.startAt.replace(' ','T')) > Date.now()) return '任务尚未开始'
  if (t.submitted < t.expected && (!t.deadlineAt || Date.parse(t.deadlineAt.replace(' ','T')) > Date.now())) return '仍有学生未提交，请等待截止'
  return ''
}
</script>

<template>
  <div class="sc-page grades assessment-scope" :class="{ 'list-page': !classId }">
    <header class="sc-head">
      <h1>成绩分析</h1>
      <div v-if="classId" class="sc-tools">
        <el-popover v-if="book && tab!=='mastery'" placement="bottom-end" :width="315" trigger="click" title="成绩统计口径">
          <template #reference><el-button link>统计说明</el-button></template>
          <div class="grade-method">
            <p>阶段成绩按已发布分数和有效权重计算。完成全部考核后才显示最终成绩。</p>
            <p>任务成绩按已批改的记录折算成百分制。均分、及格率和优秀率只统计有效成绩，60 分及格，90 分优秀。</p>
            <p v-if="tab==='analysis'">教学班对比按各班的成绩权重计算。同卷考试只列出两个班都已发布且有有效成绩的试卷。</p>
          </div>
        </el-popover>
        <el-button v-if="book && canExport" :icon="Download" :loading="downloading" :disabled="!!error || pending" @click="download">{{ task?'导出任务成绩':'导出成绩' }}</el-button>
        <el-button v-if="book && tab==='tasks' && task && !task.published" type="primary" :icon="Promotion" :disabled="!!publicationHint(task)" :title="publicationHint(task)" @click="targets=[task.taskId]">发布成绩</el-button>
      </div>
    </header>
    <section v-if="!classId" class="sc-panel list-stack">
      <div class="sc-head"><h2>选择教学班</h2></div>
      <el-table ref="listTable" class="teacher-table list-table" height="100%" scrollbar-always-on :data="classes" row-key="id" empty-text="当前学期暂无可管理的教学班">
        <el-table-column label="教学班" prop="className" min-width="195"/>
        <el-table-column label="学期" prop="semester" min-width="120" />
        <el-table-column label="班级人数" width="120" align="right"><template #default="{row}">{{fmt(row.studentCount)}}</template></el-table-column>
        <el-table-column label="状态" width="110" align="center"><template #default="{row}"><el-tag size="small" :type="row.status==='OPEN'?'success':'info'">{{row.status==='OPEN'?'开放中':'已结课'}}</el-tag></template></el-table-column>
        <el-table-column width="156" align="center" label="操作"><template #default="{row}">
          <el-button plain size="small" type="primary" @click="changeClass(row.id)">查看成绩</el-button>
        </template></el-table-column>
      </el-table>
      <TablePagination v-model:current-page="classPage" v-model:page-size="classSize" :total="scopedClasses.length"/>
    </section>
    <el-result v-else-if="error" icon="warning" title="成绩加载失败" :sub-title="error">
      <template #extra><el-button @click="load">重新加载</el-button><el-button @click="reset">清空筛选</el-button></template>
    </el-result>
    <el-skeleton v-else-if="!book || !stats" :rows="9" animated class="sc-panel"/>
    <template v-else>
      <section class="grid-panel">
        <nav aria-label="成绩管理功能">
          <el-tabs :model-value="tab" @tab-change="switchTab($event as Tab)">
            <el-tab-pane v-for="(label,key) in tabs" :key="key" :label="label" :name="key"/>
          </el-tabs>
        </nav>
        <template v-if="tab==='mastery'">
          <MasteryPanel fit-list :key="revision" :class-id="classId" :task-id="current.taskId"/>
        </template>
        <div v-else v-loading="pending" class="results">
          <section class="analysis-block grade-filters">
            <div v-if="tab==='tasks' && task" class="sc-head">
              <h2>{{taskTitle(task.taskTitle)}}</h2>
              <div class="sc-tools">
                <span>已交 {{task.submitted}} / {{task.expected}} 人　已批 {{task.graded}} 人</span>
                <el-button type="primary" link @click="submissions(task.taskId)">查看提交与批改</el-button>
                <el-button @click="reset">返回任务列表</el-button>
              </div>
            </div>
            <el-form class="filters" @submit.prevent="search">
              <el-input v-if="tab!=='tasks' || task" v-model="draft.keyword" clearable placeholder="姓名或学号" :prefix-icon="Search" @clear="search"/>
              <el-select v-model="draft.taskType" placeholder="考核类型" clearable aria-label="考核类型" @change="draft.taskId=undefined">
                <el-option v-for="kind in possibleTypes" :key="kind" :label="taskTypes[kind]||kind" :value="kind"/>
              </el-select>
              <el-select v-model="draft.taskId" filterable clearable placeholder="教学任务" aria-label="教学任务" class="task-choice">
                <el-option v-for="item in tasks" :key="item.taskId" :label="taskTitle(item.taskTitle)" :value="item.taskId">
                  <span class="task-option">{{taskTitle(item.taskTitle)}}<span>#{{item.taskId}}</span></span>
                </el-option>
              </el-select>
              <el-select v-model="draft.status" clearable placeholder="成绩状态" aria-label="成绩状态">
                <el-option v-for="option in statusList" :key="option.label" :label="option.label" :value="option.value!"/>
              </el-select>
              <div v-if="tab!=='tasks' || task" class="range">
                <el-input-number v-model="draft.minScore" :controls="false" :precision="2" placeholder="最低分" aria-label="最低分"/>
                <span>至</span><el-input-number v-model="draft.maxScore" :controls="false" :precision="2" placeholder="最高分" aria-label="最高分"/>
              </div>
              <div class="sc-tools">
                <el-button type="primary" native-type="submit" :disabled="!rangeValid">查询</el-button>
                <el-button :icon="Refresh" @click="reset">重置</el-button>
              </div>
            </el-form>
            <p v-if="!rangeValid" role="alert" class="invalid">请输入 0 到 100 的分数范围，最低分不能高于最高分。</p>
          </section>
          <GradeAnalytics v-if="tab==='analysis'" :book="book" :filters="current" :tasks="taskRows"
            @range="selectRange" @task="showTask"/>
          <template v-else-if="tab==='tasks' && !task">
            <TaskCharts v-if="visibleTasks.length" :tasks="visibleTasks" @task="showTask"/>
            <section class="analysis-records">
              <div class="scope">
                <span>任务列表</span>
                <el-button plain type="primary" :disabled="!selected.length" @click="targets=selected.map(t=>t.taskId)">批量发布成绩{{selected.length?'（'+selected.length+'）':''}}</el-button>
              </div>
              <el-table ref="listTable" class="teacher-table list-table task-list" :max-height="taskSize>10?'75vh':undefined" scrollbar-always-on :data="visibleTasks" row-key="taskId" empty-text="暂无符合条件的教学任务" @selection-change="selected=$event">
                <el-table-column type="selection" width="38" reserve-selection :selectable="(r:BookTask)=>!publicationHint(r)" />
                <el-table-column fixed prop="taskTitle" label="任务名称" min-width="138" show-overflow-tooltip>
                  <template #default="{row}">
                    <el-button type="primary" link class="grade-link" :title="taskTitle(row.taskTitle)" @click="showTask(row.taskId)">{{taskTitle(row.taskTitle)}}</el-button>
                    <span class="sc-secondary">{{taskTypes[row.taskType] || row.taskType}}　{{row.totalScore}} 分</span>
                  </template>
                </el-table-column>
                <el-table-column label="已提交 / 应参加" :width="taskWidths.submission" align="right">
                  <template #default="{row}">
                    <div class="submission">{{row.submitted}} / {{row.expected}}</div>
                    <el-progress v-if="row.expected" :percentage="submissionRate(row) ?? 0" :stroke-width="5" :show-text="false"/>
                  </template>
                </el-table-column>
                <el-table-column label="待批改" prop="pending" align="center" :min-width="taskWidths.metric"/>
                <el-table-column label="已批改" prop="graded" align="center" :min-width="taskWidths.metric"/>
                <el-table-column label="已发布" prop="released" align="center" :min-width="taskWidths.metric"/>
                <el-table-column label="平均分" :min-width="taskWidths.metric" align="center"><template #default="{row}">{{fmt(row.average)}}</template></el-table-column>
                <el-table-column label="最高分" :min-width="taskWidths.metric" align="center"><template #default="{row}">{{fmt(row.highest)}}</template></el-table-column>
                <el-table-column label="最低分" :min-width="taskWidths.metric" align="center"><template #default="{row}">{{fmt(row.lowest)}}</template></el-table-column>
                <el-table-column label="发布状态" :min-width="taskWidths.status" align="center">
                  <template #default="{row}"><el-tag size="small" :type="row.published?'success':'info'">{{row.published?'已发布':'未发布'}}</el-tag></template>
                </el-table-column>
                <el-table-column label="截止时间" :width="taskWidths.deadline"><template #default="{row}">{{dateTime(row.deadlineAt)}}</template></el-table-column>
                <el-table-column label="操作" fixed="right" width="208" align="center">
                  <template #default="{row}">
                    <el-button-group size="small">
                      <el-button plain type="primary" @click="showTask(row.taskId)">详情</el-button>
                      <el-button plain type="primary" @click="submissions(row.taskId)">{{row.published?'查看提交':'批改'}}</el-button>
                      <el-button v-if="!row.published" type="primary" plain :disabled="!!publicationHint(row)" :title="publicationHint(row)" @click="targets=[row.taskId]">发布成绩</el-button>
                    </el-button-group>
                  </template>
                </el-table-column>
              </el-table>
              <TablePagination v-model:current-page="taskPage" v-model:page-size="taskSize" :total="taskRows.length"/>
            </section>
          </template>
          <template v-else>
            <el-row class="student-charts" :class="{ 'with-weights':tab==='student' }" :gutter="16">
              <el-col v-if="tab==='student'" :xs="24" :sm="9" :md="8" :lg="7" :xl="6">
                <section class="analysis-block">
                  <div class="sc-head">
                    <h2>成绩组成</h2>
                    <el-button type="primary" link :disabled="pending" @click="weightsOpen=true">设置权重</el-button>
                  </div>
                  <GradePie v-if="book.weights.length" :items="book.weights" title="成绩组成" unit="%"
                    :compact="book.weights.some(w=>w.value<15 || w.label.length>4)"/>
                  <el-empty v-else description="暂无成绩组成" :image-size="60"/>
                </section>
              </el-col>
              <el-col v-else :xs="24" :sm="12" :lg="10">
                <ScoreDistribution class="analysis-block" :stats="stats" task @range="selectRange"/>
              </el-col>
              <el-col v-if="studentSeries.length" :xs="24" :sm="tab==='student'?15:12" :md="tab==='student'?16:12"
                :lg="tab==='student'?17:14" :xl="tab==='student'?18:14">
                <section class="analysis-block comparison">
                  <h2>本页{{task?'任务成绩':'阶段成绩'}}对比</h2>
                  <GradePlot :items="studentSeries" mode="student" :title="task?'任务成绩':'阶段成绩'" @pick="openStudent"/>
                </section>
              </el-col>
            </el-row>
            <section class="analysis-records">
              <el-table ref="listTable" class="teacher-table list-table" :max-height="pageSize>10?'75vh':undefined" scrollbar-always-on :key="task?.taskId || 'student'" :data="book.students" row-key="studentId" empty-text="没有符合条件的学生"
                :default-sort="current.sort ? {prop:'metric',order:current.sort==='desc'?'descending':'ascending'} : undefined" @sort-change="sortColumn">
                <el-table-column prop="studentNo" label="学号" fixed min-width="108" show-overflow-tooltip/>
                <el-table-column prop="name" label="姓名" fixed min-width="86" show-overflow-tooltip>
                  <template #default="{row}"><el-button type="primary" link class="grade-link" @click="studentId=row.studentId">{{row.name}}</el-button></template>
                </el-table-column>
                <template v-if="task">
                  <el-table-column prop="metric" label="百分制" sortable="custom" align="center" width="112"><template #default="{row}"><b>{{fmt(row.record?.percent)}}</b></template></el-table-column>
                  <el-table-column label="得分 / 满分" align="center" width="130"><template #default="{row}">{{fmt(row.record?.score)}} / {{task.totalScore}}</template></el-table-column>
                  <el-table-column label="提交时间" width="154"><template #default="{row}">{{dateTime(row.record?.submittedAt)}}</template></el-table-column>
                  <el-table-column label="成绩状态" width="100" align="center"><template #default="{row}"><el-tag v-if="row.record?.status" size="small" :type="gradeTagType(row.record?.status)">{{states[row.record?.status as GradeRecord['status']]}}</el-tag><span v-else>—</span></template></el-table-column>
                  <el-table-column label="教师评语" min-width="148" show-overflow-tooltip><template #default="{row}">{{row.record?.comment || '—'}}</template></el-table-column>
                </template>
                <template v-else>
                  <el-table-column v-for="(w,i) in book.weights" :key="w.label" :label="w.label" min-width="98" align="center" show-overflow-tooltip>
                    <template #default="{row}">{{fmt(row.components[i]?.percent)}}</template>
                  </el-table-column>
                  <el-table-column prop="metric" label="阶段成绩" sortable="custom" align="center" min-width="112">
                    <template #default="{row}">
                      <b :class="{invalid:row.stageScore!=null && row.stageScore<60}">{{fmt(row.stageScore)}}</b>
                    </template>
                  </el-table-column>
                  <el-table-column label="已完成权重" align="center" min-width="104"><template #default="{row}">{{pct(row.completedWeight)}}</template></el-table-column>
                  <el-table-column label="最终成绩" min-width="90" align="center"><template #default="{row}">{{fmt(row.finalScore)}}</template></el-table-column>
                  <el-table-column label="核算状态" min-width="98" align="center"><template #default="{row}"><el-tag size="small" :type="row.finalScore!=null?'success':row.stageScore!=null?'primary':'info'">{{row.finalScore!=null?'已核算':row.stageScore!=null?'阶段成绩':'暂无成绩'}}</el-tag></template></el-table-column>
                </template>
                <el-table-column fixed="right" label="操作" :width="task ? 210 : 108" align="center">
                  <template #default="{row}">
                    <el-button-group v-if="task && row.record" size="small">
                      <el-button plain type="primary" @click="answer(row.record,row)">详情</el-button>
                      <el-button plain type="primary" @click="submissions(task.taskId,row.studentId)">{{task.published?'查看提交':'批改'}}</el-button>
                      <el-button v-if="task.published && row.record.sourceId && row.record.score!=null" type="primary" plain @click="correction(row.record,row)">更正</el-button>
                    </el-button-group>
                    <el-button v-else plain size="small" type="primary" @click="studentId=row.studentId">个人详情</el-button>
                  </template>
                </el-table-column>
              </el-table>
              <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :page-sizes="[5,10,20,50,100]"
                :total="book.total" :disabled="pending" @change="paginate" />
            </section>
          </template>
        </div>
      </section>
      <el-dialog v-model="weightsOpen" title="设置成绩权重" width="min(920px,94vw)" align-center style="margin-block:auto"
        :close-on-click-modal="false" destroy-on-close @closed="route.query.tab==='weights' && syncUrl()">
        <WeightForm v-if="weightsOpen" :book="book" @saved="saved"/>
      </el-dialog>
      <PublishGrades v-model="targets" @published="changed" />
      <StudentGradeDrawer v-model="studentId" :class-id="classId" :revision="revision" @answer="answer" @correct="correction" />
      <GradeRecordDialog v-model="detail" :class-id="classId" :revision="revision" @correct="review=detail" @submissions="detail && submissions(detail.taskId,detail.studentId)"/>
      <GradeReview v-model="review" @saved="changed"/>
    </template>
  </div>
</template>

<style scoped>
.grades{font-variant-numeric:tabular-nums;gap:15px}
.grade-method p{line-height:1.65;margin:0 0 10px}.grade-method p:last-child{margin:0}
.grade-filters{margin-bottom:16px;padding-block:14px}
.grade-filters .sc-head{margin-bottom:12px}
.grade-filters .invalid{margin:10px 0 0}
@media (max-height: 800px) {
  .grade-filters{padding-block:10px}
}
nav{display:flex;align-items:center;gap:16px;border-bottom:1px solid #dfe9e8;margin-bottom:14px}
nav .el-tabs{flex:1;min-width:0}
nav :deep(.el-tabs__header){margin:0}
nav :deep(.el-tabs__nav-wrap::after){display:none}
nav :deep(.el-tabs__item){height:44px;font-size:15px;padding-inline:15px}
nav :deep(.el-tabs__item.is-active){font-weight:600}
.submission{margin-bottom:5px}
.results{--plot-height:clamp(170px,21vh,238px);--compact-pie-height:var(--plot-height)}
.student-charts{margin-bottom:16px;row-gap:16px}
.student-charts.with-weights{
  --plot-height:clamp(168px,calc(33vh - 84px),336px);
  --pie-height:var(--plot-height);
  --compact-pie-height:var(--plot-height);
}
.student-charts .comparison{display:flex;flex-direction:column}
.comparison :deep(.plot){flex:1 0 var(--plot-height)}
.student-charts .el-col{display:flex;min-width:0}
.student-charts .analysis-block{flex:1}
.student-charts h2{font-weight:600;font-size:16px;line-height:24px;margin:0}
.student-charts .sc-head{margin-bottom:0}
.student-charts :deep(.el-empty){height:var(--plot-height);padding:0}
.filters,.scope{display:flex;align-items:center;gap:10px;flex-wrap:wrap;font-size:13px}
.filters>.el-input{width:166px}
.filters .el-select{width:134px}
.filters .task-choice{width:194px}
.task-option{display:flex;justify-content:space-between;gap:16px}
.task-option span{color:var(--el-text-color-regular);font-weight:400}
.range{display:flex;align-items:center;gap:5px;color:#526971}
.range .el-input-number{width:78px}
.scope{color:#62767d;line-height:1.65;padding:10px 14px;justify-content:space-between}
.results .sc-tools{font-size:13px;color:#546a74}
.grade-link{max-width:100%;justify-content:flex-start;padding:0}
.grade-link :deep(span){display:block;overflow:hidden;text-overflow:ellipsis}
.scope>span{font-size:16px;font-weight:600;color:#213451}
.invalid{color:#b34427}
.grid-panel :deep(.task-list .cell){word-break:normal}
@media(max-width:1399px){
 .grid-panel :deep(.task-list .cell){padding-inline:6px}
}
@media(max-width:1460px){
 .filters{gap:8px}.filters>.el-input{width:146px}.filters .el-select{width:118px}.filters .task-choice{width:165px}
}
</style>

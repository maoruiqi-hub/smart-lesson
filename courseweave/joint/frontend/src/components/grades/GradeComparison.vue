<script setup lang="ts">
import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { computed, ref, watch } from 'vue'
import { teaching } from '../../stores/teaching'
import { getBook, type Book, type BookTask } from '../../api/gradebook'
import { getMastery, type MasteryMetric } from '../../api/mastery'
import { errorText } from '../../api/gradeActions'
import { fmt, pct, dateTime } from './gradeLabels'
import GradeComparisonChart from './GradeComparisonChart.vue'

const props=defineProps<{book:Book}>()
const target=ref<number>()
const alternatives=computed(()=>teaching.classes.filter(c=>c.id!==props.book.classId))
const targetClass=computed(()=>alternatives.value.find(c=>c.id===target.value))
function classLabel(cls:Pick<Book,'className'|'semester'>) {
  return cls.semester && cls.semester!==props.book.semester ? cls.className+'（'+cls.semester+'）' : cls.className
}
watch(alternatives, classes=>{
  if(classes.some(c=>c.id===target.value)) return
  const sameSemester=classes.find(c=>c.semester===props.book.semester)
  target.value=(sameSemester ?? classes[0])?.id
},{immediate:true})
const loading=ref(false),error=ref('')
const books=ref<Book[]>([])
const common=ref<Array<{id:number;name:string; first:MasteryMetric; second:MasteryMetric}>>([])
const node=ref<number>()
const selected=computed(()=>common.value.find(v=>v.id===node.value))
const crossSemester=computed(()=>books.value.some(b=>b.semester!==props.book.semester))
const comparison=computed(()=>books.value.map((book,index)=>({
  id:book.classId,
  label:crossSemester.value ? book.className+'（'+book.semester+'）' : book.className,
  stats:book.stats,
  mastery:(index ? selected.value?.second : selected.value?.first)?.stats.average,
})))
type ExamRow = BookTask & Pick<Book,'classId'|'className'|'semester'>
// 同一试卷可能在一个班开考多次，按试卷分页，保留各场考试。
const papers=computed(()=>{
  const groups=new Map<number,ExamRow[]>()
  for(const {classId,className,semester,tasks} of books.value){
    for(const task of tasks){
      if(!task.published || !task.paperId || task.average==null) continue
      const exams=groups.get(task.paperId) ?? []
      exams.push({...task,classId,className,semester,taskTitle:taskTitle(task.taskTitle)})
      groups.set(task.paperId,exams)
    }
  }
  return [...groups.entries()]
    .filter(([,exams])=>exams.some(exam=>exam.classId!==exams[0]!.classId))
    .sort(([a],[b])=>a-b)
})
const {page:paperPage,pageSize:papersPerPage,visibleRows:visiblePapers}=useTablePage(()=>papers.value,5)
const visibleExams=computed(()=>visiblePapers.value
  .flatMap(([,exams])=>{
    const sameTitle=exams.every(exam=>exam.taskTitle===exams[0]!.taskTitle)
    return exams.map((exam,index)=>({...exam,sameTitle,paperSpan:index===0 ? exams.length : 0}))
  }))
function mergePaper({row,column}:{row:{paperSpan:number;sameTitle:boolean};column:{property:string}}){
  if(column.property==='paperId' || (column.property==='taskTitle' && row.sameTitle)){
    return {rowspan:row.paperSpan,colspan:row.paperSpan ? 1 : 0}
  }
}
let epoch=0
async function load(){
  const ticket=++epoch
  paperPage.value=1
  books.value=[]
  common.value=[]
  node.value=undefined
  error.value=''
  if(target.value==null || target.value===props.book.classId){loading.value=false;return}
  loading.value=true
  try{
    const ids=[props.book.classId,target.value]
    const [pair,mastery]=await Promise.all([
      Promise.all(ids.map(id=>getBook(id,{pageSize:1}))),
      Promise.all(ids.map(id=>getMastery({classId:id}))),
    ])
    if(ticket!==epoch)return
    books.value=pair
    const other=new Map(mastery[1]!.data.nodes.map(n=>[n.id,n]))
    for(const first of mastery[0]!.data.nodes) {
      const second=other.get(first.id)
      if(second && first.stats.valid && second.stats.valid) common.value.push({id:first.id,name:first.name,first,second})
    }
    node.value=common.value[0]?.id
  }catch(e){if(ticket===epoch)error.value=errorText(e)}
  finally{if(ticket===epoch)loading.value=false}
}
watch([target,()=>props.book.classId],load,{immediate:true})
</script>
<template>
  <section v-if="alternatives.length" class="compare">
    <section class="analysis-block">
      <div class="sc-head compare-head">
        <h3>教学班对比</h3>
        <el-form class="choices" @submit.prevent>
          <el-form-item label="对比班级">
            <el-select v-model="target" aria-label="对比教学班" class="class-choice" :filterable="alternatives.length>1">
              <template #label>{{targetClass?.className}}</template>
              <el-option v-for="cls in alternatives" :key="cls.id" :value="cls.id" :label="classLabel(cls)"/>
            </el-select>
          </el-form-item>
          <el-form-item v-if="books.length" label="知识点">
            <el-select v-model="node" class="node-choice" :filterable="common.length>1" aria-label="比较相同知识点"
              :disabled="!common.length" placeholder="暂无共同考查的知识点">
              <el-option v-for="n in common" :key="n.id" :label="n.name" :value="n.id" />
            </el-select>
          </el-form-item>
        </el-form>
      </div>
      <el-skeleton v-if="loading" :rows="3" animated/>
      <el-alert v-else-if="error" type="error" :title="error" :closable="false"/>
      <GradeComparisonChart v-else-if="books.length" :classes="comparison" :knowledge="selected?.name"/>
    </section>
    <section v-if="books.length" class="analysis-records">
      <div class="sc-head exam-head">
        <h3>同卷考试</h3>
      </div>
      <el-table class="teacher-table same-paper" :data="visibleExams" :span-method="mergePaper" empty-text="暂无两班均已发布的同卷成绩">
        <el-table-column label="试卷编号" prop="paperId" width="80" align="center"/>
        <el-table-column label="考试名称" prop="taskTitle" min-width="144"/>
        <el-table-column label="教学班" prop="className" :min-width="crossSemester ? 132 : 152"/>
        <el-table-column v-if="crossSemester" label="学期" prop="semester" min-width="106"/>
        <el-table-column label="考试时间" :min-width="crossSemester ? 118 : 132"><template #default="{row}">{{dateTime(row.startAt)}}</template></el-table-column>
        <el-table-column label="平均分" min-width="74" align="right"><template #default="{row}">{{fmt(row.average)}}</template></el-table-column>
        <el-table-column label="及格率" min-width="74" align="right"><template #default="{row}">{{pct(row.passRate)}}</template></el-table-column>
      </el-table>
      <TablePagination v-model:current-page="paperPage" v-model:page-size="papersPerPage" :total="papers.length" unit="份试卷" aria-label="同卷考试分页"/>
    </section>
  </section>
</template>
<style scoped>
.compare{display:grid;grid-template-columns:minmax(0,1fr);gap:16px}
.compare h3{font-size:16px;font-weight:600;margin:0}
.compare .sc-head{margin-bottom:12px}
.choices{display:flex;gap:10px 20px;max-width:100%;flex-wrap:wrap}
.choices .el-form-item{margin:0;max-width:100%}
.class-choice{width:260px}
.node-choice{width:218px}
.compare .exam-head{margin:0;padding:12px 16px}
@container(max-width:780px){
  .choices{width:100%}
  .choices .el-form-item{flex:1 1 260px}
  .choices .el-select{width:100%}
}
</style>

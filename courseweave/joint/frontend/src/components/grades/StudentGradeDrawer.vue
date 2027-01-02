<script setup lang="ts">
import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { getBook, downloadBook, type Book, type BookStudent, type GradeRecord } from '../../api/gradebook'
import { errorText } from '../../api/gradeActions'
import { dateTime, fmt, pct, states, gradeTagType, taskTypes } from './gradeLabels'
import GradeTrend from './GradeTrend.vue'
import GradePie from './GradePie.vue'
import GradePlot from './GradePlot.vue'
import ExistingRecommendation from './ExistingRecommendation.vue'
import MasteryPanel from './MasteryPanel.vue'

const props=defineProps<{classId:number; revision:number}>()
const id=defineModel<number|null>({required:true})
const emit=defineEmits<{answer:[record:GradeRecord,student:BookStudent]; correct:[record:GradeRecord,student:BookStudent]}>()
const visible=computed({get:()=>id.value!=null,set:v=>{if(!v)id.value=null}})
const loading=ref(false), downloading=ref(false), error=ref(''), active=ref('records')
const data=ref<Book>(), student=computed(()=>data.value?.students[0])
const {page,pageSize,visibleRows}=useTablePage(()=>student.value?.records??[])
const componentScores=computed(()=>student.value?.components.map(c=>({
  label:c.label, value:c.percent, detail:'已考核 '+c.completed+' / '+c.taskCount+' 项 · 贡献 '+fmt(c.contribution,' 分'),
})) ?? [])
let epoch=0
async function load() {
  const ticket=++epoch
  error.value=''
  data.value=undefined
  if(!id.value) return
  loading.value=true
  try {
    const result=await getBook(props.classId,{studentId:id.value})
    if(ticket!==epoch) return
    if(result.classId!==props.classId || result.students.length!==1 || result.students[0]?.studentId!==id.value)
      throw new Error('在当前教学班找不到此学生。')
    data.value=result
  } catch(e){if(ticket===epoch) error.value=errorText(e)}
  finally{if(ticket===epoch) loading.value=false}
}
watch([id,()=>props.classId],()=>{active.value='records';void load()},{immediate:true})
watch(()=>props.revision,load)
async function download() {
  if(!id.value || downloading.value) return
  downloading.value=true
  try {await downloadBook(props.classId,{studentId:id.value})}
  catch(e){ElMessage.error(errorText(e))}
  finally{downloading.value=false}
}
</script>
<template>
  <el-drawer v-model="visible" size="min(1080px,94vw)" title="学生成绩详情" append-to-body destroy-on-close>
    <el-skeleton v-if="loading" :rows="6" animated />
    <el-result v-else-if="error" icon="warning" :title="error"><template #extra><el-button @click="load">重试</el-button></template></el-result>
    <section v-else-if="student && data" class="sc-page student-grades">
      <header class="sc-head">
        <h2>{{student.name}}　{{student.studentNo}}</h2>
        <el-button :icon="Download" :loading="downloading" @click="download">导出个人成绩</el-button>
      </header>
      <div class="analysis-metrics student-metrics">
        <div>阶段成绩<strong>{{fmt(student.stageScore)}}</strong></div>
        <div>已完成权重<strong>{{pct(student.completedWeight)}}</strong></div>
        <div>已发布成绩<strong>{{student.publishedCount}} 项</strong></div>
        <div>最终综合成绩<strong>{{student.finalScore ?? '尚未完成核算'}}</strong></div>
      </div>
      <el-tabs v-model="active">
        <el-tab-pane label="任务记录" name="records">
          <el-table class="teacher-table analysis-records" :data="visibleRows" row-key="taskId" empty-text="暂无任务记录">
            <el-table-column label="任务名称" min-width="146" show-overflow-tooltip>
              <template #default="{row}">{{taskTitle(row.taskTitle)}}<span class="sc-secondary">{{taskTypes[row.taskType] || row.taskType}}{{row.component===taskTypes[row.taskType]?'':'　'+(row.component || '免计入')}}</span></template>
            </el-table-column>
            <el-table-column label="得分 / 满分" width="112" align="right"><template #default="{row}">{{fmt(row.score)}} / {{row.totalScore}}</template></el-table-column>
            <el-table-column label="百分制" width="80" align="right"><template #default="{row}">{{fmt(row.percent)}}</template></el-table-column>
            <el-table-column label="状态" width="96" align="center"><template #default="{row}"><el-tag v-if="row.status" size="small" :type="gradeTagType(row.status)">{{states[row.status as GradeRecord['status']]}}</el-tag><span v-else>—</span></template></el-table-column>
            <el-table-column label="提交时间" width="154"><template #default="{row}">{{dateTime(row.submittedAt)}}</template></el-table-column>
            <el-table-column label="教师评语" min-width="118" show-overflow-tooltip><template #default="{row}">{{row.comment || '—'}}</template></el-table-column>
            <el-table-column label="操作" align="center" width="132" fixed="right">
              <template #default="{row}">
                <el-button plain size="small" type="primary" @click="emit('answer',row,student!)">详情</el-button>
                <el-button v-if="row.published && row.sourceId && row.score != null" plain size="small" type="primary" @click="emit('correct',row,student!)">更正</el-button>
              </template>
            </el-table-column>
          </el-table>
          <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :total="student.records?.length??0"/>
        </el-tab-pane>
        <el-tab-pane label="组成与趋势" name="trend">
          <div v-if="active==='trend'" class="component-panels">
            <section class="analysis-block">
              <h3>总成绩占比</h3>
              <GradePie :items="student.components" title="总成绩占比" unit="%" legend/>
            </section>
            <section class="analysis-block">
              <h3>各项成绩</h3>
              <GradePlot :items="componentScores" mode="component" title="百分制得分"/>
            </section>
          </div>
          <el-table class="teacher-table analysis-records" :data="student.components" empty-text="暂无成绩组成">
            <el-table-column prop="label" label="成绩组成" min-width="128" />
            <el-table-column label="已考核 / 任务数" width="145" align="right"><template #default="{row}">{{row.completed}} / {{row.taskCount}}</template></el-table-column>
            <el-table-column label="累计得分 / 满分" width="155" align="right"><template #default="{row}">{{fmt(row.score)}} / {{fmt(row.totalScore)}}</template></el-table-column>
            <el-table-column label="百分制" width="95" align="right"><template #default="{row}">{{fmt(row.percent)}}</template></el-table-column>
            <el-table-column label="权重" width="95" align="right"><template #default="{row}">{{pct(row.value)}}</template></el-table-column>
            <el-table-column label="贡献分" width="118" align="right"><template #default="{row}">{{fmt(row.contribution)}}</template></el-table-column>
          </el-table>
          <section v-if="active==='trend'" class="analysis-block student-trend">
            <h3>个人与班级成绩变化</h3>
            <GradeTrend :rows="data.trend" individual/>
          </section>
        </el-tab-pane>
        <el-tab-pane label="知识点表现" name="nodes">
          <MasteryPanel v-if="active==='nodes'" :class-id="classId" :student-id="student.studentId"/>
        </el-tab-pane>
        <el-tab-pane label="学习建议" name="recommendation">
          <ExistingRecommendation v-if="active==='recommendation'" :class-id="classId" :student-id="student.studentId"/>
        </el-tab-pane>
      </el-tabs>
    </section>
  </el-drawer>
</template>
<style scoped>
.student-grades{font-variant-numeric:tabular-nums}
.student-grades h3{margin:22px 0 0;font-size:16px}
.component-panels{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px;margin-bottom:16px}
.analysis-block h3{margin:0 0 8px}
.student-trend{margin-top:16px}
@media(max-width:1040px){
  .component-panels{grid-template-columns:1fr}
}
.student-metrics{--metric-columns:4;color:#496165;font-size:14px}
@media(max-width:760px){.student-metrics{--metric-columns:2}}
.student-metrics strong{display:block;font-size:20px;margin-top:7px;color:#163939}
</style>

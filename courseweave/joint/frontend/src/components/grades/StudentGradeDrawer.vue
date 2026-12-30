<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { getBook, downloadBook, type Book, type BookStudent, type GradeRecord } from '../../api/gradebook'
import { errorText } from '../../api/gradeActions'
import { dateTime, fmt, pct, states, taskTypes } from './gradeLabels'
import GradeTrend from './GradeTrend.vue'
import ExistingRecommendation from './ExistingRecommendation.vue'
import MasteryPanel from './MasteryPanel.vue'

const props=defineProps<{classId:number; revision:number}>()
const id=defineModel<number|null>({required:true})
const emit=defineEmits<{answer:[record:GradeRecord,student:BookStudent]; correct:[record:GradeRecord,student:BookStudent]}>()
const visible=computed({get:()=>id.value!=null,set:v=>{if(!v)id.value=null}})
const loading=ref(false), downloading=ref(false), error=ref(''), active=ref('records')
const data=ref<Book>(), student=computed(()=>data.value?.students[0])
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
        <div><h2>{{student.name}}　{{student.studentNo}}</h2>
          <span class="sc-secondary">{{data.className}} · {{data.semester}}</span></div>
        <el-button :icon="Download" :loading="downloading" @click="download">导出个人成绩</el-button>
      </header>
      <div class="student-metrics">
        <div>阶段成绩<strong>{{fmt(student.stageScore)}}</strong></div>
        <div>已完成权重<strong>{{pct(student.completedWeight)}}</strong></div>
        <div>已发布成绩<strong>{{student.publishedCount}} 项</strong></div>
        <div>最终综合成绩<strong>{{student.finalScore ?? '尚未完成核算'}}</strong></div>
      </div>
      <el-tabs v-model="active">
        <el-tab-pane label="任务记录" name="records">
          <el-table :data="student.records || []" row-key="taskId" empty-text="暂无任务记录">
            <el-table-column label="任务名称" min-width="146" show-overflow-tooltip>
              <template #default="{row}">{{row.taskTitle}}<span class="sc-secondary">{{taskTypes[row.taskType] || row.taskType}}{{row.component===taskTypes[row.taskType]?'':' · '+(row.component || '免计入')}}</span></template>
            </el-table-column>
            <el-table-column label="得分 / 满分" width="112" align="right"><template #default="{row}">{{fmt(row.score)}} / {{row.totalScore}}</template></el-table-column>
            <el-table-column label="百分制" width="80" align="right"><template #default="{row}">{{fmt(row.percent)}}</template></el-table-column>
            <el-table-column label="状态" width="96"><template #default="{row}">{{states[row.status as GradeRecord['status']]}}</template></el-table-column>
            <el-table-column label="提交时间" width="154"><template #default="{row}">{{dateTime(row.submittedAt)}}</template></el-table-column>
            <el-table-column label="教师评语" min-width="118" show-overflow-tooltip><template #default="{row}">{{row.comment || '—'}}</template></el-table-column>
            <el-table-column label="操作" width="112" fixed="right">
              <template #default="{row}">
                <el-button link type="primary" @click="emit('answer',row,student!)">详情</el-button>
                <el-button v-if="row.published && row.sourceId && row.score != null" link type="primary" @click="emit('correct',row,student!)">更正</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="组成与趋势" name="trend">
          <el-table :data="student.components" empty-text="暂无成绩组成">
            <el-table-column prop="label" label="成绩组成" min-width="128" />
            <el-table-column label="已考核 / 任务数" width="145" align="right"><template #default="{row}">{{row.completed}} / {{row.taskCount}}</template></el-table-column>
            <el-table-column label="累计得分 / 满分" width="155" align="right"><template #default="{row}">{{fmt(row.score)}} / {{fmt(row.totalScore)}}</template></el-table-column>
            <el-table-column label="百分制" width="95" align="right"><template #default="{row}">{{fmt(row.percent)}}</template></el-table-column>
            <el-table-column label="权重" width="95" align="right"><template #default="{row}">{{pct(row.value)}}</template></el-table-column>
            <el-table-column label="贡献分" width="118" align="right"><template #default="{row}">{{fmt(row.contribution)}}</template></el-table-column>
          </el-table>
          <h3>个人与班级成绩变化</h3>
          <GradeTrend v-if="active==='trend'" :rows="data.trend" individual/>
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
.student-grades .sc-secondary{margin-top:5px}
.student-metrics{display:grid;grid-template-columns:repeat(4,1fr);background:#f3f8f7;border-radius:8px;padding:17px 0;color:#496165;font-size:13px}
.student-metrics>div{padding:0 20px}
.student-metrics>div+div{border-left:1px solid #d9e7e4}
.student-metrics strong{display:block;font-size:20px;margin-top:7px;color:#163939}
</style>

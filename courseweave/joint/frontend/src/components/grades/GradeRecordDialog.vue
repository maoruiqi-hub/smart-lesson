<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { getRecord, type GradeRecord } from '../../api/gradebook'
import { errorText, type ReviewRef } from '../../api/gradeActions'
import QuestionStem from '../shared/QuestionStem.vue'
import QuestionPreview from '../shared/QuestionPreview.vue'
import { fmt, dateTime, states } from './gradeLabels'
const props=defineProps<{classId:number; revision:number}>()
const target=defineModel<(ReviewRef & {name:string})|null>({required:true})
const emit=defineEmits<{correct:[]; submissions:[]}>()
const open=computed({get:()=>!!target.value,set:v=>{if(!v)target.value=null}})
const record=ref<GradeRecord>()
const loading=ref(false),error=ref('')
let epoch=0
async function load(){
  const ticket=++epoch
  record.value=undefined
  error.value=''
  if(!target.value)return
  loading.value=true
  try{
    const data=await getRecord(props.classId,target.value.taskId,target.value.studentId)
    if(ticket===epoch) record.value=data
  }catch(e){if(ticket===epoch)error.value=errorText(e)}
  finally{if(ticket===epoch)loading.value=false}
}
watch([target,()=>props.revision,()=>props.classId],load,{immediate:true})
</script>
<template>
  <el-dialog class="editor-dialog" v-model="open" :title="(target?.name || '')+' · 任务成绩详情'" width="min(830px,94vw)" append-to-body align-center>
    <div class="detail">
      <el-skeleton v-if="loading" animated :rows="4"/>
      <el-result v-else-if="error" :title="error" icon="warning"><template #extra><el-button @click="load">重试</el-button></template></el-result>
      <template v-else-if="record">
        <div class="sc-head"><h2>{{record.taskTitle}}</h2><strong>{{states[record.status]}}　{{fmt(record.score)}} / {{record.totalScore}} 分</strong></div>
        <p>提交于 {{dateTime(record.submittedAt)}}　批改于 {{dateTime(record.gradedAt)}}　发布于 {{dateTime(record.publishedAt)}}</p>
        <p v-if="record.correctedAt">最近更正于 {{dateTime(record.correctedAt)}}</p>
        <section v-if="record.text && !record.questions?.length"><h4>学生提交内容</h4><QuestionStem :stem="record.text"/></section>
        <p v-if="record.knowledgeNodeNames?.length">关联知识点　{{record.knowledgeNodeNames.join('、')}}</p>
        <p v-if="record.comment || !record.questions?.length">教师评语　{{record.comment || '暂无评语'}}</p>
        <article v-for="(q,i) in record.questions" :key="q.questionId">
          <div class="sc-head"><strong>第 {{i+1}} 题　{{q.knowledgeNodeNames?.join('、')}}</strong><strong>{{fmt(q.score)}} / {{q.maxScore}} 分</strong></div>
          <QuestionPreview :stem="q.stem" :options="q.options" :response="q.answer || '未作答'" :comment="q.comment || '暂无评语'" />
        </article>
      </template>
    </div>
    <template #footer>
      <el-button @click="open=false">关闭</el-button>
      <el-button v-if="record" @click="emit('submissions')">{{record.published ? '查看原始提交' : '前往批改'}}</el-button>
      <el-button v-if="record?.published && record.sourceId && record.score != null" type="primary" @click="emit('correct')">更正成绩</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.detail{max-height:calc(100dvh - 180px);overflow:auto;line-height:1.7;color:#435863;padding-right:8px}
.detail article{border-top:1px solid #dbe8e6;padding:16px 0 4px}
.detail strong{color:#125e58}
.detail p{white-space:pre-wrap;overflow-wrap:anywhere;margin:8px 0}
.detail .sc-head{margin-bottom:10px}
</style>

<script setup lang="ts">
import { taskTitle } from '../../utils/taskTitle'
import { ref, computed, watch } from 'vue'
import { getRecord, type GradeRecord } from '../../api/gradebook'
import { errorText, type ReviewRef } from '../../api/gradeActions'
import QuestionStem from '../shared/QuestionStem.vue'
import { fmt, dateTime, states, gradeTagType } from './gradeLabels'
import KnowledgeTags from '../KnowledgeTags.vue'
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
  <el-dialog v-model="open" :title="(target?.name || '')+'的任务成绩详情'" width="min(830px,94vw)" append-to-body align-center>
    <div class="detail">
      <el-skeleton v-if="loading" animated :rows="4"/>
      <el-result v-else-if="error" :title="error" icon="warning"><template #extra><el-button @click="load">重试</el-button></template></el-result>
      <template v-else-if="record">
        <div class="sc-head"><h2>{{taskTitle(record.taskTitle)}}</h2><strong><el-tag size="small" :type="gradeTagType(record.status)">{{states[record.status]}}</el-tag>　{{fmt(record.score)}} / {{record.totalScore}} 分</strong></div>
        <p v-if="record.submittedAt || record.gradedAt || record.publishedAt || record.correctedAt" class="record-times">
          <span v-if="record.submittedAt">提交于 {{dateTime(record.submittedAt)}}</span>
          <span v-if="record.gradedAt">批改于 {{dateTime(record.gradedAt)}}</span>
          <span v-if="record.publishedAt">发布于 {{dateTime(record.publishedAt)}}</span>
          <span v-if="record.correctedAt">最近更正于 {{dateTime(record.correctedAt)}}</span>
        </p>
        <section v-if="record.text && !record.questions?.length"><h4>学生提交内容</h4><QuestionStem :stem="record.text"/></section>
        <p v-if="record.knowledgeNodeNames?.length">关联知识点　<KnowledgeTags :items="record.knowledgeNodeNames" /></p>
        <p v-if="record.comment">教师评语　{{record.comment}}</p>
        <article v-for="(q,i) in record.questions" :key="q.questionId">
          <div class="sc-head"><strong>第 {{i+1}} 题　<KnowledgeTags v-if="q.knowledgeNodeNames?.length" :items="q.knowledgeNodeNames" /></strong><strong>{{fmt(q.score)}} / {{q.maxScore}} 分</strong></div>
          <QuestionStem :stem="q.stem"/>
          <div v-for="(choice,j) in q.options" :key="j">{{choice}}</div>
          <p>学生作答　{{q.answer || '未作答'}}</p>
          <p v-if="q.comment">教师评语　{{q.comment}}</p>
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
.record-times{display:flex;flex-wrap:wrap;column-gap:16px}
.detail .sc-head{margin-bottom:10px}
</style>

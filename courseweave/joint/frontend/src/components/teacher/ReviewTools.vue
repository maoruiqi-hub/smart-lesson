<script setup lang="ts">
import ContextNote from '../shared/ContextNote.vue'
import {ref} from 'vue'
import {ElMessage} from 'element-plus'
import {path,read,saveRubric,problem,states,axes,codes,type Desk,type Rubric,type Review,type Advice} from '../../api/grading'
import ListEmpty from '../shared/ListEmpty.vue'
import GradingRubric from './GradingRubric.vue'
const props=defineProps<{desk:Desk;tid:number;id:number;questions?:{id:number;stem:string;maxScore:number}[]}>()
const emit=defineEmits<{refresh:[]}>()
const config=ref<Rubric>()
const history=ref(false)
const saving=ref(false)
const selectedEvent=ref<number>()
const record=ref<{review?:Review;value?:Advice;meter?:{provider:string;model:string;millis:number};rubric?:Rubric;errorCode?:number}>()
let ticket=0
async function inspect(event:number){
  const n=++ticket
  selectedEvent.value=event
  record.value=undefined
  try{
    const data=await read<NonNullable<typeof record.value>>(path(props.tid,props.id)+'/history/'+event)
    if(n===ticket)record.value=data
  }catch(e){ElMessage.error(problem(e))}
}
async function save(){
  if(!config.value)return
  saving.value=true
  try{await saveRubric(props.tid,config.value);config.value=undefined;emit('refresh');ElMessage.success('评分标准已更新')}
  catch(e){ElMessage.error(problem(e))}
  finally{saving.value=false}
}
</script>
<template>
  <el-button link type="primary" @click="config=JSON.parse(JSON.stringify(desk.rubric))">评分标准</el-button>
  <el-button link type="primary" @click="history=true;record=undefined;if(desk.history.length) inspect(desk.history[0]!.id)">批改历史</el-button>
  <el-dialog :model-value="!!config" width="min(620px,94vw)" append-to-body class="editor-dialog" title="任务评分标准" @close="config=undefined">
    <GradingRubric v-if="config" v-model="config" :questions="questions" scope/>
    <ContextNote style="margin-block:12px">适用于本任务所有提交。仅调整权重会重新换算建议分，已确认的分数保持不变。</ContextNote>
    <template #footer><el-button @click="config=undefined">关闭</el-button><el-button v-if="desk.state!=='PUBLISHED'" type="primary" :loading="saving" @click="save">保存标准</el-button></template>
  </el-dialog>
  <el-drawer class="review-drawer" v-model="history" @closed="ticket++;selectedEvent=undefined" title="批改历史" size="min(520px,96vw)" append-to-body>
    <ListEmpty v-if="!desk.history.length" title="尚无复核记录" />
    <p v-if="selectedEvent && !desk.history.find(h=>h.id===selectedEvent)?.current">历史版本，仅供对照，不会自动套用到当前提交。</p>
    <article v-if="record">
      <strong v-if="record.meter">处理用时 {{(record.meter.millis/1000).toFixed(1)}} 秒</strong>
      <p v-if="record.rubric">{{record.rubric.template}} · 版本 {{record.rubric.version}}</p>
      <p v-if="record.errorCode">未生成有效建议（{{record.errorCode}}）</p>
      <p v-if="record.value">{{record.value.score??''}} {{record.value.overallComment}}</p>
      <p v-if="record.review">{{record.review.score??''}} {{record.review.comment}} {{record.review.adjustment}}</p>
      <p v-for="d in record.value?.dimensions" :key="d.dimensionCode">{{d.dimensionName}} {{d.score}}　{{d.reason}}</p>
      <p v-if="record.review?.dimensions"><span v-for="k in codes" :key="k">{{axes[k]}} {{record.review.dimensions[k]}}　</span></p>
      <p v-for="q in record.value?.questions" :key="q.questionId">题目 {{q.questionId}} · {{q.score}} 分　{{q.comment}}</p>
    </article>
    <button class="event" type="button" :aria-pressed="h.id===selectedEvent" v-for="h in desk.history" :key="h.id" @click="inspect(h.id)">
      <b>{{states[h.state] || '复核记录'}} {{h.current?'':'· 历史版本'}}</b>
      <span>{{h.time.replace('T',' ').slice(0,19)}} · 教师 {{h.teacherId}}</span>
    </button>
  </el-drawer>
</template>
<style scoped>
p { margin:10px 0 0; font-size:13px; color:#637083; line-height:1.7 }
.event {
  display:grid; gap:6px; width:100%; padding:14px 16px; margin-bottom:8px;
  border:none; border-radius:10px; background:#f7f8fa; color:#20363e;
  cursor:pointer; font:inherit; text-align:left;
}
.event span { color:#637083; font-size:13px }
.event:hover,.event[aria-pressed=true] { background:#def2ed; color:#005f55 }
article { margin-bottom:16px; padding:16px; border:1px solid #e1ebe9; border-radius:10px; overflow-wrap:anywhere }
</style>

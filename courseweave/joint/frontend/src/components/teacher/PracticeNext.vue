<script setup lang="ts">
import {classChecks,classEvidence,stemKey,targetFor,type ClassEvidence} from '../teaching/classEvidence'
import type {CheckSummary} from '../teaching/checkEvidence'
import SegmentedControl from '../shared/SegmentedControl.vue'
import ContextNote from '../shared/ContextNote.vue'
import { computed,ref,onMounted,watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { sceneStatus } from '../../stores/portable'
import { aiChat } from '../../api/ai'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { editPractice } from '../../stores/practiceDraft'
const props=defineProps<{room:number;ids:number[];weak:Record<string,number>;history?:ClassEvidence;checks?:CheckSummary[]}>()
const router=useRouter()
const {byId,validKnowledge,loadKnowledge}=useCourseKnowledge()
const topics=computed(()=>validKnowledge(props.ids).map(id=>byId.value.get(id)!).sort((a,b)=>(props.weak[b.nodeName]||0)-(props.weak[a.nodeName]||0)))
const selected=ref<number>()
const point=computed(()=>topics.value.find(n=>n.id===selected.value)??topics.value[0])
const pending=ref(false),draft=ref(''),error=ref(''),manual=ref(false)
const editing=ref(false)
const unavailable=computed(()=>sceneStatus.value && !sceneStatus.value.CHAT)
const goals=['辨析易错概念','补做边界测试','换情境迁移']
const goal=ref(goals[0])
const history=ref<ClassEvidence>(),checks=ref<CheckSummary[]>([])
const checking=ref(false),missing=ref(false)
let epoch=0
watch(()=>[props.room,props.history,props.checks],async()=>{
  const ticket=++epoch
  history.value=undefined;checks.value=[];missing.value=false;checking.value=true;draft.value=''
  try{
    const [h,c]=await Promise.all([props.history??classEvidence(props.room),props.checks??classChecks(props.room)])
    if(ticket===epoch){history.value=h;checks.value=c}
  }catch{if(ticket===epoch)missing.value=true}finally{if(ticket===epoch)checking.value=false}
},{immediate:true})
const guidance=computed(()=>point.value?targetFor(point.value.id,history.value,checks.value):'')
const duplicate=computed(()=>history.value?.usedStems.some(s=>stemKey(s)===stemKey(draft.value)))
const request=computed(()=>point.value?
  '请使用 wenshu 的 preview_practice，为班级 '+props.room+'、知识点 '+point.value.nodeName+'（nodeId='+point.value.id+'）设计一道五分钟 Python 补练。目标是'+goal.value+'。'+guidance.value+'。给出题干和独立复测要求，不含答案，只返回教师预览链接。':'')
watch([point,goal],()=>{draft.value='';error.value='';manual.value=false;editing.value=false})
onMounted(()=>{void loadKnowledge().catch(()=>{error.value='知识点加载失败，请稍后再试'})})
async function generate(){
  if(!point.value||pending.value||unavailable.value)return
  const key=request.value
  pending.value=true;error.value=''
  try{
    const r=await aiChat('为 Python 本科生出一道五分钟练习，知识点为「'+point.value.nodeName+'」，目标为「'+goal.value+'」。'+guidance.value+'。只写给学生看的编程题干，不出选择题。包含具体输入、作答要求和改变边界条件的第二组独立复测输入。限 180 字，不给答案、代码解法、评分或提示语。')
    if(key===request.value){draft.value=r.data.reply.trim();editing.value=true}
  }catch{error.value='暂未生成练习。请稍后再试，或手动编辑。'}
  finally{pending.value=false}
}
async function copy(){
  try{await navigator.clipboard.writeText(request.value);ElMessage.success('已复制，粘贴到已连接文枢的 Agent 即可')}
  catch{manual.value=true}
}
</script>

<template>
  <section v-if="point" class="practice">
    <h3>课后补练</h3>
    <p>使用知识点、目标和归纳的易错步骤，不发送姓名、作答或分数。</p>
    <div class="controls">
      <el-select v-model="selected" :placeholder="point.nodeName" :disabled="pending" aria-label="补练知识点">
        <el-option v-for="n in topics" :key="n.id" :label="n.nodeName" :value="n.id"/>
      </el-select>
      <fieldset :disabled="pending">
        <SegmentedControl v-model="goal" label="补练目标" variant="panel" :options="goals.map(id=>({id,label:id}))" />
      </fieldset>
    </div>
    <p v-if="weak[point.nodeName]">已确认的报告中有 {{weak[point.nodeName]}} 份需要复习这个知识点。</p>
    <p v-if="checking">正在核对本班历史题目和易错步骤…</p>
    <p v-else-if="missing||history?.unavailable">历史记录不全，请人工核对是否重复。</p>
    <p v-if="guidance">本班练习重点 · {{guidance}}</p>
    <p v-if="duplicate" role="alert">题干与本班旧考试相同，请更换。</p>
    <p v-if="unavailable">AI 暂不可用，可手动编写补练。</p>
    <div class="actions">
      <el-button type="primary" :loading="pending" :disabled="unavailable||checking" @click="generate">{{pending?'正在出题…':draft?'重新出题':'AI 生成补练'}}</el-button>
      <el-button v-if="!editing&&!unavailable" :disabled="pending" @click="editing=true">手动编写</el-button>
      <el-button @click="copy">复制给 Agent</el-button>
    </div>
    <p v-if="manual">{{request}}</p>
    <p v-if="error" role="alert">{{error}}</p>
    <template v-if="editing||unavailable">
      <el-input v-model="draft" type="textarea" :rows="5" :disabled="pending" aria-label="补练题干" placeholder="输入题干和独立复测要求" maxlength="1500"/>
      <ContextNote class="check">请先核对题意和答案泄露风险
        <template #action>
        <el-button :disabled="pending||checking||duplicate||!draft.trim()||draft.length>1500" @click="editPractice(router,{classId:room,ids:[point.id],title:point.nodeName+' · 课后补练',description:draft})">带到任务编辑页</el-button>
        </template>
      </ContextNote>
    </template>
  </section>
</template>

<style scoped>
.practice{background:#eff8f5;border:1px solid #cbe4de;padding:16px;border-radius:12px;margin:18px 0 4px;color:#193c37}
h3{font-size:16px;margin:0}
p,.actions span{font-size:13px;color:#45645f;line-height:1.6;margin:5px 0 10px;overflow-wrap:anywhere}
.controls{display:grid;gap:8px}
fieldset{min-width:0;border:0;padding:0;margin:0}
.check{margin-top:10px;background:white}
.actions{display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin:12px 0}
.actions :deep(.el-button){margin:0}
.actions:last-child{margin-bottom:0}
</style>

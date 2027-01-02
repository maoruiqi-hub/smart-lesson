<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue'
import type { Desk } from '../../api/grading'
import GradingDeductions from './GradingDeductions.vue'

const props=defineProps<{desk:Desk;max:number;reason:string;editable:boolean;busy:boolean;generating:boolean;exam?:boolean}>()
const note=defineModel<string>({required:true})
const emit=defineEmits<{generate:[];adopt:[score:boolean,comment:boolean];basis:[]}>()
const advice=computed(()=>props.desk.suggestion)
const latest=computed(()=>props.desk.rounds?.find(r=>r.suggestionId===advice.value.suggestionId))
const previous=computed(()=>props.desk.rounds?.filter(r=>r.suggestionId!==advice.value.suggestionId)??[])
const delta=computed(()=>{
  const prior=previous.value.at(-1)
  if(!prior||advice.value.score==null)return ''
  const change=Number((advice.value.score-prior.score).toFixed(2))
  return change===0?'与上轮相同':(change>0?'较上轮增加 ':'较上轮减少 ')+Math.abs(change)+' 分'
})
const deductions=computed(()=>advice.value.dimensions?.filter(d=>d.score<100 && d.weight>0)??[])
const explanation=computed(()=>latest.value?.teacherReply || advice.value.issues?.join(' ') || advice.value.overallComment)
const showComment=computed(()=>!props.exam && advice.value.overallComment && advice.value.overallComment!==explanation.value)
const followUp=ref(!!note.value.trim())
const noteInput=ref<{focus:()=>void}>()
const hasNote=computed(()=>!!note.value.trim())
const canGenerate=computed(()=>!props.busy && !props.reason && (!advice.value.suggestionId || hasNote.value))
watch(()=>advice.value.suggestionId,()=>{ followUp.value=false })
function adoptPart(choice:'score'|'comment'){
  if(props.editable && !props.busy)emit('adopt',choice==='score',choice==='comment')
}
async function toggleFollowUp(){
  followUp.value=!followUp.value
  if(followUp.value){
    await nextTick()
    noteInput.value?.focus()
  }
}
</script>

<template>
  <section class="dialogue" aria-label="智能批改">
    <p v-if="reason" class="reason">{{reason}}</p>
    <details v-if="previous.length && (exam || advice.suggestionId)" class="earlier">
      <summary>之前的评估（{{previous.length}} 轮）</summary>
      <div v-for="(round,index) in previous" :key="round.suggestionId" class="round">
        <b>第 {{index+1}} 轮 · {{round.score}} / {{max}} 分</b>
        <p v-if="round.teacherNote" class="note">{{round.teacherNote}}</p>
        <p>{{round.teacherReply || round.overallComment}}</p>
      </div>
    </details>
    <div v-if="advice.suggestionId" class="response" aria-live="polite">
      <p v-if="latest?.teacherNote" class="note">{{latest.teacherNote}}</p>
      <div class="row">
        <b>AI 评分依据</b><span v-if="delta">{{delta}}</span>
        <div v-if="!exam && advice.reviewFlags?.length" class="flags">
          <el-tag v-for="flag in advice.reviewFlags" :key="flag" type="warning" effect="light" :disable-transitions="true">{{flag}}</el-tag>
        </div>
        <el-button link type="primary" @click="emit('basis')">{{exam?'查看逐题依据':'核对原文'}}</el-button>
      </div>
      <p v-if="explanation">{{explanation}}</p>

      <el-collapse v-if="deductions.length" :key="advice.suggestionId" class="deductions">
        <el-collapse-item name="lost">
          <template #title>
            <span>扣分明细</span>
            <span class="lost" v-if="advice.score!=null">共扣 {{Number((max-advice.score).toFixed(2))}} 分</span>
          </template>
          <GradingDeductions :items="deductions" :max="max"/>
        </el-collapse-item>
      </el-collapse>

      <div v-if="showComment" class="comment">
        <b>建议评语</b>
        <p>{{advice.overallComment}}</p>
      </div>
      <div v-if="editable" class="actions">
        <template v-if="exam">
          <el-button plain type="primary" :disabled="busy" @click="emit('adopt',true,false)">采用全部建议分</el-button>
          <el-button plain :disabled="busy" @click="emit('adopt',true,true)">采用评分与评语</el-button>
        </template>
        <template v-else>
          <el-dropdown v-if="advice.overallComment" split-button type="primary" :button-props="{plain:true}"
            trigger="click" :disabled="busy" @click="emit('adopt',true,true)"
            @command="adoptPart">
            采用评分与评语
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="score">仅采用分数</el-dropdown-item>
                <el-dropdown-item command="comment">仅采用评语</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button v-else type="primary" plain :disabled="busy" @click="emit('adopt',true,false)">采用建议分</el-button>
          <el-button v-if="!reason" link type="primary" :disabled="busy" :aria-expanded="followUp"
            aria-controls="grading-composer" @click="toggleFollowUp">
            追问或复评<el-icon class="el-icon--right"><ArrowUp v-if="followUp"/><ArrowDown v-else/></el-icon>
          </el-button>
        </template>
      </div>
    </div>
    <div v-if="!reason" v-show="exam || !advice.suggestionId || followUp" id="grading-composer" class="composer">
      <label v-if="exam || !advice.suggestionId" for="grading-note">{{advice.suggestionId?'追问或复评':'个性化要求（选填）'}}</label>
      <el-input ref="noteInput" id="grading-note" v-model="note" type="textarea" :rows="advice.suggestionId?2:3"
        :aria-label="advice.suggestionId?'追问或复评':'个性化要求'" resize="vertical" :maxlength="1000" :disabled="busy"
        :placeholder="advice.suggestionId?'':exam?'仅针对这份答卷补充要求':'仅针对这份作业补充要求'"
        @keydown.ctrl.enter.prevent="canGenerate && emit('generate')"/>
      <div class="send">
        <template v-if="exam && !advice.suggestionId">
          <el-button :type="hasNote?'default':'primary'" :loading="generating&&!hasNote" :disabled="busy || hasNote"
            :title="hasNote?'清空个性化要求即可一键评估':'按任务批改要求和评分标准评估'"
            @click="emit('generate')">{{generating&&!hasNote?'正在评估…':'一键评估'}}</el-button>
          <el-button :type="hasNote?'primary':'default'" :loading="generating&&hasNote" :disabled="busy || !hasNote"
            @click="emit('generate')">{{generating&&hasNote?'正在评估…':'按要求评估'}}</el-button>
        </template>
        <el-button v-else type="primary" :loading="generating" :disabled="!canGenerate" @click="emit('generate')">
          {{generating?'正在评估…':advice.suggestionId?'发送并复评':hasNote?'按要求评估':'一键评估'}}
        </el-button>
      </div>
    </div>
  </section>
</template>
<style scoped>
.dialogue{container-type:inline-size;display:grid;grid-template-columns:minmax(0,1fr);gap:16px;min-width:0;overflow-wrap:anywhere;color:#263e45;line-height:1.75;font-variant-numeric:tabular-nums}
.row,.actions,.send{display:flex;align-items:center;flex-wrap:wrap;gap:8px 12px}
.row .el-button{margin-left:auto}
.flags{display:flex;flex-wrap:wrap;gap:6px 10px;min-width:0}
.row .el-tag{white-space:normal;height:auto;max-width:100%;line-height:1.5;padding-block:2px;font-size:13px;--el-tag-border-color:transparent}
.row b,.comment b,label{font-size:15px;font-weight:600;color:#1d343c}
.actions,.comment{margin-top:16px}
.actions{gap:10px 18px}
.actions>.el-button,.send .el-button{margin:0}
.composer{display:grid;gap:10px;min-width:0}
.send{justify-content:flex-end}
.composer :deep(textarea){font:inherit;line-height:1.65;padding:9px 12px}
summary{cursor:pointer;color:var(--el-color-primary)}
.round{border-top:1px solid #e2ebe9;padding-top:10px;margin-top:8px}
.round p,.response p,.comment p{white-space:pre-wrap;margin:6px 0 0}
.round .note,.response .note,.reason{border-left:3px solid #99bbb5;background:#f5f9f8;color:#405c60;margin:0 0 12px;padding:8px 12px}
.reason{margin:0}
.deductions{margin-top:12px;--el-collapse-header-height:42px;--el-collapse-header-font-size:14px;--el-collapse-border-color:#e3ebea;--el-collapse-header-text-color:#304c53}
.deductions :deep(.el-collapse-item__title){display:flex;align-items:center;gap:16px;font-weight:500}
.deductions :deep(.el-collapse-item__content){padding-bottom:0;font-size:14px}
.lost{color:#ab580f}
@container (max-width:400px){
  .actions{gap:10px}
  .row{gap:6px}
  .flags{order:1;flex-basis:100%}
  .row .el-button{flex-shrink:0}
}
@media(min-width:1151px) and (max-height:850px){
  .dialogue{font-size:14px;line-height:1.65;gap:12px}
  .actions,.comment{margin-top:12px}
  .deductions{margin-top:8px;--el-collapse-header-height:36px}
}
</style>

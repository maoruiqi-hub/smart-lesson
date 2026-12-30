<script setup lang="ts">
import InfoPanel from '../shared/InfoPanel.vue'
import {computed} from 'vue'
import {axes,type Desk} from '../../api/grading'

const props=defineProps<{desk:Desk;max:number;reason:string;editable:boolean;busy:boolean;generating:boolean;exam?:boolean}>()
const note=defineModel<string>({required:true})
defineEmits<{generate:[];adopt:[score:boolean,comment:boolean];basis:[]}>()
const advice=computed(()=>props.desk.suggestion)
const latest=computed(()=>props.desk.rounds?.find(r=>r.suggestionId===advice.value.suggestionId))
const previous=computed(()=>props.desk.rounds?.filter(r=>r.suggestionId!==advice.value.suggestionId)??[])
const delta=computed(()=>{
  const prior=previous.value.at(-1)
  if(!prior||advice.value.score==null)return ''
  const change=Number((advice.value.score-prior.score).toFixed(2))
  return change===0?'与上轮相同':(change>0?'较上轮增加 ':'较上轮减少 ')+Math.abs(change)+' 分'
})
const deductions=computed(()=>advice.value.dimensions?.filter(d=>d.score<100&&d.weight>0)??[])
const hint=computed(()=>{
  if(props.exam)return advice.value.suggestionId?'例如，第 2 题已经举例说明了可变性，为什么还扣分？':'例如，请重点检查每道简答题的结论和例子是否一致。'
  return advice.value.suggestionId?'例如，学生在第二段解释了空列表的处理，这部分还要扣分吗？':'例如，思路正确，但缺少边界测试。请结合原文说明扣分理由。'
})
</script>
<template>
  <section class="dialogue" aria-label="智能批改">
    <div v-if="advice.suggestionId" class="scoreline">
      <div><small>AI 建议分</small><strong>{{advice.score}} <small>/ {{max}}</small></strong></div>
      <div><b>{{delta || '请对照学生原文核分'}}</b><small>教师确认并发布后，学生才能看见成绩</small></div>
    </div>
    <p v-if="reason" class="reason">{{reason}}</p>
    <InfoPanel v-if="previous.length" class="earlier">
      <template #title>之前的评估（{{previous.length}} 轮）</template>
      <div v-for="(round,index) in previous" :key="round.suggestionId" class="round">
        <b>第 {{index+1}} 轮 · {{round.score}} / {{max}} 分</b>
        <p v-if="round.teacherNote" class="note">{{round.teacherNote}}</p>
        <p>{{round.teacherReply || round.overallComment}}</p>
      </div>
    </InfoPanel>
    <div v-if="advice.suggestionId" class="response" aria-live="polite">
      <p v-if="latest?.teacherNote" class="note">{{latest.teacherNote}}</p>
      <div class="row">
        <b>AI 评分依据</b>
        <el-button link type="primary" @click="$emit('basis')">{{exam?'查看逐题依据':'查看四维评分与原文'}}</el-button>
      </div>
      <p>{{latest?.teacherReply || advice.issues?.join(' ') || advice.overallComment}}</p>
      <InfoPanel v-if="deductions.length" :key="advice.suggestionId">
        <template #title>扣分明细 · 共扣 {{Number((max-(advice.score??0)).toFixed(2))}} 分</template>
        <div v-for="d in deductions" :key="d.dimensionCode" class="deduction">
          <b>{{axes[d.dimensionCode]}}　{{d.score}} / 100　权重 {{d.weight}}%</b>
          <p>{{d.issues || d.reason}}</p>
        </div>
      </InfoPanel>
      <div v-if="editable && !busy" class="actions">
        <el-button plain type="primary" @click="$emit('adopt',true,false)">{{exam?'采用全部建议分':'采用建议分'}}</el-button>
        <el-button plain @click="$emit('adopt',true,true)">采用评分与评语</el-button>
      </div>
    </div>
    <div v-if="!reason" class="composer">
      <div class="row">
        <label for="grading-note">{{advice.suggestionId?'追问或复评':'批改要求（选填）'}}</label>
        <span>学生不可见</span>
      </div>
      <el-input id="grading-note" v-model="note" type="textarea" :rows="advice.suggestionId?3:4"
        resize="vertical" :maxlength="1000" :disabled="busy" :placeholder="hint"
        @keydown.ctrl.enter.prevent="!busy && (!advice.suggestionId || note.trim()) && $emit('generate')"/>
      <div class="send">
        <el-button v-if="!advice.suggestionId" :type="note.trim()?'default':'primary'" :loading="generating&&!note.trim()"
          :disabled="busy || !!note.trim()" :title="note.trim()?'清空批改要求即可一键评估':'直接按评分标准评估'"
          @click="$emit('generate')">{{generating&&!note.trim()?'正在评估…':'一键评估'}}</el-button>
        <el-button :type="note.trim()||advice.suggestionId?'primary':'default'" :loading="generating&&!!note.trim()"
          :disabled="busy || !note.trim()" @click="$emit('generate')">{{generating && note.trim()?'正在评估…':advice.suggestionId?'发送并复评':'按要求评估'}}</el-button>
      </div>
    </div>
    <div v-if="!exam && advice.suggestionId && advice.overallComment" class="comment">
      <div class="row"><b>建议评语</b>
        <el-button v-if="editable && !busy" link type="primary" @click="$emit('adopt',false,true)">仅采用评语</el-button>
      </div>
      <p>{{advice.overallComment}}</p>
    </div>
  </section>
</template>
<style scoped>
.scoreline{padding:12px 14px;border-radius:10px;background:#edf8f5;color:#145c50;display:flex;align-items:center;gap:12px 22px;flex-wrap:wrap}
.scoreline small{display:block;color:#476863;font-size:12px;line-height:1.7}
.scoreline strong{font-size:24px;font-variant-numeric:tabular-nums}
.scoreline strong small{display:inline}.scoreline b{font-size:14px}
.dialogue{display:grid;gap:14px;min-width:0;overflow-wrap:anywhere}
.row,.actions{display:flex;align-items:center;flex-wrap:wrap;gap:6px 10px}
.row{justify-content:space-between}
.actions{margin-top:10px}
.actions :deep(.el-button){margin:0}
.composer{display:grid;gap:9px}
label{font-weight:600}
.composer .row span{font-size:13px;color:#526677}
.send{display:flex;justify-content:flex-end;gap:10px}.send :deep(.el-button){margin:0}
.composer :deep(textarea){line-height:1.65;padding:10px 12px;font:inherit}

.round,.comment{border-top:1px solid #e2ebe9;padding-top:10px;margin-top:6px}
.deduction{margin:7px 0}.deduction b{font-size:13px}
.round p,.response p,.comment p{white-space:pre-wrap;margin:4px 0}
.round .note,.response .note,.reason{border-radius:6px;background:#f1f6f6;color:#345652;margin:0 0 10px;padding:9px 12px}
.reason{margin:0}
.response b{color:#15665b}
</style>

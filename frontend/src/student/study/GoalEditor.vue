<template>
  <section class="goal">
    <div class="summary">
      <button type="button" :aria-expanded="editing" @click="toggle">个性化目标 {{editing?'−':'＋'}}</button>
      <span v-if="goal?.preset">{{presets[goal.preset]}} {{goal.text}}</span>
      <span v-else>设定学习目标，点亮知识点并调整登塔路线</span>
      <small v-if="goal?.preset">{{goal.source==='ai'?'AI 推荐':'规则推荐'}} · {{goal.recommended.length}} 个知识点</small>
    </div>
    <form v-if="editing" @submit.prevent="submit(false)">
      <select v-model="preset" aria-label="目标场景">
        <option v-for="(label,key) in presets" :key="key" :value="key">{{label}}</option>
      </select>
      <input v-model="text" aria-label="目标描述" maxlength="500" :required="preset==='custom'" placeholder="例如：重点复习列表切片，请勿输入个人信息"/>
      <button :disabled="busy || (preset==='custom' && !text.trim())">{{busy?'分析中…':'保存目标'}}</button>
      <button v-if="goal?.preset" type="button" :disabled="busy" @click="submit(true)">清除目标</button>
    </form>
    <p v-if="status" role="status">{{status}} <button v-if="conflict" @click="emit('refresh')">刷新目标</button></p>
  </section>
</template>
<script setup>
import {ref,onBeforeUnmount} from 'vue'
import {getStudentId} from '../../utils/authContext'
import {saveGoal} from './api'
const props=defineProps({course:String,goal:Object})
const emit=defineEmits(['saved','refresh'])
const presets={exam:'期末考试模块冲刺',interview:'面试笔试深度专项',custom:'自定义'}
const editing=ref(false),preset=ref('exam'),text=ref(''),busy=ref(false),status=ref(''),conflict=ref(false)
let disposed=false
onBeforeUnmount(()=>{disposed=true})
function toggle(){
  if(busy.value)return
  preset.value=props.goal?.preset || 'exam'
  text.value=props.goal?.text || ''
  editing.value=!editing.value
}
async function submit(clear){
  if(busy.value)return
  const courseCode=props.course,student=getStudentId()
  busy.value=true
  status.value=''
  conflict.value=false
  try{
    const result=await saveGoal({courseCode,preset:preset.value,text:text.value.trim(),version:props.goal?.version??0,clear})
    if(disposed || props.course!==courseCode || student!==getStudentId())return
    editing.value=false
    status.value=(clear?'目标已清除。':'目标已保存。')+result.route
    emit('saved',result)
  }catch(e){
    conflict.value=e.code===409 || e.response?.status===409
    status.value=conflict.value?'课程或目标已有更新，请刷新。':'保存未确认，请检查网络后重试。'
  }finally{busy.value=false}
}
</script>
<style scoped>
.goal {padding:12px 16px;background:linear-gradient(110deg,#201914,#38271a);color:#f9e6c6}
.summary,form {display:flex;flex-wrap:wrap;align-items:center;gap:10px}
.summary span {flex:1;min-width:140px;overflow-wrap:anywhere;font-size:14px}
small,p {color:#f4ca81;font-size:13px}
form,p {margin:10px 0 0}
.goal :is(button,input,select) {padding:8px 12px;border:1px solid #987343;border-radius:8px;color:#ffe6b0;background:#302319;font:inherit}
.goal button {cursor:pointer;background:#49331e}
.goal button:is(:hover,:focus-visible) {border-color:#ffcf7a}
.goal button:disabled {opacity:.55}
input {flex:1;min-width:min(220px,100%)}
</style>

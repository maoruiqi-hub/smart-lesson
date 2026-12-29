<template>
  <section class="goal">
    <div class="summary">
      <button type="button" :aria-expanded="editing" @click="toggle">{{ editing ? '收起目标' : goal?.preset ? '调整目标' : '设置学习目标' }}</button>
      <span v-if="goal?.preset">{{presets[goal.preset]}} {{goal.text}}</span>
      <span v-else>期末复习或面试备考，按目标点亮图谱并调整登塔路线</span>
      <small v-if="goal?.preset">{{goal.source==='ai'?'AI 推荐':'规则推荐'}} · {{goal.recommended.length}} 个知识点</small>
    </div>
    <form v-if="editing" @submit.prevent="submit(false)">
      <select v-model="preset" aria-label="目标场景">
        <option v-for="(label,key) in presets" :key="key" :value="key">{{label}}</option>
      </select>
      <input v-model="text" aria-label="目标描述" maxlength="500" :required="preset==='custom'" :placeholder="preset==='interview' ? '例如：笔试里想练二分查找和排序' : '例如：期末重点复习序列和循环'"/>
      <button :disabled="busy || (preset==='custom' && !text.trim())">{{busy?'正在分析…':'分析并点亮'}}</button>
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
const presets={exam:'期末复习',interview:'面试笔试',custom:'自定义'}
const editing=ref(false),preset=ref('exam'),text=ref(''),busy=ref(false),status=ref(''),conflict=ref(false)
let disposed=false
onBeforeUnmount(()=>{disposed=true})
function toggle(){
  if(busy.value)return
  preset.value=props.goal?.preset || 'exam'
  text.value=props.goal?.text || ''
  status.value=''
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
.goal :is(button,input,select) {padding:8px 12px;border:1px solid #987343;border-radius:8px;color:#ffe6b0;background:#302319;font:inherit;min-height:40px;font-size:14px}
.goal button {cursor:pointer;background:#49331e}
.goal .summary button,.goal form button:not([type]) {background:linear-gradient(#ffe3a3,#dfad60);color:#321e0d;font-weight:bold;box-shadow:inset 0 0 0 2px #97622566}
.goal input::placeholder {color:#cbb69a}
.goal form input{min-width:min(230px,100%)}
.goal button:is(:hover,:focus-visible) {border-color:#ffcf7a}
.goal button:disabled {opacity:.55}
input {flex:1;min-width:min(220px,100%)}
</style>

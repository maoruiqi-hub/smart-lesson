<template>
  <dialog ref="dialog" aria-labelledby="tutor-title" class="tutor" @cancel.prevent="emit('close')"
    @click.self="emit('close')" @keydown.stop @keyup.stop>
    <article>
      <div class="heading">
        <h2 id="tutor-title">AI 导师</h2>
        <button @click="emit('close')">关闭 ×</button>
      </div>
      <div ref="scroll" class="conversation">
        <strong>{{ point }} · 第 {{ battle.turnIndex }} 题</strong>
        <p>{{ battle.question.stem }}</p>
        <div v-for="(option,id) in battle.question.options" :key="id">{{ id }}　{{ option }}</div>
        <p class="tip">我会提示解题步骤，答案由你来选。请勿输入个人信息。</p>
        <section v-for="(item,i) in history" :key="i">
          <p class="asked">{{ item.message }}</p>
          <strong>{{ labels[item.source] }}{{ item.rewardDelta ? ' · 首问 +5 金已到账' : '' }}</strong>
          <p>{{ item.reply }}</p>
        </section>
        <p v-if="pending" role="status">正在整理思路…</p>
        <p v-if="error" role="alert">{{ error }}</p>
      </div>
      <form @submit.prevent="submit">
        <textarea v-model="message" autofocus rows="2" maxlength="500" :disabled="pending"
          aria-label="向导师提问" placeholder="比如：这道题应该从哪里入手？" />
        <button :disabled="pending || !message.trim()">提问</button>
      </form>
    </article>
  </dialog>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { getStudentId } from '../../utils/authContext'
import { askTutor, latestRun, newActionId } from './api'
import { unwrap } from '../study/api'

const props=defineProps({run:Object,point:String,open:Boolean})
const emit=defineEmits(['sync','close','reload'])
const battle=computed(()=>props.run.battle)
const dialog=ref(),scroll=ref(),message=ref(''),pending=ref(false),error=ref(''),history=ref([])
const labels={local:'本地思路提示（未接入外部 AI）',external:'AI 导师',safe:'本地思路提示',replay:'奖励记录'}
let disposed=false
watch(()=>props.open,open=>{
  if(open) dialog.value.showModal()
  else dialog.value.close()
},{flush:'post'})
onBeforeUnmount(()=>{disposed=true;dialog.value?.close?.()})
async function bottom(){
  await nextTick()
  if(scroll.value) scroll.value.scrollTop=scroll.value.scrollHeight
}
async function submit(){
  if(pending.value || !message.value.trim())return
  const student=getStudentId(),run=props.run
  const {revision,evaluationId,turnIndex,nodeId,question}=battle.value
  const body={actionId:newActionId(),revision,evaluationId,turnIndex,questionId:question.questionId,message:message.value.trim()}
  const alive=()=>!disposed && student===getStudentId()
  pending.value=true
  error.value=''
  bottom()
  try {
    const reply=await unwrap(askTutor(student,run,body))
    if(!alive() || reply.nodeId!==nodeId || reply.evaluationId!==evaluationId ||
       reply.turnIndex!==turnIndex || reply.questionId!==body.questionId)return
    emit('sync',reply)
    history.value.push({...reply,message:body.message})
    message.value=''
  } catch(e) {
    if(!alive())return
    error.value='导师暂时无法回复，请稍后重试。'
    const code=e.response?.status || e.code
    if(code===409 || !e.response && !Number.isInteger(code)){
      try {
        const latest=await unwrap(latestRun(student,run.courseCode))
        if(!alive())return
        const b=latest?.battle
        if(latest?.runId!==run.runId || b?.evaluationId!==evaluationId || b.turnIndex!==turnIndex ||
            b.question?.questionId!==body.questionId || b.nodeId!==nodeId) return emit('reload')
        emit('sync',b)
        error.value='已同步当前进度，请重新提问。'
      } catch {error.value='未能确认进度，请检查网络后重试。'}
    }
  } finally {
    pending.value=false
    bottom()
  }
}
</script>

<style scoped>
.tutor {width:min(560px,94vw);padding:0;border:1px solid #b48a55;border-radius:18px;background:#1c1820;color:#fff0d6;box-shadow:0 18px 80px #0009}
.tutor::backdrop {background:#100b14aa}
.tutor article {display:flex;flex-direction:column;max-height:85dvh;padding:20px;gap:16px}
.heading,.tutor form {display:flex;align-items:center;justify-content:space-between;gap:12px}
.tutor h2 {margin:0;font-size:21px}
.conversation {overflow:auto;overflow-wrap:anywhere;white-space:pre-wrap;line-height:1.65;padding-right:6px}
.tutor strong {color:#ffd789}
.tutor p {margin:9px 0;color:#f6e9d3}
.tutor .tip {color:#c8bacd;font-size:14px}
.asked {padding:10px 14px;background:#393041;border-radius:10px}
.tutor textarea {flex:1;min-width:0;background:#110e15;border:1px solid #927752;border-radius:9px;color:inherit;padding:10px;font:inherit;resize:none}
.tutor button {border-radius:10px;padding:6px 14px;background:#493521;color:#ffe1a2;border:1px solid #bb9056}
.tutor [role=alert] {color:#ffb598}
</style>

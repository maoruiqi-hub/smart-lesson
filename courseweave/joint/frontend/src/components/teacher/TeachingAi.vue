<script setup lang="ts">
import ContextNote from '../shared/ContextNote.vue'
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { MagicStick } from '@element-plus/icons-vue'
import request from '../../api/request'
import { showConnection, sceneStatus } from '../../stores/portable'

function open() { showConnection.value = true }
const url='/api/teacher/portable-ai'
const features = { CATALOG:'大纲识别', GRAPH:'课件构图', PAPER:'智能组卷', HOMEWORK:'作业初评', EXAM:'主观题初评', RECOMMENDATION:'学习建议', CHAT:'课程答疑' }

interface Status {
  active:boolean
  scenes:Record<string,boolean>
}
const status=ref<Status>()
const busy=ref(false)
const label=computed(()=>{
  if (status.value?.active) return Object.values(status.value.scenes).includes(false) ? 'AI 部分可用' : 'AI 已连接'
  return busy.value ? 'AI 检查中…' : status.value ? 'AI 暂不可用' : 'AI 状态未知'
})
let mounted=true
async function refresh(){
  if(busy.value)return
  busy.value=true
  try{
    const res=await request.get<unknown,{data:Status}>(url,{skipGlobalErrorMessage:true})
    if(!mounted)return
    status.value=res.data
    sceneStatus.value=res.data.scenes
  }catch{
    if(!mounted)return
    status.value=undefined
    sceneStatus.value=undefined
  }finally{busy.value=false}
}
onMounted(refresh)
onUnmounted(()=>{
  mounted=false
  sceneStatus.value=undefined
  showConnection.value=false
})
watch(showConnection,open=>{if(open && !status.value?.active)void refresh()})
</script>
<template>
  <slot :label="label" :open="open">
    <button class="ai-action" type="button" @click="open">
      <el-icon><MagicStick/></el-icon>{{label}}
    </button>
  </slot>
  <el-dialog class="editor-dialog" v-model="showConnection" title="教学 AI" width="min(480px,94vw)" append-to-body align-center>
    <div class="connect" :aria-busy="busy">
      <section class="current" :class="{unavailable:!status?.active}" role="status">
        <strong>{{busy?'正在检查教学 AI…':label}}</strong>
        <p v-if="status?.active">可在下方标为可用的功能中使用 AI。请核对生成的内容和建议分，再决定是否采纳。</p>
        <p v-else-if="!busy">可继续备课、手动组卷和批改。请检查网络后重试，仍无法使用时请联系课程负责人。</p>
      </section>
      <div v-if="status?.active" class="features">
        <span v-for="(name,id) in features" :key="id" :class="{missing:!status.scenes[id]}">
          <i aria-hidden="true"/>{{name}}<small>{{status.scenes[id]?'可用':'暂不可用'}}</small>
        </span>
      </div>
      <ContextNote style="margin-block:12px">使用 AI 时，相关课程材料或作答会发送到教学服务。请只使用获准的资料。</ContextNote>
    </div>
    <template #footer>
      <el-button text :loading="busy" @click="refresh">重新检查</el-button>
      <el-button type="primary" @click="showConnection=false">知道了</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.current{background:#eff8f5;padding:14px 16px;border-radius:8px;color:#095e52}
.current strong{font-size:16px}
.features{display:grid;grid-template-columns:1fr 1fr;gap:10px 24px;margin:16px 0}
.features span{display:flex;align-items:center;gap:7px;color:#243e41}
.features small{color:#126e60;margin-left:auto;font-size:13px}
.features i{background:#128572;width:6px;height:6px;border-radius:50%}
.features .missing small{color:#995411}
.features .missing i{background:#bb701c}
.unavailable{background:#f5f6f7;color:#42555a}
@media(max-width:440px){.features{grid-template-columns:1fr;gap:7px}}
.ai-action{display:inline-flex;align-items:center;gap:5px;white-space:nowrap;border:0;border-radius:9px;color:#076c5e;background:#e5f5ef;line-height:1.5;font-family:inherit;font-size:14px;font-weight:600;padding:8px 11px;cursor:pointer}
.ai-action:hover{background:#d4eee5}
.connect p{margin:10px 0 0;font-size:13px;color:#506664;line-height:1.65}
.connect [role=alert]{color:#a43521}
@media(max-width:600px){.ai-action{padding:6px;font-size:13px}.ai-action i{display:none}}
</style>

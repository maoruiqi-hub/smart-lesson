<script setup lang="ts">
import { Document, EditPen } from '@element-plus/icons-vue'
import ContextNote from '../shared/ContextNote.vue'
import SegmentedControl from '../shared/SegmentedControl.vue'
import { invalidateClassEvidence } from '../teaching/classEvidence'
import ReviewScores from './ReviewScores.vue'
import InfoPanel from '../shared/InfoPanel.vue'
import { sceneStatus, showConnection } from '../../stores/portable'
import {computed,nextTick,onMounted,ref,watch} from 'vue'
import {ElMessage} from 'element-plus'
import ReviewTools from './ReviewTools.vue'
import GradingDialogue from './GradingDialogue.vue'
import {axes,codes,path,problem,read,send,states,weighted,type Desk,type PendingReview,type Review,type Scale} from '../../api/grading'
const props=defineProps<{tid:number;id:number;editable:boolean;url:string;filename:string;max:number;text:string;requirement:string;initialScore?:number;initialComment?:string;pending?:Map<number,PendingReview>}>()
const emit=defineEmits<{saved:[score:number,comment:string]}>()
const url=path(props.tid,props.id)
const desk=ref<Desk>()
const form=ref<Review>({share:false})
const dims=ref<Partial<Scale>>({})
const locked=ref(false)
const error=ref('')
const pane=ref('智能批改')
const panel=ref<HTMLElement>()
const teacherNote=ref('')
const generating=ref(false)
const mode=ref('正文')
const location=ref('')
const quote=ref('')
const page=ref(1)
const doc=ref<HTMLElement>()
const source=computed(()=>{
  try{const link=new URL(props.url,window.location.href)
    if(props.url && link.origin===new URL(import.meta.env.VITE_API_BASE_URL||window.location.href,window.location.href).origin && /^https?:$/.test(link.protocol))return link.href
  }catch{ /* Unavailable attachment */ }
  return ''
})
const pdf=computed(()=>source.value&&/\.pdf$/i.test(props.filename))
const image=computed(()=>source.value&&/\.(png|jpg|jpeg|webp)$/i.test(props.filename))
const sourceTabs = computed(() => (pdf.value || image.value ? ['正文','原件','任务要求'] : ['正文','任务要求'])
  .map(label => ({ id: label, label })))
const reviewTabs = ['智能批改','四维评分','知识点','反馈'].map(label => ({ id: label, label }))
const suggestion=computed(()=>desk.value?.suggestion)
const amount=computed(()=>desk.value?weighted(dims.value,desk.value.rubric.weights,props.max):undefined)
const changed=computed(()=>amount.value!=null&&form.value.score!=null&&form.value.score!==amount.value)
const generated=computed(()=>!!suggestion.value?.suggestionId)
const hasDimensions=computed(()=>codes.some(k=>dims.value[k]!=null) || !!suggestion.value?.dimensions?.length)
const published=computed(()=>desk.value?.state==='PUBLISHED')
const confirmed=computed(()=>!!desk.value?.confirmed||desk.value?.state==='CONFIRMED')
const writable=computed(()=>props.editable&&!published.value)
const editable=computed(()=>writable.value&&!locked.value)
const reason=computed(()=>{
  if(published.value)return '成绩已发布，本份作业仅供查看。'
  if(!props.editable)return '当前任务仅供查看。'
  if(confirmed.value)return '教师已确认评分，不能再次发起 AI 批改。发布前仍可手动修改成绩。'
  if(!desk.value?.rubric.enabled)return '智能批改已关闭，可在评分标准中开启。'
  if(sceneStatus.value && !sceneStatus.value.HOMEWORK)return '智能批改暂不可用。可直接给分、写评语，或按四维评分。'
  if(!sceneStatus.value && desk.value.aiConfigured===false)return '智能批改暂不可用。可直接给分、写评语，或按四维评分。'
  if(['GENERATING','PARSING'].includes(desk.value.state))return '正在处理这份作业，稍后请刷新查看结果。'
  return desk.value.warning
})
function selectPane(tab:string){
  pane.value=tab
  if(panel.value)panel.value.scrollTop=0
}
let baseline=''
function snapshot(){return JSON.stringify([form.value,dims.value])}
watch([form,dims],()=>{
  if(!baseline||!desk.value||!props.pending||!writable.value)return
  if(snapshot()===baseline)props.pending.delete(props.id)
  else props.pending.set(props.id,{revision:desk.value.revision,form:{...form.value},dims:{...dims.value}})
},{deep:true,flush:'sync'})
async function refresh(reset=false){
  const data=await read<Desk>(url)
  desk.value=data
  if(reset){
    baseline=''
    const saved=data.confirmed??data.draft
    form.value={score:props.initialScore,comment:props.initialComment,share:false,...saved}
    dims.value={...saved?.dimensions}
    baseline=snapshot()
    const unsaved=props.pending?.get(props.id)
    if(unsaved && unsaved.revision===data.revision && writable.value){
      form.value={...unsaved.form}
      dims.value={...unsaved.dims}
    }else if(unsaved){
      props.pending?.delete(props.id)
      ElMessage.warning('这份提交已更新，未套用旧评分。请核对最新内容。')
    }
  }
}
async function load(){
  locked.value=true;error.value=''
  try{await refresh(true)}catch(e){error.value=problem(e)}finally{locked.value=false}
}
onMounted(load)
async function generate(){
  const note=teacherNote.value.trim()
  if(!desk.value||locked.value||reason.value||(generated.value&&!note))return
  locked.value=true;generating.value=true;error.value=''
  try{
    await send(url+'/generate?force='+generated.value,{
      teacherNote:note,revision:desk.value.revision,suggestionId:suggestion.value?.suggestionId
    })
    await refresh()
    const draft=props.pending?.get(props.id)
    if(draft && desk.value)draft.revision=desk.value.revision
    teacherNote.value=''
    form.value.share=false
    selectPane('智能批改')
  }catch(e){
    error.value=(e as {response?:{data?:{message?:string}}})?.response?.data?.message||problem(e)
  }finally{locked.value=false;generating.value=false}
}
function adopt(score:boolean,comment:boolean){
  const a=suggestion.value
  if(!a)return
  if(score){
    dims.value=Object.fromEntries((a.dimensions??[]).map(d=>[d.dimensionCode,d.score]))
    form.value.score=a.score
    form.value.adjustment=''
  }
  if(comment)form.value.comment=a.overallComment
}
function recalc(){
  if(amount.value!=null)form.value.score=amount.value
}
async function save(action:'draft'|'confirmed'|'rejected'){
  if(!desk.value||locked.value)return
  if(action==='confirmed'){
    if(form.value.score==null)return ElMessage.warning('请填写最终成绩')
    if(changed.value&&!form.value.adjustment?.trim())return ElMessage.warning('请填写调整说明')
  }
  const complete=amount.value!=null
  if(action!=='rejected'&&!complete&&codes.some(k=>dims.value[k]!=null))return ElMessage.warning('请补齐四项评分，或清空维度后直接给分')
  locked.value=true;error.value=''
  try{
    const body={...form.value,revision:desk.value.revision,suggestionId:suggestion.value?.suggestionId,dimensions:complete?dims.value:undefined}
    await send(url+'/'+action,body)
    baseline=snapshot()
    props.pending?.delete(props.id)
    if(action==='confirmed'){
      invalidateClassEvidence()
      emit('saved',body.score!,body.comment??'')
    }
    if(action==='rejected'){form.value.share=false;selectPane('智能批改')}
    await refresh()
    ElMessage.success(action==='draft'?'已暂存，学生不可见':action==='confirmed'?'成绩已确认，发布后学生可见':'已拒绝建议，可继续人工评分')
  }catch(e){error.value=problem(e)}
  finally{locked.value=false}
}
async function jump(loc:string,text:string){
  location.value=loc;quote.value=text;mode.value='正文'
  if(loc.includes('页'))page.value=Number(loc.match(/\d+/)?.[0]||1)
  await nextTick()
  const target=doc.value?.querySelector('.focus mark')??doc.value?.querySelector('.focus')
  target?.scrollIntoView({block:'center'})
}
function split(text:string){
  const i=text.indexOf(quote.value)
  return !quote.value||i===-1?[text]:[text.slice(0,i),quote.value,text.slice(i+quote.value.length)]
}
</script>
<template>
  <section class="work">
    <div class="source">
      <header><el-icon><Document /></el-icon><b>{{filename||'文字作答'}}</b><a v-if="source" :href="source" target="_blank" rel="noopener noreferrer" download>下载原件</a></header>
      <SegmentedControl v-model="mode" label="作答材料" variant="panel" :options="sourceTabs" />
      <div v-if="mode==='正文'" ref="doc" class="submitted-summary">
        <small v-if="desk?.scope && (desk.blocks.length!==1 || !!filename)">{{ desk.scope }}</small>
        <p v-if="desk?.warning" class="notice">{{desk.warning}}</p>
        <div class="submitted-text" v-for="(block,i) in desk?.blocks" :key="i" :class="{focus:location===block.location}">
          <small v-if="desk && (desk.blocks.length>1 || !!filename)">{{block.location}}</small>
          <pre v-if="location===block.location">{{split(block.text)[0]}}<mark v-if="split(block.text)[1]">{{quote}}</mark>{{split(block.text)[2]}}</pre>
          <pre v-else>{{block.text}}</pre>
        </div>
        <pre class="submitted-text" v-if="!desk?.blocks.length">{{text||(locked?'正在读取提交…':'无可提取的文字，请核对原件。')}}</pre>
      </div>
      <div v-else-if="mode==='任务要求'" class="submitted-summary"><pre class="submitted-text">{{requirement||'未填写作业要求'}}</pre></div>
      <iframe v-else-if="pdf" :src="source+'#page='+page+'&view=FitH&toolbar=1'" :title="filename"/>
      <img v-else-if="image" :src="source" :alt="filename"/>
    </div>
    <div class="review">
      <header class="review-head"><el-icon><EditPen /></el-icon><b>{{desk?(desk.state==='PENDING'?'作业评分':states[desk.state]):'正在读取'}}</b>
        <ReviewTools v-if="desk" :tid="tid" :id="id" :desk="desk" @refresh="load"/>
      </header>
      <small v-if="locked&&!generating" role="status">正在处理，请稍候…</small>
      <p v-if="error" class="notice" role="alert">{{error}} <el-button link @click="load">重新读取</el-button></p>
      <template v-if="desk">
        <SegmentedControl :model-value="pane" label="批改内容" variant="panel" :options="reviewTabs" @update:model-value="selectPane"/>
        <ReviewScores class="summary" :suggested="suggestion?.score" :final="form.score" :max="max"
          :dirty="pending?.has(id)" label="教师最终分">
          <template v-if="writable" #default>
            <el-input-number :key="String(locked)" v-model="form.score" aria-label="教师最终分" :min="0" :max="max" :precision="2" :controls="false" :disabled="locked" placeholder="未定分"/>
          </template>
        </ReviewScores>
        <div ref="panel" class="review-body">
        <p v-if="desk.state==='STALE'" class="notice" role="status">当前版本与上次批改不同，旧建议和暂存分未套用。请先核对批改历史。</p>
        <small v-if="suggestion?.reweighted">已按最新权重换算，沿用原有分析。</small>
        <p v-for="flag in suggestion?.reviewFlags" :key="flag" class="notice">{{flag}}</p>
        <el-button v-if="sceneStatus && !sceneStatus.HOMEWORK && pane==='智能批改' && writable && !confirmed" type="primary" @click="showConnection=true">查看 AI 状态</el-button>
        <GradingDialogue v-if="pane==='智能批改'" v-model="teacherNote" :desk="desk" :max="max" :reason="reason"
          :editable="writable" :busy="locked" :generating="generating" @generate="generate" @adopt="adopt" @basis="selectPane('四维评分')"/>
        <div v-else-if="pane==='四维评分' && !writable && !hasDimensions">
          <ContextNote>本次未记录分项评分，以下为评分权重。</ContextNote>
          <dl class="rubric-summary">
            <div v-for="k in codes" :key="k"><dt>{{axes[k]}}</dt><dd>{{desk.rubric.weights[k]}}%</dd></div>
          </dl>
        </div>
        <div v-else-if="pane==='四维评分'">
          <div class="line legend"><span>维度（百分制）</span><span>权重</span><span>AI 分</span><span>教师分</span></div>
          <div class="section" v-for="k in codes" :key="k">
            <div class="line"><b>{{axes[k]}}</b><span>{{desk.rubric.weights[k]}}%</span><span>{{suggestion?.dimensions?.find(d=>d.dimensionCode===k)?.score??'—'}}</span>
              <span v-if="!writable" class="dimension-score">{{ dims[k] ?? '—' }}</span>
              <el-input-number v-else v-model="dims[k]" :aria-label="axes[k]+'教师分'" :min="0" :max="100" :precision="2" :controls="false" :disabled="!editable" placeholder="—" @change="recalc"/>
            </div>
            <InfoPanel v-for="d in suggestion?.dimensions?.filter(x=>x.dimensionCode===k)" :key="k+':'+suggestion?.suggestionId">
              <template #title>评分依据 · 折合 {{d.contribution}} 分</template>
              <p>{{d.reason}}</p><button class="evidence" @click="jump(d.location,d.evidence)">{{d.location}}　“{{d.evidence}}”</button>
              <p>优点　{{d.strengths}}</p><p>不足　{{d.issues}}</p><p>改进　{{d.improvement}}</p>
            </InfoPanel>
          </div>
          <div v-if="amount!=null" class="weighted">教师加权得分　<b>{{amount}} / {{max}}</b></div>
          <div v-if="editable" class="buttons">
            <el-button v-if="generated" link type="primary" @click="adopt(true,false)">采用建议分</el-button>
            <el-button v-if="generated" link type="primary" @click="adopt(true,true)">采用评分与评语</el-button>
            <el-button link @click="dims={};form.share=false">清空维度</el-button>
          </div>
        </div>
        <div v-else-if="pane==='知识点'">
          <ContextNote v-if="!suggestion?.knowledgePoints?.length">暂无覆盖分析，请核对关联知识点和批改状态。</ContextNote>
          <ContextNote v-else>仅说明本次报告的覆盖情况，不计入考试得分率。</ContextNote>
          <article v-for="n in suggestion?.knowledgePoints" :key="n.knowledgeNodeId"><b>{{n.knowledgeNodeName}} · {{n.correctness}}</b>
            <p>{{n.suggestion}}</p><button v-if="n.location" class="evidence" @click="jump(n.location,n.evidence)">{{n.location}}　{{n.evidence}}</button>
          </article>
        </div>
        <div v-else>
          <article v-if="generated"><b>完成较好</b><p v-for="s in suggestion?.strengths" :key="s">{{s}}</p>
            <b>主要不足</b><p v-for="s in suggestion?.issues" :key="s">{{s}}</p>
            <b>改进建议</b><p v-for="s in suggestion?.improvements" :key="s">{{s}}</p>
          </article>
        </div>
        <section class="feedback">
          <label v-if="writable" for="student-comment">给学生的评语</label>
          <el-input v-if="writable" id="student-comment" v-model="form.comment" type="textarea" :rows="3" maxlength="2000" :disabled="locked" placeholder="成绩发布后，学生可见这段评语"/>
          <div v-else class="submitted-feedback"><strong>给学生的评语</strong><p>{{form.comment||'暂无评语'}}</p></div>
          <el-checkbox v-if="writable && amount!=null" v-model="form.share" :disabled="locked">发布时公开四维明细及已核对的反馈</el-checkbox>
        </section>
        </div>
        <footer v-if="writable">
          <el-input v-if="changed" v-model="form.adjustment" aria-label="内部调整说明" :disabled="locked" maxlength="500" :placeholder="'加权分 '+amount+'，请填写调分理由（仅教师可见）'"/>
          <div class="buttons">
            <el-button v-if="generated&&!confirmed" :disabled="locked" text @click="save('rejected')">拒绝建议</el-button>
            <el-button v-if="!confirmed" :disabled="locked" @click="save('draft')">暂存</el-button>
            <el-button type="primary" :disabled="locked" @click="save('confirmed')">{{confirmed?'保存修改':'确认评分'}}</el-button>
          </div>
        </footer>
      </template>
    </div>
  </section>
</template>
<style scoped src="../shared/submission.css"></style>
<style scoped>
.work {
  display:grid; grid-template-columns:minmax(0,1fr) minmax(314px,1.08fr); gap:18px;
  font-size:14px; line-height:1.6; color:var(--text-main); font-variant-numeric:tabular-nums; min-width:0; min-height:0;
}
.review,.source,.review-body { min-width:0; min-height:0; overflow:auto; scrollbar-width:thin; scrollbar-color:#a7c1bf transparent }
.review { display:flex; flex-direction:column; gap:10px }
.review > * { flex-shrink:0 }
.review .review-body { flex:1 1 auto; min-height:140px; padding-right:4px }
header,.buttons { display:flex; align-items:center; gap:8px; flex-wrap:wrap }
header { min-height:26px; font-size:16px }
header b { flex:1; overflow-wrap:anywhere }
header .el-icon,a,.evidence { color:var(--el-color-primary) }
header :deep(.el-button) { margin:0; font-size:13px }
.source > header,.source > .segmented-control { margin-bottom:10px }
.source .submitted-summary { gap:10px; border:0; background:none; padding:0 }
.source .submitted-text { padding:10px 12px; background:#f7f9fb; border:0; font-size:14px; line-height:1.75 }
.submitted-feedback { background:#f7f9fb; border:0; font-size:14px; line-height:1.65 }
.submitted-feedback strong { color:var(--text-main) }
.source .submitted-text { white-space:normal; overflow-wrap:anywhere }
.source .submitted-text small { display:block; margin-bottom:5px }
pre,.source pre.submitted-text { white-space:pre-wrap; overflow-wrap:anywhere; font-family:inherit; margin:0 }
a,.evidence { cursor:pointer; font-size:13px; text-decoration:none }
button:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:2px }
small,.legend { color:var(--text-secondary); font-size:12px }
.focus{background:#fff7dc;box-shadow:-4px 0 #cf9420}.focus mark{background:#ffde83;color:#402903}
iframe{border:0;width:100%;height:clamp(325px,calc(100vh - 514px),835px)}img{max-width:100%}
.rubric-summary { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:6px 16px; margin:10px 0; font-size:13px; color:#526571 }
.rubric-summary div { display:flex; justify-content:space-between; align-items:center }
.rubric-summary dd { margin:0; font-weight:600 }
.weighted{margin-top:10px;text-align:right}
.feedback{display:grid;gap:7px;margin:14px 0 6px;}
.feedback label{font-weight:600}
.feedback p{white-space:pre-wrap;margin:4px 0 0}
.line{display:grid;grid-template-columns:minmax(0,1fr) 40px 44px 72px;gap:3px;align-items:center}.section,article{padding:10px 0;border-bottom:1px solid #e0e9ed}
.section:has(.dimension-score) { padding-block:6px }
.dimension-score { color:var(--el-color-primary); font-weight:600; font-variant-numeric:tabular-nums }
.line .el-input-number{width:72px}p{margin:6px 0;overflow-wrap:anywhere}.evidence{background:#edf6f6;border:none;border-radius:8px;text-align:left;padding:8px;width:100%}
.buttons{margin-top:10px;justify-content:flex-end;gap:5px}.buttons :deep(.el-button){margin:0}
footer{border-top:1px solid var(--border-light);padding-top:10px}footer .buttons:only-child{margin:0}.notice{color:#88470d;background:#fff5e5;padding:9px}.work ::selection{background:#bee9df}
@media(max-height:740px) {
  .review { gap:8px }
  .source > header,.source > .segmented-control { margin-bottom:8px }
}
@media(max-width:1150px){.work{grid-template-columns:minmax(0,1fr)}.review{overflow:visible}.review .review-body{overflow:visible;min-height:0}.source{max-height:340px}}
@media(max-width:540px){.line{grid-template-columns:minmax(0,1fr) 36px 42px 65px}.line .el-input-number{width:65px}}
</style>

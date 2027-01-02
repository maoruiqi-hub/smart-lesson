<script setup lang="ts">
import {computed,nextTick,onMounted,ref,watch} from 'vue'
import {ElMessage} from 'element-plus'
import { invalidateClassEvidence } from '../teaching/classEvidence'
import { sceneStatus, showConnection } from '../../stores/portable'
import KnowledgeTags from '../KnowledgeTags.vue'
import ReviewTools from './ReviewTools.vue'
import GradingDialogue from './GradingDialogue.vue'
import {axes,codes,path,problem,read,send,weighted,type Desk,type PendingReview,type Review,type Scale} from '../../api/grading'
const props=defineProps<{tid:number;id:number;editable:boolean;url:string;filename:string;max:number;text:string;requirement:string;initialScore?:number;initialComment?:string;pending?:Map<number,PendingReview>}>()
const emit=defineEmits<{saved:[score:number,comment:string]}>()
const url=path(props.tid,props.id)
const desk=ref<Desk>()
const form=ref<Review>({share:false})
const dims=ref<Partial<Scale>>({})
const locked=ref(false)
const error=ref('')
const pane=ref('智能批改')
function coverageType(verdict:string) {
  if (verdict==='正确覆盖') return 'success'
  if (verdict==='理解错误') return 'danger'
  if (verdict==='部分覆盖'||verdict==='未覆盖') return 'warning'
  return 'info'
}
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
const suggestion=computed(()=>desk.value?.suggestion)
const feedbackGroups=computed(()=>[
  {label:'完成较好',items:suggestion.value?.strengths},
  {label:'主要不足',items:suggestion.value?.issues},
  {label:'改进建议',items:suggestion.value?.improvements},
].filter(group=>group.items?.length))
const aiStatus=computed(()=>{
  const state=desk.value?.state
  if(generating.value||state==='GENERATING')return '正在评估…'
  if(state==='PARSING')return '正在读取作业…'
  return '未评估'
})
const amount=computed(()=>desk.value?weighted(dims.value,desk.value.rubric.weights,props.max):undefined)
const changed=computed(()=>amount.value!=null&&form.value.score!=null&&form.value.score!==amount.value)
const generated=computed(()=>!!suggestion.value?.suggestionId)
const hasDimensions=computed(()=>codes.some(k=>dims.value[k]!=null) || !!suggestion.value?.dimensions?.length)
const published=computed(()=>desk.value?.state==='PUBLISHED')
const confirmed=computed(()=>!!desk.value?.confirmed||desk.value?.state==='CONFIRMED')
const writable=computed(()=>props.editable&&!published.value)
const editable=computed(()=>writable.value&&!locked.value)
const reason=computed(()=>{
  if(published.value)return '成绩已发布，当前作业仅供查看。'
  if(!props.editable)return '当前任务仅供查看。'
  if(confirmed.value)return '评分已确认，发布前仍可手动修改。'
  if(!desk.value?.rubric.enabled)return '智能批改已关闭，可在评分标准中开启。'
  if(sceneStatus.value && !sceneStatus.value.HOMEWORK)return '智能批改暂不可用。可直接给分、写评语，或按四维评分。'
  if(!sceneStatus.value && desk.value.aiConfigured===false)return '智能批改暂不可用。可直接给分、写评语，或按四维评分。'
  if(['GENERATING','PARSING'].includes(desk.value.state))return '正在处理这份作业，稍后请刷新查看结果。'
  return desk.value.warning
})
watch(pane,()=>{
  if(panel.value)panel.value.scrollTop=0
})
async function showBasis(){
  pane.value='四维评分'
  await nextTick()
  const first=panel.value?.querySelector<HTMLDetailsElement>('.section details')
  if(first)first.open=true
}
let baseline=''
function snapshot(){return JSON.stringify([form.value,dims.value])}
watch([form,dims],()=>{
  if(!baseline||!desk.value||!props.pending||!writable.value)return
  if(snapshot()===baseline)props.pending.delete(props.id)
  else props.pending.set(props.id,{revision:desk.value.revision,form:{...form.value},dims:{...dims.value}})
},{deep:true,flush:'sync'})
function applyDesk(data:Desk,reset=false){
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
async function load(keepEdits=false){
  if(locked.value)return
  locked.value=true;error.value=''
  try{
    applyDesk(await read<Desk>(url),!keepEdits)
    if(keepEdits){
      form.value.share=false
      const draft=props.pending?.get(props.id)
      if(draft && desk.value)draft.revision=desk.value.revision
    }
  }catch(e){error.value=problem(e)}finally{locked.value=false}
}
onMounted(()=>load())
function refreshRubric(){return load(true)}
defineExpose({rubric:computed(()=>desk.value?.rubric),locked,refreshRubric})
async function generate(){
  const note=teacherNote.value.trim()
  if(!desk.value||locked.value||reason.value||(generated.value&&!note))return
  locked.value=true;generating.value=true;error.value=''
  try{
    await send(url+'/generate?force='+generated.value,{
      teacherNote:note,revision:desk.value.revision,suggestionId:suggestion.value?.suggestionId
    })
    applyDesk(await read<Desk>(url))
    const draft=props.pending?.get(props.id)
    if(draft && desk.value)draft.revision=desk.value.revision
    teacherNote.value=''
    form.value.share=false
    pane.value='智能批改'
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
    if(action==='rejected'){form.value.share=false;pane.value='智能批改'}
    applyDesk(await read<Desk>(url))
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
  <section class="work assessment-scope">
    <div class="analysis-block source">
      <header><b>{{filename||'学生作答'}}</b><a v-if="source" :href="source" target="_blank" rel="noopener noreferrer" download>下载原件</a></header>
      <nav><button v-for="tab in (pdf||image?['正文','原件','任务要求']:['正文','任务要求'])" :key="tab" :aria-pressed="mode===tab" @click="mode=tab">{{tab}}</button></nav>
      <div v-if="mode==='正文'" ref="doc" class="paper">
        <p v-if="desk?.warning" class="notice">{{desk.warning}}</p>
        <div v-for="(block,i) in desk?.blocks" :key="i" :class="{focus:location===block.location}">
          <small v-if="location===block.location || (desk?.blocks.length ?? 0)>1">{{block.location}}</small>
          <pre v-if="location===block.location">{{split(block.text)[0]}}<mark v-if="split(block.text)[1]">{{quote}}</mark>{{split(block.text)[2]}}</pre>
          <pre v-else>{{block.text}}</pre>
        </div>
        <pre v-if="!desk?.blocks.length">{{text||(locked?'正在读取提交…':'无可提取的文字，请核对原件。')}}</pre>
      </div>
      <div v-else-if="mode==='任务要求'" class="paper"><pre>{{requirement||'未填写作业要求'}}</pre></div>
      <iframe v-else-if="pdf" :src="source+'#page='+page+'&view=FitH&toolbar=1'" :title="filename"/>
      <img v-else-if="image" :src="source" :alt="filename"/>
    </div>
    <div class="analysis-block review">
      <header class="review-head"><b>作业评分</b>
        <ReviewTools v-if="desk" :tid="tid" :id="id" :desk="desk" @refresh="refreshRubric"/>
      </header>
      <el-skeleton v-if="locked&&!desk" :rows="4" animated/>
      <p v-if="error" class="notice" role="alert">{{error}} <el-button link @click="load(!!desk)">重新读取</el-button></p>
      <template v-if="desk">
        <div class="summary" aria-live="polite">
          <div><span v-if="writable || suggestion?.score!=null">AI 建议分</span>
            <strong v-if="suggestion?.score!=null">{{suggestion.score}}<small> / {{max}}</small></strong>
            <div v-else class="ai-status">{{aiStatus}}</div>
          </div>
          <div><span>教师最终分</span>
            <div v-if="writable" class="final">
              <el-input-number v-model="form.score" aria-label="教师最终分" :min="0" :max="max" :precision="2" :controls="false" :disabled="locked" placeholder="输入分数"/>
              <small> / {{max}}</small>
            </div>
            <template v-else><strong>{{form.score??'—'}}</strong> / {{max}}</template>
          </div>
        </div>
        <div ref="panel" class="review-body">
          <el-tabs v-model="pane" class="review-tabs" aria-label="批改内容">
            <el-tab-pane name="智能批改" label="智能批改">
              <p v-if="suggestion?.reweighted" class="reweighted">已按最新权重换算</p>
              <el-button v-if="sceneStatus && !sceneStatus.HOMEWORK && writable && !confirmed" link type="primary" @click="showConnection=true">查看 AI 状态</el-button>
              <GradingDialogue v-model="teacherNote" :desk="desk" :max="max" :reason="reason"
                :editable="writable" :busy="locked" :generating="generating" @generate="generate" @adopt="adopt" @basis="showBasis"/>
            </el-tab-pane>
            <el-tab-pane name="四维评分" label="四维评分" lazy>
              <div class="line legend"><span>维度（百分制）</span><span>权重</span><span>AI 分</span><span>教师分</span></div>
              <div v-if="!writable && !hasDimensions"><p>本次未记录分项评分，以下为评分权重。</p>
          <dl class="rubric-summary">
            <div v-for="k in codes" :key="k"><dt>{{axes[k]}}</dt><dd>{{desk.rubric.weights[k]}}%</dd></div>
          </dl>
</div>
              <template v-else>
              <div class="section" v-for="k in codes" :key="k">
                <div class="line"><b>{{axes[k]}}</b><span>{{desk.rubric.weights[k]}}%</span><span>{{suggestion?.dimensions?.find(d=>d.dimensionCode===k)?.score??'—'}}</span>
                  <span v-if="!writable" class="dimension-score">{{ dims[k] ?? '—' }}</span>
                  <el-input-number v-else v-model="dims[k]" :aria-label="axes[k]+'教师分'" :min="0" :max="100" :precision="2" :controls="false" :disabled="!editable" placeholder="—" @change="recalc"/>
                </div>
                <details v-for="d in suggestion?.dimensions?.filter(x=>x.dimensionCode===k)" :key="suggestion?.suggestionId">
                  <summary>评分依据<span v-if="d.contribution!=null"> · 折合 {{Number(d.contribution.toFixed(2))}} 分</span></summary>
                  <p v-if="d.reason">{{d.reason}}</p>
                  <button v-if="d.location && d.evidence" class="evidence" @click="jump(d.location,d.evidence)">{{d.location}}　“{{d.evidence}}”</button>
                  <p v-if="d.strengths">优点　{{d.strengths}}</p>
                  <p v-if="d.issues && d.issues!==d.reason">不足　{{d.issues}}</p>
                  <p v-if="d.improvement">改进　{{d.improvement}}</p>
                </details>
              </div>
              <div class="weighted">教师加权得分　<b>{{amount??'—'}} / {{max}}</b></div>
              </template>
              <div v-if="editable" class="buttons">
                <el-button v-if="generated" link type="primary" @click="adopt(true,false)">采用建议分</el-button>
                <el-button v-if="generated" link type="primary" @click="adopt(true,true)">采用评分与评语</el-button>
                <el-button link @click="dims={};form.share=false">清空维度</el-button>
              </div>
            </el-tab-pane>
            <el-tab-pane name="知识点" lazy>
              <template #label><span title="本次报告的覆盖情况不计入考试掌握度">知识点</span></template>
              <el-empty v-if="!suggestion?.knowledgePoints?.length" description="暂无覆盖分析" :image-size="52"/>
              <article v-for="n in suggestion?.knowledgePoints" :key="n.knowledgeNodeId">
                <div class="coverage-heading">
                  <KnowledgeTags :items="[n.knowledgeNodeName]"/>
                  <el-tag size="small" :type="coverageType(n.correctness)">{{n.correctness}}</el-tag>
                </div>
                <p>{{n.suggestion}}</p><button v-if="n.location" class="evidence" @click="jump(n.location,n.evidence)">{{n.location}}　{{n.evidence}}</button>
              </article>
            </el-tab-pane>
            <el-tab-pane name="反馈" label="反馈" lazy>
              <el-empty v-if="!feedbackGroups.length" description="暂无反馈" :image-size="52"/>
              <article v-for="group in feedbackGroups" :key="group.label">
                <b>{{group.label}}</b>
                <p v-for="s in group.items" :key="s">{{s}}</p>
              </article>
            </el-tab-pane>
          </el-tabs>
          <section class="feedback">
            <label for="student-comment">给学生的评语</label>
            <el-input v-if="writable" id="student-comment" v-model="form.comment" type="textarea" :rows="3" maxlength="2000" :disabled="locked" placeholder="发布成绩后学生可见"/>
            <p v-else>{{form.comment||'暂无评语'}}</p>
            <el-checkbox v-if="writable && amount!=null" v-model="form.share" :disabled="locked">发布时公开四维明细及已核对的反馈</el-checkbox>
          </section>
        </div>
        <footer v-if="writable">
          <el-input v-if="changed" v-model="form.adjustment" aria-label="内部调整说明" :disabled="locked" maxlength="500" :placeholder="'加权分 '+amount+'，请填写调分理由（仅教师可见）'"/>
          <div class="buttons">
            <el-button v-if="generated&&!confirmed" class="reject" :disabled="locked" link @click="save('rejected')">拒绝建议</el-button>
            <el-button v-if="!confirmed" :disabled="locked" @click="save('draft')">暂存</el-button>
            <el-button type="primary" :disabled="locked" @click="save('confirmed')">{{confirmed?'保存修改':'确认评分'}}</el-button>
          </div>
        </footer>
      </template>
    </div>
  </section>
</template>
<style scoped>
.rubric-summary>div{display:flex;justify-content:space-between;padding:6px 0}
.work{display:grid;grid-template-columns:minmax(0,1.1fr) minmax(350px,1fr);gap:16px;font-size:15px;line-height:1.7;color:#243b43;font-variant-numeric:tabular-nums;min-width:0;min-height:0}
.review,.source,.review-body{min-width:0;min-height:0;overflow:auto;scrollbar-width:thin;scrollbar-color:#97bab6 transparent}
.review,.source{padding:18px 20px;border-color:#dfe8e9}
.review{display:flex;flex-direction:column;container-type:inline-size}
.review>*{flex-shrink:0}
.review .review-body{flex:1 1 auto;min-height:154px;margin-right:-10px;padding-right:10px}
header,nav,.buttons{display:flex;align-items:center;gap:10px;flex-wrap:wrap}
header{margin-bottom:12px}
header b{flex:1;overflow-wrap:anywhere;font-size:17px;font-weight:600;color:#20363e}
header :deep(.el-button+.el-button){margin-left:6px}
.coverage-heading{display:flex;align-items:center;flex-wrap:wrap;gap:6px}
nav button,.evidence,summary,a{cursor:pointer;color:var(--el-color-primary);font:inherit}
nav button,.evidence{background:none;border:0;padding:6px 0}
button:focus-visible,summary:focus-visible{outline:2px solid var(--el-color-primary);outline-offset:2px}
nav{border-bottom:2px solid var(--el-border-color-light);gap:28px;margin-bottom:10px}
nav button{height:40px;color:#465b63;border-bottom:2px solid transparent;margin-bottom:-2px}
nav button:hover,nav button[aria-pressed=true]{color:var(--el-color-primary);border-color:currentColor;font-weight:600}
small,.legend,.reweighted{color:#586e76;font-size:14px}
.paper{padding:8px 2px}
pre{white-space:pre-wrap;overflow-wrap:anywhere;margin:3px 0 14px;line-height:1.85;font-family:Consolas,"Microsoft YaHei",sans-serif}
.focus{background:#fff7dc;box-shadow:-4px 0 #cf9420}.focus mark{background:#ffde83;color:#402903}
iframe{border:0;width:100%;height:clamp(325px,calc(100vh - 514px),835px)}img{max-width:100%}
.summary{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1.1fr);align-items:center;margin:0 0 8px;background:#f3f8f7;border-radius:6px;padding:14px 0}
.summary>div{display:flex;align-items:center;gap:8px 20px;padding:0 20px}
.summary>div+div{border-left:1px solid #d8e6e3}
.summary span{color:#435e63;white-space:nowrap}
.ai-status{display:flex;align-items:center;min-height:32px;color:#526971;font-weight:500}
.summary strong,.final{display:flex;align-items:baseline;gap:6px;min-height:32px;font-size:24px;line-height:1.3;color:#146a60;white-space:nowrap}
.summary small{font-weight:400}
.final .el-input-number{width:96px}
.final :deep(input){font-size:17px;font-weight:600;color:#1b4038}
.final :deep(input::placeholder){font-size:14px;font-weight:400}
.review-tabs{--el-tabs-header-height:42px}
.review-tabs :deep(.el-tabs__header){position:sticky;top:0;z-index:3;background:#fff;margin-bottom:16px}
.review-tabs :deep(.el-tabs__item){font-size:15px;padding-inline:14px}
.review-tabs :deep(.el-tabs__item.is-active){font-weight:600}
.review-tabs :deep(.el-empty){padding:16px 0}
.weighted{margin-top:12px;text-align:right;color:#476369}
.weighted b{font-size:18px;color:#146a60}
.feedback{display:grid;gap:9px;margin:18px 0 6px;padding-top:16px;border-top:1px solid #e1eae9}
.feedback label{font-weight:600;color:#1d343c}
.feedback :deep(textarea){font:inherit;line-height:1.65;padding:9px 12px}
.feedback p{white-space:pre-wrap}
.feedback :deep(.el-checkbox){height:auto;white-space:normal}
.line{display:grid;grid-template-columns:minmax(0,1fr) 14% 16% 84px;gap:6px;align-items:center;text-align:center}
.line>:first-child{text-align:left}
.legend{background:#f3f7f7;padding:8px 0}
.legend span:first-child{padding-left:8px}
.section,article{padding:14px 0;border-bottom:1px solid #e0e9ed}
article:first-child{padding-top:0}
article:last-child{border-bottom:0;padding-bottom:0}
.line .el-input-number{width:100%;min-width:0}
details{margin-top:4px;font-size:14px}
p{margin:6px 0;overflow-wrap:anywhere}
.evidence{background:#f3f8f7;text-align:left;padding:8px 12px;width:100%;overflow-wrap:anywhere}
.buttons{margin-top:10px;justify-content:flex-end;gap:10px}
.buttons :deep(.el-button){margin:0}
footer{border-top:1px solid #dfe7ed;padding-top:14px;margin-top:10px}
footer .buttons:only-child{margin:0}
footer .buttons .reject{margin-right:auto;color:#526971}
footer .buttons .reject:hover{color:var(--el-color-danger)}
.notice{color:#88470d;background:#fff5e5;padding:9px}
.work ::selection{background:#bee9df}
@container (max-width:560px){
  .summary>div{gap:8px;padding:0 10px}
  .final .el-input-number{width:86px}
  .final :deep(.el-input__wrapper),.line :deep(.el-input__wrapper){padding-inline:5px}
}
@container (max-width:450px){
  .summary>div{align-items:flex-start;flex-direction:column;gap:3px;padding:0 14px}
  .summary{padding-block:10px}
  .summary span{font-size:14px}
}
@container (max-width:400px){
  .review-tabs :deep(.el-tabs__item){padding-inline:7px;font-size:14px}
  .summary>div{padding-inline:8px}
  .summary strong,.final{font-size:20px;gap:4px}
  .final .el-input-number{width:80px}
  .line{grid-template-columns:minmax(0,1fr) 36px 42px 62px;font-size:14px}
  .legend span:first-child{padding-left:0}
  .buttons{gap:6px}
}
@media(max-width:1450px),(max-height:850px){
  .review,.source{padding:12px 14px}
  header{margin-bottom:8px}
  .review-tabs :deep(.el-tabs__header){margin-bottom:12px}
  .feedback{margin:14px 0 0;padding-top:12px}
  footer{padding-top:10px}
}
@media(min-width:1151px) and (max-height:850px){
  .summary{padding-block:10px;margin-bottom:4px}
  .review-tabs{--el-tabs-header-height:38px}
  .review-tabs :deep(.el-tabs__header){margin-bottom:10px}
}
@media(max-width:1150px){
  .work{grid-template-columns:minmax(0,1fr)}
  .review,.review .review-body{overflow:visible;min-height:0}
  .source{max-height:340px}
}
</style>

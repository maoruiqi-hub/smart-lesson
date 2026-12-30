<script setup lang="ts">
import {classChecks,classEvidence,coverage,stemKey,targetFor,unseen} from './classEvidence'
import SegmentedControl from '../shared/SegmentedControl.vue'
import { ref,computed,nextTick,onMounted,watch } from 'vue'
import { editPractice } from '../../stores/practiceDraft'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import ContextNote from '../shared/ContextNote.vue'
import QuestionPreview from '../shared/QuestionPreview.vue'
import { Document, View, Clock, Tickets, ArrowRight } from '@element-plus/icons-vue'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { semesterClasses,teaching } from '../../stores/teaching'
import { getQuestions, type QuestionDto } from '../../api/questions'
import { assistant,get,post } from '../../api/teaching'
interface Item{estimatedMinutes?:number;type:string;stem:string;answer:string;options:string[];analysis:string;points:number;source:string;selected:boolean;knowledgeNodeIds:number[]}
interface Proposal{knowledgeNodeIds?:number[];taskType?:string;title:string;classId:number;graphVersion:number;kind:string;minutes?:number;questions:Item[];description?:string;probe:string;aiPolicy:string;sources?:{source:string;location:string;text:string}[]}
interface Plan{id?:number;requestId:string;proposal:Proposal}
const props=defineProps<{room?:number;}>()
const route=useRoute()
const batch=ref(!props.room && typeof route.query.batch==='string'&&/^[0-9a-f]{64}$/.test(route.query.batch)?route.query.batch:'')
const {confirmed,knowledgeNames}=useCourseKnowledge()
const title=ref(''),topic=ref<number>(),count=ref(2),minutes=ref(15),total=ref(10)
const targets=ref<number[]>(props.room ? [props.room] : []),answers=ref(false),plan=ref<Plan[]>([]),history=ref<Plan[]>([]),receipt=ref<number[]>([])
const preview=ref<HTMLElement>()
const busy=ref(false),message=ref(''),tab=ref(0)
const rooms=computed(()=>semesterClasses.value.filter(c=>c.status==='OPEN'))
const roomName=(id:number)=>teaching.classes.find(c=>c.id===id)?.className||'教学班 '+id

const saved=ref<Record<string,number>>({})
const picked=(p:Proposal)=>p.questions?.filter(q=>q.selected)||[]
function estimated(p:Proposal){
  const rows=picked(p)
  return rows.length&&rows.every(q=>q.estimatedMinutes)?rows.reduce((sum,q)=>sum+(q.estimatedMinutes||0),0):null
}
const duplicates=computed(()=>{
  const stems=plan.value.flatMap(p=>picked(p.proposal).map(q=>stemKey(q.stem)))
  return stems.length-new Set(stems).size
})
function parse(raw:string){try{return JSON.parse(raw)}catch{return raw}}
function make(q:QuestionDto,pts:number):Item{
  const options=parse(q.optionsJson||'[]')
  const answer=parse(q.answerJson)
  return {type:q.questionType,stem:q.stem,answer:Array.isArray(answer)&&q.questionType==='MULTIPLE'?answer.join(''):typeof answer==='string'?answer:JSON.stringify(answer),analysis:q.analysis||'',points:pts,options:Array.isArray(options)?options:[],selected:true,source:'题库 #'+q.id,knowledgeNodeIds:q.validKnowledgeNodeIds||[]}
}
function show(list:Plan[],ids:number[]=[],key=''){
  batch.value=key;plan.value=list;answers.value=false;receipt.value=ids;tab.value=0;message.value=''
  if(list.length) nextTick(()=>{
    preview.value?.focus({preventScroll:true})
    preview.value?.scrollIntoView({block:'start'})
  })
}
async function generate(){
  if(busy.value)return
  if(!targets.value.length||!title.value.trim()||!count.value||!(total.value>=count.value)||!minutes.value)return ElMessage.warning('请核对班级、标题、题数、分值和时长')
  busy.value=true;show([])
  try{
    const version=await get<number>(assistant+'/version')
    const used=new Set<string>(),result:Plan[]=[]
    for(const room of targets.value){
      const [evidence,checks]=await Promise.all([classEvidence(room),classChecks(room)])
      if(evidence.unavailable){message.value=roomName(room)+'有未能核对的历史试卷，暂不能保证换题，请检查考试记录';return}
      const pool:QuestionDto[]=[]
      for(let page=1;page<=20;page++){
        const r=(await getQuestions({classId:room,page,pageSize:100,knowledgeNodeIds:topic.value?String(topic.value):undefined})).data
        pool.push(...r.records)
        if(!r.records.length||pool.length>=r.total)break
      }
      const eligible=pool.filter(unseen(evidence)).filter(q=>q.status==='PUBLISHED'&&q.answerJson&&q.validKnowledgeNodeIds?.length&&!q.invalidKnowledgeNodeIds?.length&&['SHORT','SINGLE','MULTIPLE','FILL','JUDGE'].includes(q.questionType)&&(!topic.value||q.validKnowledgeNodeIds.includes(topic.value)))
      const distinct=[...new Map(eligible.map(q=>[stemKey(q.stem),q])).values()]
      const priorities=new Map<number,number>()
      for(const id of new Set(distinct.flatMap(q=>q.validKnowledgeNodeIds??[]))){
        const focus=targetFor(id,evidence,checks)
        priorities.set(id,(focus?1:0)+coverage(evidence,id).weak)
      }
      const urgency=(q:QuestionDto)=>Math.max(0,...(q.validKnowledgeNodeIds??[]).map(id=>priorities.get(id)??0))
      distinct.sort((a,b)=>Number(used.has(stemKey(a.stem)))-Number(used.has(stemKey(b.stem))) || urgency(b)-urgency(a) || (a.usageCount??0)-(b.usageCount??0) || a.id-b.id)
      if(distinct.length<count.value){message.value=roomName(room)+'排除本班历史考试题号及相同题干后，仅找到 '+distinct.length+' 道可用题，请调整范围';return}
      const chosen=distinct.slice(0,count.value)
      chosen.forEach(q=>used.add(stemKey(q.stem)))
      const requestId='web-'+crypto.randomUUID()
      const questions=chosen.map((q,i)=>make(q,Math.floor(total.value/count.value)+(i<total.value%count.value?1:0)))
      result.push({requestId,proposal:{kind:'PAPER',classId:room,graphVersion:version,title:title.value.trim(),minutes:minutes.value,questions,aiPolicy:'先独立作答，再使用工具核对。',probe:[...new Set(chosen.flatMap(q=>q.validKnowledgeNodeIds??[]))].map(id=>targetFor(id,evidence,checks)).filter(Boolean).slice(0,2).join('。').slice(0,180)||'改变一个输入条件，独立解释输出的变化。'}})
    }
    show(result)
  }finally{busy.value=false}
}
const historyState = ref<'loading'|'failed'|'ready'>('loading')
async function refresh(){
  if (props.room) return
  historyState.value = 'loading'
  try {
    history.value=await get<Plan[]>(assistant+'/reviews')
    historyState.value = 'ready'
  } catch { historyState.value = 'failed' }
}
async function approve(){
  busy.value=true
  try{
    const r=await post<{draftIds:number[]}>(batch.value?assistant+'/previews/'+batch.value+'/confirm':assistant+'/review',batch.value?{}:plan.value)
    receipt.value=r.draftIds
    ElMessage.success('已送审，尚未发布给学生')
    await refresh()
  }finally{busy.value=false}
}
async function toBank(row:Plan,index:number){
  const id=receipt.value[index]
  if(!id||busy.value||saved.value[row.requestId])return
  const added=picked(row.proposal).filter(q=>!/^题库 #[0-9]{1,18}$/.test(q.source)).length
  if(added&&!await ElMessageBox.confirm('将向本课题库新增 '+added+' 道题，并创建试卷草稿。学生暂不可见。','确认入库').then(()=>true,()=>false))return
  busy.value=true
  try{
    const result=await post<{paperId:number}>(assistant+'/reviews/'+id+'/paper',{})
    saved.value[row.requestId]=result.paperId
    ElMessage.success('试卷草稿 #'+result.paperId+' 可在题库组卷中查看')
  }finally{busy.value=false}
}
watch([title,count,total,minutes,topic,targets],()=>{if(!batch.value&&plan.value.length&&!receipt.value.length)show([])},{deep:true})
onMounted(async()=>{
  if(props.room)return
  void refresh()
  if(batch.value){
    try{show(await get<Plan[]>(assistant+'/previews/'+batch.value),[],batch.value)}
    catch{message.value='预览不可用，请核对登录账号、授权和图谱版本。'}
  }
})
</script>
<template>
  <section class="desk">
    <section class="sheet">
      <header><h2><el-icon><Tickets/></el-icon>{{room?'分班组卷':batch?'外部助手送来的备课方案':'备课审阅'}}</h2><el-button v-if="batch" @click="show([]);$router.replace({path:$route.path,query:{tab:'review'}})">返回审阅列表</el-button><el-button v-if="!room" link type="primary" @click="$router.push('/teacher/api-keys')">管理 API 密钥</el-button></header>
      <ContextNote v-if="!room && !batch">从外部助手提供的预览链接核对方案，确认送审后可在下方查看记录。
        <template #action><el-button @click="$router.push('/teacher/exams?tab=classes')">分班组卷</el-button></template>
      </ContextNote>
      <p v-if="room">排除本班历史试卷中的题号及相同题干。优先选择本班作业和复测中需要核对的知识点。</p>
      <el-form v-if="room"  label-position="top" :disabled="busy" class="fields">
        <el-form-item label="测验名称"><el-input v-model="title" placeholder="例如，随堂小测" maxlength="105"/></el-form-item>
        <el-form-item label="教学班"><el-select v-model="targets" multiple collapse-tags collapse-tags-tooltip><el-option v-for="r in rooms" :key="r.id" :value="r.id" :label="r.className"/></el-select></el-form-item>
        <el-form-item label="知识点"><el-select v-model="topic" filterable clearable placeholder="全部知识点"><el-option v-for="n in confirmed" :key="n.id" :value="n.id" :label="n.nodeName"/></el-select></el-form-item>
        <el-form-item label="题数"><el-input-number v-model="count" :min="1" :max="30" :precision="0"/></el-form-item>
        <el-form-item label="总分"><el-input-number v-model="total" :min="count" :max="300" :precision="0"/></el-form-item>
        <el-form-item label="时限（分钟）"><el-input-number v-model="minutes" :min="1" :max="300" :precision="0"/></el-form-item>
        <div class="generate">
          <span>已选 <b>{{targets.length}}</b> 个教学班</span>
          <el-button type="primary" :icon="View" :loading="busy" @click="generate">生成预览</el-button>
        </div>
      </el-form>
      <el-alert v-if="message" type="warning" :title="message"/>
    </section>
    <section v-if="plan.length" ref="preview" class="sheet preview" tabindex="-1" aria-label="方案预览">
      <header><h2><el-icon><Tickets/></el-icon>{{batch?'外部助手预览':'整卷核对'}} · {{plan.length}} 份<span v-if="plan.length>1"> · 重复 {{duplicates}} 题次</span></h2>
        <SegmentedControl v-model="answers" variant="inline" label="审阅模式" v-if="plan.some(p=>p.proposal.kind==='PAPER')" :options="[{id:false,label:'看题面'},{id:true,label:'核对答案'}]" />
      </header>
      <div class="switcher" :class="{show:plan.length>2}"><SegmentedControl v-model="tab" variant="inline" label="预览教学班" :options="plan.map((r,id)=>({id,label:roomName(r.proposal.classId)}))" /></div>
      <div class="papers" :class="{pair:plan.length===2}">
        <article v-for="(r,i) in plan" :key="r.requestId" :class="{other:i!==tab}" v-show="plan.length<=2||tab===i">
          <h3>{{r.proposal.title}}</h3>
          <small>{{roomName(r.proposal.classId)}}</small>
          <p v-if="r.proposal.kind==='TASK'">补练 · {{knowledgeNames(r.proposal.knowledgeNodeIds||[]).join('、')}}</p>
          <p class="metadata" v-if="r.proposal.minutes&&r.proposal.kind==='PAPER'">{{picked(r.proposal).length}} 题　{{picked(r.proposal).reduce((s,q)=>s+q.points,0)}} 分　限时 {{r.proposal.minutes}} 分钟<span v-if="estimated(r.proposal)">　预计 {{estimated(r.proposal)}} 分钟</span></p>
          <p v-if="r.proposal.description">{{r.proposal.description}}</p>
          <div v-for="src in r.proposal.sources" :key="src.source+src.location"><small>{{src.source}} · {{src.location}}</small><p>{{src.text}}</p></div>
          <div class="question" v-for="(q,j) in picked(r.proposal)" :key="j">
            <QuestionPreview :number="j+1" :stem="q.stem" :points="q.points" :options="q.options"
              :answer="answers ? q.answer : undefined" :analysis="answers ? q.analysis : undefined"
              :source="answers ? q.source : undefined"
              :knowledge="answers ? knowledgeNames(q.knowledgeNodeIds).join('、') : undefined" />
          </div>
          <dl v-if="r.proposal.probe || r.proposal.aiPolicy">
            <template v-if="r.proposal.probe"><dt>独立复测</dt><dd>{{r.proposal.probe}}</dd></template>
            <template v-if="r.proposal.aiPolicy"><dt>工具使用</dt><dd>{{r.proposal.aiPolicy}}</dd></template>
          </dl>
          <el-button v-if="receipt.length&&r.proposal.kind==='TASK'&&r.proposal.taskType==='HOMEWORK'" @click="editPractice($router,{classId:r.proposal.classId,ids:r.proposal.knowledgeNodeIds||[],title:r.proposal.title,description:[r.proposal.description,r.proposal.probe,r.proposal.aiPolicy].filter(Boolean).join('\n')})">带到任务编辑页</el-button>
          <el-button v-if="receipt.length&&r.proposal.kind==='PAPER'" :disabled="!!saved[r.requestId]||busy" @click="toBank(r,i)">{{saved[r.requestId]?'已存为试卷 #'+saved[r.requestId]:'存为试卷草稿'}}</el-button>
        </article>
      </div>
      <ContextNote class="decision">
        <strong v-if="receipt.length">送审记录 #{{receipt.join('、#')}} · 未发布</strong>
        <template v-else>本次送审 {{plan.length}} 份方案，教师发布后学生才能查看。</template>
        <template #action>
          <el-button v-if="!receipt.length" :loading="busy" type="primary" @click="approve">确认整批送审</el-button>
          <el-button v-else-if="plan.some(p=>p.proposal.kind==='PAPER')" @click="$router.push('/teacher/exams?tab=papers')">查看试卷库</el-button>
        </template>
      </ContextNote>
    </section>
    <section v-if="!room" class="sheet recent">
      <header><h2><el-icon><Clock/></el-icon>最近送审</h2><small v-if="historyState==='ready'">{{history.length}} 条记录</small></header>
      <el-skeleton v-if="historyState==='loading'" :rows="1" />
      <div v-else-if="historyState==='failed'" role="alert">送审记录加载失败。<el-button link type="primary" @click="refresh">重试</el-button></div>
      <div v-else-if="!history.length"  class="blank"><el-icon><Document/></el-icon>确认送审后，可在这里查看各班的备课方案</div>
      <button v-for="row in history" :key="row.id" class="history" @click="show([row],[row.id!])"><el-icon><Document/></el-icon>{{row.proposal.title}}<small>{{roomName(row.proposal.classId)}} · #{{row.id}}</small><el-icon><ArrowRight/></el-icon></button>
    </section>
  </section>
</template>
<style scoped>
.desk { display:grid; gap:14px; container-type:inline-size; color:#20363e; font-size:14px }
.sheet { padding:18px 22px; background:white; border:1px solid #e2e9ed; border-radius:14px; min-width:0 }
header,.generate,.history,h2 { display:flex; align-items:center; flex-wrap:wrap; gap:10px }
header,.generate { justify-content:space-between }
header { margin-bottom:16px }
h2,h3 { margin:0; font-size:16px }
h2 .el-icon,.generate b { color:var(--el-color-primary) }
.fields { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:14px 18px }
.fields .el-form-item { margin:0; min-width:0 }
.fields :deep(.el-form-item__label) { font-weight:550; margin-bottom:6px; color:#4e5969 }
.fields .el-input-number { width:100% }
.generate { grid-column:1/-1; padding-top:14px; border-top:1px solid #edf0f5 }
.generate span,small,.metadata,.blank { color:#637083; font-size:13px }
.sheet .el-alert,.decision { margin-top:14px }
.papers { display:grid; gap:14px }
.papers.pair { grid-template-columns:repeat(2,minmax(0,1fr)) }
article { min-width:0; overflow-wrap:anywhere; line-height:1.65 }
.pair article+article { border-left:1px solid #edf0f5; padding-left:14px }
p { white-space:pre-wrap; margin:6px 0 }
.question { border-top:1px solid #edf0f5; padding:14px 0 }
dl { display:grid; grid-template-columns:auto 1fr; gap:6px 14px; font-size:13px; margin:0; padding-block:12px; border-top:1px solid #edf0f5 }
dt { color:#637083 }
dd { margin:0; white-space:pre-wrap }
.history { background:none; border:none; cursor:pointer; padding:14px 0; border-top:1px solid #edf0f5; width:100%; color:#17675e; font:inherit; text-align:left; overflow-wrap:anywhere }
.history small { margin-left:auto }
.history:hover { background:#f5faf9 }
.blank { display:flex; align-items:center; justify-content:center; gap:8px; padding:18px; background:#f7f9fa; border-radius:9px }
.switcher { display:none; margin:12px 0 }
.switcher.show { display:block }
.preview:focus-visible { outline-offset:-2px }
@media(max-height:780px) {
  .preview { padding-block:14px }
  .preview header { margin-bottom:10px }
  .question { padding-block:10px }
  .decision { margin-top:8px }
}
@container(max-width:720px) {
  .papers.pair { grid-template-columns:1fr }
  .pair article+article { border:0; padding:0 }
  .other { display:none }
  .switcher { display:block }
  .sheet { padding:14px }
  .fields { gap:12px 8px }
  .fields .el-form-item:nth-child(-n+3) { grid-column:1/-1 }
}
@container(max-width:390px) {
  .fields { grid-template-columns:1fr }
  .fields .el-form-item:nth-child(n+4) { display:grid; grid-template-columns:1fr 55%; align-items:center }
  .fields :deep(.el-form-item__label) { margin:0 }
}
</style>

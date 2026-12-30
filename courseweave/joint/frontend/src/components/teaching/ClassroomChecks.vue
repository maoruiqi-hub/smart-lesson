<script setup lang="ts">
import SegmentedControl from '../shared/SegmentedControl.vue'
import ContextNote from '../shared/ContextNote.vue'
import InfoPanel from '../shared/InfoPanel.vue'
import {computed,onMounted,ref,watch} from 'vue'
import {ElMessage,ElMessageBox} from 'element-plus'
import {Refresh,Plus} from '@element-plus/icons-vue'
import {get,post,studio,type Row} from '../../api/teaching'
import {invalidateClassEvidence} from './classEvidence'
import {getTasks,type LearningTask} from '../../api/tasks'

import {repeatedTrace,timing,paths,describe,focus,confidenceGroups,contrast,followUp,inputKey,seenInputs,stepDiagnostics,type CheckSummary,type Learner} from './checkEvidence'
type Type=keyof typeof templates
interface Exercise {question:string;expected:number;alternative:number;mistake:string;hint:string;reasoning:string}
interface Draft {classId:number;lessonKey:string;revision:number;taskId?:number;type:Type;first:number[];retest:number[]}
interface Preview {nodeId:number;stamp:string;draft:Draft;node:string;title:string;sourceTask:string;first:Exercise;retest:Exercise;distinguishable:boolean}
interface Count {submitted:number;correct:number;unsure:number}
interface Report {plannedStart?:string;sourceCheck?:string;learners:Learner[];preview:Preview;opened:string;closed?:string;enrolled:number;first:Count;support:Count;retest:Count;recovered:number;missedAgain:number;alternativeAnswers:number;examples:number;unanswered:number;feedback?:string}
const props=defineProps<{room:number;rows:Row[];initialLesson?:string;initialReport?:string}>()
const emit=defineEmits<{reteach:[report:CheckSummary]}>()
const api=studio+'/checks'
const templates={
 PAIR:{title:'复合键匹配',first:'1111, -2111, -1111, -1111',retest:'2120, -1120, -2120, -2120, 1112, -1112',label:'订单与退款'},
 LIST:{title:'列表操作',first:'4, 7, 0',retest:'6, 3, 8, 0',label:'追加与弹出'},
 DICT:{title:'字典计数',first:'4, 7, 4, 4, 4',retest:'3, 2, 5, 3',label:'键的顺序'},
 JOIN:{title:'左连接行数',first:'1, 0, 2',retest:'0, 3, 0, 1',label:'右表匹配次数'},
 SUM:{title:'循环累加',first:'3, -2, 5',retest:'4, -1, 5',label:'循环输入'},
 POSITIVE:{title:'正数计数',first:'2, 0, -1, 3',retest:'0, -2, 1, 4, 2',label:'循环输入'},
 UNIQUE:{title:'集合去重',first:'1, 2, 1',retest:'4, 1, 4, 3',label:'列表元素'}
}
const templateOptions = (Object.keys(templates) as Type[]).map(id => ({ id, label:templates[id].title }))
const reports=ref<Report[]>([]),tasks=ref<LearningTask[]>([]),busy=ref(false),failed=ref(false)
const editing=ref(false),key=ref(''),taskId=ref<number>(),type=ref<Type>()
const first=ref(''),retest=ref(''),preview=ref<Preview>()
const lessons=computed(()=>props.rows.filter(r=>r.lesson.nodeId))
const selectedReport=ref(props.initialReport)
watch(()=>props.initialReport,v=>{selectedReport.value=v})
const filterNode=ref<number>(),state=ref('全部'),page=ref(1)
const expanded=ref<string[]>([])
function sourceOf(r:Report){return r.sourceCheck?reports.value.find(x=>x.preview.stamp===r.sourceCheck):undefined}
const topics=computed(()=>[...new Map(reports.value.map(r=>[r.preview.nodeId,r.preview.node])).entries()])
const filtered=computed(()=>reports.value.filter(r=>selectedReport.value?r.preview.stamp===selectedReport.value:
  (!filterNode.value||r.preview.nodeId===filterNode.value)&&(state.value==='全部'||!!r.closed===(state.value==='已结束'))))
watch([filterNode,state,selectedReport],()=>page.value=1)
watch(()=>filtered.value.length,n=>page.value=Math.max(1,Math.min(page.value,Math.ceil(n/5))))
const visibleReports=computed(()=>filtered.value.slice((page.value-1)*5,page.value*5))
function toggle(stamp:string){
  expanded.value=expanded.value.includes(stamp)?expanded.value.filter(s=>s!==stamp):[...expanded.value,stamp]
}
const ongoing=computed(()=>reports.value.filter(r=>!r.closed&&r.preview.nodeId===lesson.value?.nodeId&&r.preview.draft.type===type.value))
const comparisons=computed(()=>new Map(visibleReports.value.map(r=>[r.preview.stamp,followUp(r,reports.value)])))
const lesson=computed(()=>lessons.value.find(r=>r.key===key.value)?.lesson)
const sources=computed(()=>tasks.value.filter(t=>{
  try{return t.classId===props.room && t.status!=='DRAFT' && JSON.parse(t.knowledgeNodeIdsJson).includes(lesson.value?.nodeId)}
  catch{return false}
}))
const stages={first:'首次作答',support:'提示后作答',retest:'独立复测'} as const
const variants:Record<Type,string[][]>={
  PAIR:[['1123, -2123, -1123, -1123','2144, -1144, -2144, -2144, -2144']],
  LIST:[['8, 6, 0','2, 9, 7, 0']],
  DICT:[['2, 8, 2, 2, 2','4, 5, 6, 4']],
  JOIN:[['0, 2, 1, 0','3, 0, 2, 0'],['2, 0, 3','0, 1, 0, 4, 1']],
  SUM:[['5, -2, 3, 1','-2, 4, 1'],['2, 4, -3','1, -3, 4, 3']],
  UNIQUE:[['3, 2, 3, 4','5, 1, 5, 1'],['2, 3, 2','1, 4, 1, 3, 2']],
  POSITIVE:[['0, 4, -3','2, -1, 0, 1'],['3, -1, 0, 2, 1','-1, 0, 2']]
}
const used=computed(()=>seenInputs(reports.value,type.value??''))
const repeated=computed(()=>used.value.has(inputKey(numbers(retest.value))))
const review=computed(()=>used.value.has(inputKey(numbers(first.value))))
function resetNumbers(){
  const preset=type.value && templates[type.value]
  const options=preset && type.value?[[preset.first,preset.retest],...variants[type.value]]:[]
  const pair=options.find(pair=>pair.every(v=>!used.value.has(inputKey(numbers(v)))))
  first.value=pair?.[0]??''
  retest.value=pair?.[1]??''
}
function resetExercise(){
  taskId.value=undefined
  preview.value=undefined
  const title=lesson.value?.title??''
  const source=reports.value.find(r=>r.preview.stamp===lesson.value?.sourceCheck&&r.preview.nodeId===lesson.value?.nodeId)
  if(source){type.value=source.preview.draft.type;resetNumbers();return}
  const prior=reports.value.find(r=>r.preview.nodeId===lesson.value?.nodeId && r.retest.submitted)?.preview.draft.type
  if((title.startsWith('补讲 · ') || lesson.value?.note?.startsWith('依据 · ')) && prior){type.value=prior;resetNumbers();return}
  type.value=/复合键|多键/.test(title)?'PAIR':/列表操作|栈操作/.test(title)?'LIST':/字典计数|词频/.test(title)?'DICT':/左连接|表合并|连接键|left join/i.test(title)?'JOIN'
    :/正数计数|统计正数/.test(title)?'POSITIVE':/求和|累加/.test(title)?'SUM':/去重/.test(title)?'UNIQUE':undefined
  resetNumbers()
}
function start(){
  const selected=lessons.value.find(r=>r.key===props.initialLesson)
  key.value=selected?.key||lessons.value.find(r=>new Date(r.lesson.end).getTime()>Date.now())?.key||''
  resetExercise()
  editing.value=true
}
// Only open an editor for a lesson actually loaded in this class. No exercise is published here.
const ready=ref(false)
watch([()=>props.initialLesson,lessons,ready],([id,list,loaded])=>{
  if(!loaded || editing.value)return
  if(id && list.some(r=>r.key===id)) start()
},{immediate:true})
watch(key,resetExercise)
watch(type,resetNumbers)
watch([key,type,first,retest,taskId],()=>{preview.value=undefined},{flush:'sync'})
async function load(){
  busy.value=true
  invalidateClassEvidence(props.room)
  try{
    reports.value=(await get<Report[]>(api+'?classId='+props.room)).sort((a,b)=>b.opened.localeCompare(a.opened))
    failed.value=false;ready.value=true
  }catch{failed.value=true}finally{busy.value=false}
}
onMounted(()=>{
  void load()
  void getTasks({classId:props.room,page:1,pageSize:500}).then(r=>{tasks.value=r.data.records}).catch(()=>{})
})
function numbers(text:string){
  const fields=text.trim().split(/[,，]/).map(s=>s.trim())
  return fields.every(v=>/^-?\d{1,4}$/.test(v))?fields.map(Number):[]
}
async function verify(){
  const a=numbers(first.value),b=numbers(retest.value)
  if(!type.value)return ElMessage.warning('请选择适合本课的验题类型')
  if(!lesson.value || [a,b].some(v=>v.length<2||v.length>8))return ElMessage.warning('请选择课次，每组填入 2 至 8 个用逗号分隔的整数')
  busy.value=true
  try{
    preview.value=await post<Preview>(api+'/preview',{classId:props.room,lessonKey:key.value,revision:lesson.value.revision,
      type:type.value,first:a,retest:b,taskId:taskId.value})
  }finally{busy.value=false}
}
async function publish(){
  if(!preview.value?.distinguishable || busy.value || repeated.value)return
  busy.value=true
  try{
    const {stamp,draft}=preview.value
    const id=await post<string>(api,{stamp,draft})
    await load()
    const saved=reports.value.find(r=>r.preview.stamp===id)
    if(failed.value||!saved)return ElMessage.warning('已收到回执，请刷新核对练习状态')
    if(saved.closed)return ElMessage.warning('这组练习已结束，请更换数据后重新验题')
    selectedReport.value=undefined;state.value="全部";filterNode.value=undefined;page.value=1
    editing.value=false
    ElMessage.success('课堂练习已开放，学生可从本班任务中心进入')
  }finally{busy.value=false}
}
async function reply(r:Report){
  const result=await ElMessageBox.prompt('完成复测后可看讲评。提前结束时，已参与的学生也可查看。','课堂讲评',{
    inputType:'textarea',inputValue:r.feedback||'',inputPlaceholder:'说明下一步怎么核对，或安排补讲的时间和内容',
    inputValidator:s=>!!s?.trim()&&s.length<=300 || '请填写 1 至 300 字',confirmButtonText:'发布讲评',cancelButtonText:'取消'
  }).catch(()=>null)
  if(!result)return
  busy.value=true
  try{
    await post(api+'/'+r.preview.stamp+'/feedback',{classId:props.room,text:result.value})
    ElMessage.success('讲评已保存')
    await load()
  }finally{busy.value=false}
}
async function close(r:Report){
  if(!await ElMessageBox.confirm('结束后不能再提交。已参与者可只读查看首题解析和讲评，未复测者不显示复测答案。','结束这次课堂练习？').then(()=>true,()=>false))return
  busy.value=true
  try{await post(api+'/'+r.preview.stamp+'/close?classId='+props.room,{});await load()}finally{busy.value=false}
}
</script>
<template>
  <section class="checks">
    <header>
      <div><h2>课堂反馈</h2><p>先独立作答，答错、没把握或请求示例时可获提示，再换数据复测。结果不计入成绩。</p></div>
      <div class="tools"><el-button :icon="Refresh" :disabled="busy" @click="load">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="start" :disabled="!lessons.length || busy || failed">发起练习</el-button></div>
    </header>
    <el-alert v-if="failed" title="未能获取最新反馈，请刷新" type="warning" :closable="false"/>
    <el-empty v-if="!reports.length && !busy && !failed" :image-size="84" :description="lessons.length?'暂无练习。发起前可先用反例检查题目。':'请先在教学日程安排带有知识点的课次'"/>
    <ContextNote v-if="selectedReport && ready">
      {{visibleReports.length?'当前仅显示所选练习':'未找到所选练习'}} <el-button link type="primary" @click="selectedReport=undefined">查看全部练习</el-button>
    </ContextNote>
    <div class="tools" v-if="reports.length&&!selectedReport">
      <el-select clearable v-model="filterNode" aria-label="按知识点筛选练习" placeholder="全部知识点" style="width:min(220px,100%)">
        <el-option v-for="[id,label] in topics" :key="id" :label="label" :value="id"/>
      </el-select>
      <el-radio-group v-model="state" aria-label="练习状态"><el-radio-button v-for="v in ['全部','作答中','已结束']" :key="v" :value="v">{{v}}</el-radio-button></el-radio-group>
      <small>{{filtered.length}} 次练习</small>
      <el-pagination v-if="filtered.length>5" small layout="prev,pager,next" :pager-count="5" :page-size="5" :total="filtered.length" v-model:current-page="page"/>
    </div>
    <article v-for="r in visibleReports" :key="r.preview.stamp">
      <header>
        <div><small>{{r.opened.slice(0,16).replace('T',' ')}} · {{r.closed?'已结束':'作答中'}} · {{r.preview.node}}</small>
          <h3>{{r.preview.title}} · {{templates[r.preview.draft.type].title}}</h3>
          <p v-if="r.preview.sourceTask">关联任务　{{r.preview.sourceTask}} · #{{r.preview.draft.taskId}}</p>
        </div>
        <div class="tools">
          <el-button v-if="r.closed&&!selectedReport" @click="toggle(r.preview.stamp)" :aria-expanded="expanded.includes(r.preview.stamp)">{{expanded.includes(r.preview.stamp)?'收起记录':'查看记录'}}</el-button>
          <el-button v-if="r.retest.submitted" :disabled="busy||failed" @click="emit('reteach',r)">按本次复测补讲</el-button>
          <el-button type="primary" plain :disabled="busy" @click="reply(r)">{{r.feedback?'修改讲评':'发布讲评'}}</el-button>
          <el-button v-if="!r.closed" :disabled="busy" @click="close(r)">结束练习</el-button>
        </div>
      </header>
      <template v-if="!r.closed||selectedReport||expanded.includes(r.preview.stamp)">
      <p v-if="timing(r)">{{timing(r)}}</p>
      <div class="stages">
        <section v-for="(label,k) in stages" :key="k">
          <div class="row"><b>{{label}}</b><small>{{r[k].submitted}} 人作答</small></div>
          <div class="metric"><strong>{{r[k].submitted?r[k].correct:'—'}}</strong> 人答对　{{r[k].unsure}} 人没把握</div>
          <el-progress :percentage="r[k].submitted?100*r[k].correct/r[k].submitted:0" :show-text="false" :color="r[k].submitted?'#117c70':'#e7eeec'"/>
        </section>
      </div>
      <small v-if="r.learners.some(l=>[l.first,l.support,l.retest].some(m=>m&&!m.steps&&!m.outputRows))">含旧版仅数值记录，答对人数包含这些作答，不能据此验证过程。</small>
      <p>在班 {{r.enrolled}} 人　·　未回应 {{r.unanswered}} 人　·　想再看例子 {{r.examples}} 人</p>
      <InfoPanel v-for="group in confidenceGroups(r.learners)" :key="group.label">
        <template #title>{{group.label}} · {{group.people.length}} 人</template>
        {{group.people.map(l=>l.name+' #'+l.studentId).join('、')}}
      </InfoPanel>
      <p v-for="line in contrast(r.learners,r.preview.draft.type)" :key="line"><b>{{line}}</b></p>
      <div v-if="r.first.submitted" class="review-ref">
        <p><b>讲评参考</b>　{{focus(r)}}</p>
        <template v-for="diag in [stepDiagnostics(r)]" :key="r.preview.stamp+'-diag'">
          <ul v-if="diag.lines.length" class="diag-list" :aria-label="diag.stage+'首偏步诊断'">
            <li v-for="line in diag.lines" :key="line">{{diag.stage}}首偏步 · {{line}}</li>
          </ul>
        </template>
      </div>
      <template v-for="c in [comparisons.get(r.preview.stamp)]" :key="r.preview.stamp">
        <InfoPanel v-if="c" :default-open="!!selectedReport || !!r.sourceCheck">
          <template #title>上次复测 → 本次首答 · 同一批 {{c.count}} 人</template>
          <p>{{c.baseline}}。上次复测错误 {{c.missed}} 人，其中本次首答正确 {{c.improved}} 人。</p>
          <p v-if="c.improvedNames">上次错、本次首答对 · {{c.improvedNames}}</p>
          <p v-if="c.still">两次均错 · {{c.still}}</p>
          <p v-if="c.slipped">由对转错 · {{c.slipped}}</p>
          <p v-for="line in repeatedTrace(sourceOf(r) ?? undefined,r)" :key="line">{{line}}</p>
          <p v-if="c.late">有 {{c.late}} 人在本次开放后才完成旧复测，该次记录未纳入对照。</p>
          <p v-if="sourceOf(r)">关联补讲前练习：{{sourceOf(r)!.preview.title}}（上次复测 {{sourceOf(r)!.retest.correct}} / {{sourceOf(r)!.retest.submitted}} 人答对） <el-button link type="primary" @click="selectedReport=sourceOf(r)!.preview.stamp">查看补讲前练习</el-button></p>
          <small>仅比较本次开放前完成上次复测、且本次已首答的学生。题目难度可能不同，不能据此认定补讲效果。</small>
        </InfoPanel>
        <InfoPanel v-else-if="sourceOf(r)" :default-open="!!selectedReport || !!r.sourceCheck">
          <template #title>补讲前练习关联 · {{sourceOf(r)!.preview.title}}</template>
          <p>补讲前复测答对 {{sourceOf(r)!.retest.correct}} / {{sourceOf(r)!.retest.submitted}} 人。待学生完成本次首答后自动生成同人换题对照。 <el-button link type="primary" @click="selectedReport=sourceOf(r)!.preview.stamp">查看补讲前练习</el-button></p>
        </InfoPanel>
      </template>
      <small>首答 → 提示后 → 独立复测 · 仅反映本次表现</small>
      <InfoPanel v-for="[path,people] in paths(r.learners)" :key="path">
        <template #title>{{path}}　{{people.length}} 人</template>
        <section v-for="l in people" :key="l.studentId" class="learner">
          <b>{{l.name}} #{{l.studentId}}</b>
          <div v-for="(label,k) in stages" :key="k">{{label}}　{{describe(l[k])}}</div>
        </section>
      </InfoPanel>
      <p v-if="r.feedback" class="reply"><b>课堂讲评</b>　{{r.feedback}}</p>
      <p v-if="r.retest.submitted<5" class="note">独立复测样本不足 5 人，仅展示实际作答人数。</p>
      <InfoPanel><template #title>题目与反例</template>
        <p v-for="(q,i) in [r.preview.first,r.preview.retest]" :key="q.question">{{q.question}}<br>{{q.reasoning}} 常见误答 {{q.alternative}}，{{q.mistake}}<span v-if="r.preview.draft.type==='JOIN'">忽略重复匹配得 {{(i?r.preview.draft.retest:r.preview.draft.first).length}} 行。</span></p>
      </InfoPanel>
    </template>
    </article>
    <el-dialog v-model="editing" append-to-body title="发起课堂练习" class="editor-dialog" width="min(800px,95vw)" :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
      <div class="builder">
        <el-form class="editor-grid" label-position="top" :disabled="busy">
          <el-form-item label="本班课次"><el-select v-model="key" aria-label="本班课次">
            <el-option v-for="r in lessons" :key="r.key" :value="r.key" :label="r.lesson.start.slice(5,10)+' · '+r.lesson.title"/>
          </el-select></el-form-item>
          <el-form-item label="来源任务（可选）"><el-select v-model="taskId" clearable filterable aria-label="来源任务" placeholder="关联本班同知识点任务" no-data-text="没有同知识点的正式任务">
            <el-option v-for="t in sources" :key="t.id" :value="t.id" :label="t.taskTitle+' · #'+t.id"/>
          </el-select></el-form-item>
          <el-form-item class="editor-wide" label="反例验题类型"><SegmentedControl v-model="type" :disabled="busy" variant="inline" label="反例验题类型" :options="templateOptions" /></el-form-item>
          <template v-if="type">
          <el-form-item :label="'首题 · '+templates[type].label"><el-input v-model="first" maxlength="60" aria-label="首题数据"/></el-form-item>
          <el-form-item :label="'独立复测 · '+templates[type].label"><el-input v-model="retest" maxlength="60" aria-label="复测数据"/></el-form-item>
          </template>
        </el-form>
        <ContextNote v-if="lesson?.sourceCheck && new Date(lesson.start).getTime()>Date.now()">补讲尚未到计划时间。现在开放的首答不能当作补讲后的验证。</ContextNote>
        <ContextNote v-if="ongoing.length">该点还有 {{ongoing.length}} 次同类练习开放中。建议先结束上一轮。新题开放后的旧复测不参与本轮对照。</ContextNote>
        <p v-if="type==='PAIR'">首位 1 表示甲店、2 表示乙店，后三位是订单号。1111 表示甲店 111 下单，-2111 表示乙店 111 退款。请加入跨店同号和同一订单多笔退款。</p>
        <p v-if="type==='LIST'">正数追加到末尾，0 弹出末项。让末项区别于列表长度和从头删除后的末项。</p>
        <p v-if="type==='DICT'">穿插重复键，让最后一个键的次数区别于连续次数和字典键数。</p>
        <p v-if="type==='SUM'">每题至少三个数，包含正负数。让总和区别于末项、末两项之和及所有数的乘积。</p>
        <p v-if="type==='UNIQUE'">两题都需要不相邻的重复值，例如 1, 2, 1。</p>
        <p v-if="type==='POSITIVE'">每题都要有零、负数和大于 1 的正数，区分计数和求和。</p>
        <el-alert v-if="repeated" type="warning" :closable="false" title="本班已用过这组复测数据，学生可能看过解析。请换一组复测数据。"/>
        <el-alert v-if="review" type="warning" :closable="false" title="首题已用过，可用于回顾，本轮不做跨次首答对照。"/>
        <ContextNote v-if="type&&!first&&!retest">预设数据已用完，请自拟两组新数据。</ContextNote>
        <ContextNote v-if="lesson && new Date(lesson.end).getTime()<=Date.now()">所选课次已结束，开放后学生仍可立即作答。</ContextNote>
        <ContextNote v-if="!type">请选择适合本课的验题类型。验题后仍需手动开放练习。</ContextNote>
        <ContextNote v-else-if="!preview">每组填入 2 至 8 个整数，以逗号分隔。验题后可核对正确答案和常见误答。</ContextNote>
        <template v-else>
          <el-alert :closable="false" show-icon :type="preview.distinguishable?'success':'warning'"
            :title="preview.distinguishable?'两题通过预设错解检查，且复测答案已变化。':'两组数据仅调序、两题答案相同或无法区分预设错解。请更换数据。'"/>
          <div class="examples">
            <div v-for="(q,i) in [preview.first,preview.retest]" :key="i">
              <small>{{i?'独立复测':'首次作答'}} · {{preview.node}}</small>
              <h3>{{q.question}}</h3>
              <b>正确 {{q.expected}}</b>　<span>常见误答 {{q.alternative}}</span>
              <p>{{q.reasoning}}</p>
              <p v-if="preview.draft.type==='POSITIVE'">每题均需大于 1 的正数、负数和零，才能检验边界。</p>
              <p v-if="preview.draft.type==='JOIN'">漏留未匹配行得 {{q.alternative}} 行，忽略重复匹配得 {{(i?preview.draft.retest:preview.draft.first).length}} 行。请同时包含 0 和大于 1 的次数。</p>
            </div>
          </div>
          <dl class="guidance">
            <dt>常见误解</dt><dd>{{preview.first.mistake}}</dd>
            <dt>首次答错提示</dt><dd>{{preview.first.hint}}</dd>
          </dl>
        </template>
      </div>
      <template #footer>
        <el-button :disabled="busy" @click="editing=false">取消</el-button>
        <el-button v-if="!preview" type="primary" :disabled="!type||repeated" :loading="busy" @click="verify">反例验题</el-button>
        <el-button v-else type="primary" :loading="busy" :disabled="repeated || !preview.distinguishable || reports.some(r=>r.preview.stamp===preview?.stamp)" @click="publish">
          {{reports.some(r=>r.preview.stamp===preview?.stamp)?'该练习已发起':'向本班开放练习'}}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>
<style scoped>
.learner{padding:8px 0;border-bottom:1px solid #dfe9e8}
.guidance { display:grid; grid-template-columns:max-content minmax(0,1fr); gap:6px 14px; margin:0; line-height:1.6; font-size:13px }
.guidance dt { color:#637388 }
.guidance dd { margin:0; overflow-wrap:anywhere }
.checks{background:white;border:1px solid #dce6e5;border-radius:10px;padding:20px 22px}
header,.row,.tools{display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}
.tools .el-button{margin:0}
h2,h3,p{margin:0}h2{font-size:18px}h3{font-size:16px;line-height:1.6;margin:4px 0 8px;color:#193c40}
small,p,.metric{color:#516970;font-size:14px;line-height:1.7}small{font-size:13px}p{margin:4px 0}
.reply{background:#eff8f5;padding:12px 14px;border-radius:7px;color:#184c46;white-space:pre-line;overflow-wrap:anywhere}.note{font-size:13px;color:#81592a}
.review-ref{background:#f4f9f8;border:1px solid #d9eae6;border-radius:8px;padding:10px 14px;margin:8px 0}
.review-ref b{color:#096d62}
.diag-list{margin:6px 0 0;padding-left:18px;color:#2c4d52;font-size:13px;line-height:1.65}
article{border-top:1px solid #dce6e5;margin-top:16px;padding:18px 0 0}
.stages,.examples{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:16px;margin:14px 0}
.stages section,.examples>div{padding:15px;background:#f4f8f8;border-radius:8px}
.metric{margin:10px 0}.metric strong{font-size:22px;color:#123b36}
.examples b{color:#007569;cursor:pointer}.examples span{color:#985620}
.builder .editor-grid{margin-bottom:var(--editor-gap)}
.examples{grid-template-columns:repeat(2,minmax(0,1fr))}
@media(max-width:900px){.stages{grid-template-columns:1fr}.guidance { display:grid; grid-template-columns:max-content minmax(0,1fr); gap:6px 14px; margin:0; line-height:1.6; font-size:13px }
.guidance dt { color:#637388 }
.guidance dd { margin:0; overflow-wrap:anywhere }
.checks{padding:14px}}
@media(max-width:620px){.examples{grid-template-columns:1fr}}
</style>

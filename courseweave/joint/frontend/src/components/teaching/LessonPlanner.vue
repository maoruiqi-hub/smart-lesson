<script setup lang="ts">
import SegmentedControl from '../shared/SegmentedControl.vue'
import InfoPanel from '../shared/InfoPanel.vue'
import {computed, onBeforeUnmount, ref, watch} from 'vue'
import {Document,Right,Clock,Calendar,Warning,Select} from '@element-plus/icons-vue'
import {ElMessage} from 'element-plus'
import {get,post,studio,type Lesson,type Row} from '../../api/teaching'
import type {CourseResource} from '../../api/resources'

interface Edition {
  from:string; to:string; notice:string
  unchanged:number; moved:number; changed:number; ambiguous:number; missing:number; added:number
  details:{status:string;from:string;to:string;original:string;replacement:string}[]
}
interface Plan {
  steps:{key:string;before:Lesson;after:Lesson;resource:string}[]
  edition?:Edition
  conflicts:string[]; warnings:string[]
  tasks:{id:number;title:string;deadline:string;early:boolean;usesFile:boolean}[]
}
interface Receipt {time:string;plan:Plan}
const props=defineProps<{room:number;rows:Row[];resources:CourseResource[]}>()
const emit=defineEmits<{saved:[rows:Row[]]}>()
const endpoint=studio+'/changes'
const visible=ref(false),busy=ref(false),failed=ref(false)
const mode=ref('调课'),days=ref(1),direction=ref(1),selected=ref<string[]>([])
const source=ref<number>(),target=ref<number>()
const history=ref<Receipt[]>([]),preview=ref<{plan:Plan;stamp:string}>()
const plan=computed(()=>preview.value?.plan)
const edition=computed(()=>plan.value?.edition)
const changeSummary=computed(()=>{
  const e=edition.value
  if(!e)return ''
  if(!e.details.length&&!e.unchanged)return '需要人工核对'
  return [[e.changed,'处疑似改写'],[e.moved,'处移位'],[e.ambiguous,'处待核对'],[e.missing,'处未定位'],[e.added,'处未配对'],[e.unchanged,'处未变']]
    .filter(([n])=>n).map(([n,label])=>n+' '+label).join('　')
})
function splitDiff(text:string,other:string){
  if(!text||!other||text===other)return [text,'','']
  const a=Array.from(text),b=Array.from(other)
  let start=0,end=0
  const max=Math.min(a.length,b.length)
  while(start<max && a[start]===b[start])start++
  while(end<max-start && a[a.length-end-1]===b[b.length-end-1])end++
  return [a.slice(0,start).join(''),a.slice(start,a.length-end).join(''),a.slice(a.length-end).join('')]
}
const future=computed(()=>props.rows.filter(r=>Date.parse(r.lesson.start)>Date.now()))
const sources=computed(()=>props.resources.filter(m=>future.value.some(r=>r.lesson.resourceId===m.id)))
const targets=computed(()=>props.resources.filter(m=>m.id!==source.value))
const replacing=computed(()=>mode.value==='资料换版')
const options=computed(()=>future.value.filter(r=>!replacing.value || (source.value && r.lesson.resourceId===source.value)))
const input=computed(()=>({
  classId:props.room,
  rows:options.value.filter(r=>selected.value.includes(r.key)).map(r=>({key:r.key,revision:r.lesson.revision})),
  days:replacing.value?0:days.value*direction.value,
  replacementId:replacing.value?target.value:null
}))
const valid=computed(()=>input.value.rows.length>0 && (replacing.value?!!target.value:!!days.value))
const time=(value:string)=>value.replace('T',' ').slice(0,16)
let epoch=0
onBeforeUnmount(()=>{epoch++})
watch(input,()=>{preview.value=undefined},{flush:'sync'})
watch(source,()=>{target.value=undefined;selected.value=[]})
watch(mode,()=>{
  selected.value=[];preview.value=undefined
  if(mode.value==='调整记录')void readHistory()
})
function open(){
  mode.value='调课';days.value=1;direction.value=1;selected.value=[]
  source.value=sources.value[0]?.id;target.value=undefined
  visible.value=true
}
async function readHistory(){
  const id=++epoch
  failed.value=false;busy.value=true
  try{
    const list=await get<Receipt[]>(endpoint+'?classId='+props.room)
    if(epoch===id)history.value=list
  }catch{failed.value=true}finally{busy.value=false}
}
async function refresh(){
  const id=epoch
  const rows=await get<Row[]>(studio+'/lessons?classId='+props.room)
  if(id===epoch)emit('saved',rows)
}
async function run(){
  if(!valid.value||busy.value)return
  const id=++epoch, change=input.value, ticket=preview.value
  busy.value=true
  try{
    if(!ticket){
      const result=await post<{plan:Plan;stamp:string}>(endpoint+'/preview',change)
      if(epoch===id && change===input.value)preview.value=result
      return
    }
    await post(endpoint+'/confirm',{change,stamp:ticket.stamp})
    if(id!==epoch)return
    visible.value=false
    ElMessage.success('已更新 '+ticket.plan.steps.length+' 个课次')
    await refresh().catch(()=>ElMessage.warning('调整已保存，请刷新查看最新日程'))
  }catch{
    preview.value=undefined
    await refresh().catch(()=>{})
  }finally{busy.value=false}
}
</script>

<template>
  <el-button @click="open">调课与换版</el-button>
  <el-dialog v-model="visible" append-to-body title="调课与换版" class="editor-dialog lesson-editor" width="min(824px,95vw)"
    :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy" destroy-on-close>
    <div class="planner">
      <SegmentedControl v-model="mode" label="调整类型" variant="panel" :disabled="busy" :options="[
        {id:'调课',label:'调课',icon:Calendar}, {id:'资料换版',label:'资料换版',icon:Document}, {id:'调整记录',label:'调整记录',icon:Clock}
      ]" />
      <section v-if="mode==='调整记录'" v-loading="busy">
        <el-button v-if="failed" @click="readHistory">重新读取记录</el-button>
        <p v-else-if="!history.length">本班暂无调整记录</p>
        <article v-for="entry in history" :key="entry.time">
          <strong>{{time(entry.time)}} · {{entry.plan.edition?'资料换版':'调课'}}</strong>
          <p v-if="entry.plan.edition">{{entry.plan.edition.from}} → {{entry.plan.edition.to}}</p>
          <p v-for="s in entry.plan.steps" :key="s.key">{{s.before.title}}　{{time(s.before.start)}} <span v-if="!entry.plan.edition">→ {{time(s.after.start)}}</span></p>
        </article>
      </section>
      <section v-else-if="!plan">
        <div v-if="replacing" class="pair">
          <label>当前资料<el-select v-model="source" filterable placeholder="选择课次已用资料" :disabled="busy">
            <el-option v-for="m in sources" :key="m.id" :value="m.id" :label="m.resourceTitle"/>
          </el-select></label>
          <label>替换为<el-select v-model="target" filterable placeholder="选择本班新版资料" :disabled="busy">
            <el-option v-for="m in targets" :key="m.id" :value="m.id" :label="m.resourceTitle"/>
          </el-select></label>
        </div>
        <div v-else class="shift">
          <el-select v-model="direction" aria-label="调课方向" style="width:98px" :disabled="busy">
            <el-option label="顺延" :value="1"/><el-option label="提前" :value="-1"/>
          </el-select>
          <el-input-number v-model="days" :min="1" :max="366" :precision="0" aria-label="调整天数" :disabled="busy"/>天
          <small>上课时段保持不变</small>
        </div>
        <p v-if="replacing">只更换所选课次的引用，原文件保留。<router-link to="/teacher/resources?action=upload">上传新版资料</router-link></p>
        <h3>选择课次 · 已选 {{selected.length}} 节</h3>
        <el-checkbox-group v-model="selected" :disabled="busy" :max="100">
          <el-checkbox v-for="r in options" :key="r.key" :value="r.key">
            <span>{{ time(r.lesson.start) }} – {{r.lesson.end.slice(11,16)}}</span>{{r.lesson.title}}
          </el-checkbox>
        </el-checkbox-group>
        <p v-if="!options.length">{{replacing?'暂无引用该资料的未来课次':'本班暂无可调整的未来课次'}}</p>
      </section>
      <section v-else>
        <el-alert v-for="msg in plan.conflicts" :key="msg" type="error" :title="msg" :closable="false"/>
        <el-alert v-for="msg in plan.warnings" :key="msg" type="warning" :title="msg" :closable="false"/>
        <header class="impact">
          <h3>{{edition?'资料变更':'时间变更'}}<span>{{plan.steps.length}} 节课</span></h3>
          <p v-if="edition">{{changeSummary}}</p>
        </header>
        <div v-for="s in plan.steps" :key="s.key" class="schedule">
          <strong>{{s.before.title}}</strong>
          <span>{{time(s.before.start)}}<b v-if="!edition"> → {{time(s.after.start)}}</b></span>
        </div>
        <template v-if="edition">
          <div class="versions">
            <div><small>当前资料</small><strong>{{edition.from}}</strong></div>
            <el-icon><Right/></el-icon>
            <div><small>替换为</small><strong>{{edition.to}}</strong></div>
          </div>
          <article class="diff" v-for="(line,i) in edition.details" :key="i">
            <div class="diff-head">
              <strong>{{line.from||line.to}}<template v-if="line.to&&line.from&&line.to!==line.from"> → {{line.to}}</template></strong>
              <span>{{line.status}}</span>
            </div>
            <div class="pair">
              <div v-for="(text,index) in [line.original,line.replacement]" :key="index">
                <small>{{index?'新版':'原版'}}</small>
                <template v-if="text">
                  <span v-for="(part,k) in splitDiff(text,index?line.original:line.replacement)" :key="k" :class="{marked:k===1}">{{part}}</span>
                </template>
                <template v-else>{{line.status==='位置变动'?'正文一致，仅位置变化':'没有可对照的节选'}}</template>
              </div>
            </div>
          </article>
          <InfoPanel v-if="edition.notice && edition.notice.startsWith('各页') && !edition.notice.includes('12 项')">
            <template #title>各页开头的统一变化</template>
            <p>{{edition.notice}}</p>
          </InfoPanel>
          <el-alert v-else-if="edition.notice" :title="edition.notice" type="warning" :closable="false"/>
        </template>
        <h3 v-if="plan.tasks.length">关联任务 · {{plan.tasks.length}} 项</h3>
        <p v-for="t in plan.tasks" :key="t.id">{{t.title}}　{{t.deadline?time(t.deadline)+' 截止':'无截止时间'}} <b v-if="t.early" class="warn">早于下课时间</b> {{t.usesFile&&edition?'· 仍使用原资料':''}}</p>
        <p class="scope-note"><el-icon><Warning v-if="plan.conflicts.length"/><Select v-else/></el-icon>
          {{plan.tasks.length?'任务和截止时间保持原样。':'没有关联任务。'}}{{edition?'保留原文件，只替换所选课次的资料。':'仅调整所选课次的上课日期。'}}</p>
      </section>
    </div>
    <template #footer>
      <el-button v-if="!plan" :disabled="busy" @click="visible=false">关闭</el-button>
      <el-button v-if="plan" :disabled="busy" @click="preview=undefined">返回修改</el-button>
      <el-button v-if="mode!=='调整记录'" type="primary" :loading="busy" :disabled="!valid || !!plan?.conflicts.length" @click="run">
        {{plan?'确认'+(edition?'换版':'调课'):'预览影响'}}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.planner{color:#253f47;line-height:1.65;overflow-wrap:anywhere}
section{padding-top:16px}
h3{font-size:15px;margin:18px 0 8px}section>h3:first-child{margin-top:0}
.shift,.schedule{display:flex;align-items:center;flex-wrap:wrap;gap:10px}
.schedule{justify-content:space-between;border-bottom:1px solid #e2ebea;padding:8px 0}
.pair{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}
label{font-weight:600}.el-select{margin-top:4px}.shift .el-select{margin:0}
small,p,.el-checkbox span{color:#536b74;font-size:13px}p{margin:6px 0}
a,b,article strong{color:#006f61}
.el-checkbox{display:flex;min-height:46px;height:auto;border-top:1px solid #e1e9e8;margin:0;padding:6px 0;white-space:normal}
.el-checkbox span{display:inline-block;margin-right:18px;font-variant-numeric:tabular-nums}
article{padding:12px 16px;background:#f3f8f7;border-radius:8px;margin:12px 0}
article small{display:block;margin:4px 0}article .pair>div+div{border-left:1px solid #d5e3e2;padding-left:14px}

.impact,.impact h3,.versions,.diff-head,.scope-note{display:flex;align-items:center}
.impact{justify-content:space-between;flex-wrap:wrap;gap:6px}
.impact h3{font-size:16px;margin:0;gap:10px}.impact h3 span{font-weight:400;color:#586f75;font-size:13px}
.impact p{margin:0;color:#136f64}
.schedule{border:none;color:#55676c;padding:6px 0 14px;font-variant-numeric:tabular-nums}
.schedule strong{font-weight:500}
.versions{background:#f3f7f6;border-radius:9px;padding:12px 16px;gap:22px}
.versions div{flex:1;min-width:0}.versions small{display:block;font-size:12px;margin-bottom:2px}
.versions .el-icon{color:#527772;font-size:18px}.versions div:last-child{color:#026b5e}
.diff{padding:0;background:white;border:1px solid #d9e5e3;margin:16px 0 10px;overflow:hidden}
.diff-head{padding:8px 16px;gap:12px;border-bottom:1px solid #e2eae9;background:#fafcfb}
.diff-head strong{color:#203d42}.diff-head span,.warn{font-size:13px;color:#955114}
.diff .pair{gap:0;line-height:1.85;color:#465f65}
.diff .pair>div{padding:10px 16px 15px}
.diff small{margin:0 0 4px;font-weight:600;color:#41575c}
.diff .pair>div+div small{color:#006e5e}
.marked{background:#ffeedc;color:#833e13;box-decoration-break:clone}
.pair>div+div .marked{background:#cef2e5;color:#005547}

.scope-note{gap:7px;color:#456066;margin:15px 0 12px}.scope-note .el-icon{color:#087767;flex:none}
@media(max-width:600px){
 .pair{grid-template-columns:1fr}.el-checkbox span{display:block}
 .diff .pair>div+div{border:0;border-top:1px solid #e2ebe9}
 .versions{flex-direction:column;align-items:flex-start;gap:6px}
 .versions .el-icon{display:none}
}
</style>

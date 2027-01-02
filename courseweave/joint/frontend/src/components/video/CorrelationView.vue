<script setup lang="ts">
import { DataAnalysis } from '@element-plus/icons-vue'
import { taskTitle } from '../../utils/taskTitle'
import {computed,ref,watch} from 'vue'
import {ElMessage} from 'element-plus'
import type {EChartsOption} from 'echarts'
import {analysis,download,stamp,pct,clock,type Overview,type Point,type Result} from '../../api/videoStudy'
import {getBook} from '../../api/gradebook'
import ChartFrame from '../ChartFrame.vue'
const props=defineProps<{data:Overview}>()
const exams=props.data.exams
const examId=ref<number>(),asset=ref<string>(),chapterId=ref<number>(),nodeId=ref<number>(),metric=ref('coverage')
const groupView=ref('groups')
const raw=ref<Result>(),loading=ref(false),error=ref(false),rerun=ref(0),dates=ref<[Date,Date]>(),open=ref(false),point=ref<Point>()
const names:Record<string,string>={coverage:'视频内容覆盖率（%）',completion:'视频完成率（%）',seconds:'有效播放（分钟）',repeated:'重复观看（分钟）',reviews:'复习会话（次）',node:'知识点片段覆盖率（%）',chapter:'章节内容覆盖率（%）'}
const nodes=computed(()=>[...new Map(props.data.videos.flatMap(v=>v.asset.markers.map(m=>[m.nodeId,m.name] as const))).entries()])
const filters=computed(()=>({classId:props.data.classId,asset:asset.value,chapterId:chapterId.value,metric:metric.value,
 nodeId:metric.value==='node'?nodeId.value:undefined,since:dates.value?.[0].getTime(),until:dates.value?.[1].getTime()}))
const need=computed(()=>metric.value==='node'&&!nodeId.value?'请选择已有时间标注的知识点':metric.value==='chapter'&&!chapterId.value?'请选择章节':'')
watch(metric,v=>{if(v==='node')nodeId.value=nodes.value[0]?.[0];if(v==='chapter')chapterId.value=props.data.chapters.find(c=>c.id)?.id})
// 成绩汇总仅用于挑选候选场次，实际样本与相关系数始终以考前关联分析为准。
async function initialExams(){
 const ids=exams.map(e=>e.id)
 if(ids.length<=2)return ids
 try{
  const {tasks}=await getBook(props.data.classId,{pageSize:1})
  const byId=new Map(tasks.map(t=>[t.taskId,t]))
  const candidates=ids.filter(id=>{
   const t=byId.get(id)
   return t && t.graded>=10 && t.highest!==t.lowest
  })
  // 避免没有考前观看记录时逐场拉取整个学期的明细。
  if(candidates.length)return candidates.slice(0,3)
  return ids.sort((a,b)=>(byId.get(b)?.graded??0)-(byId.get(a)?.graded??0)).slice(0,2)
 }catch{
  return ids.slice(0,2)
 }
}
watch([filters,rerun],async([params],_,cleanup)=>{
 let live=true;cleanup(()=>{live=false})
 raw.value=undefined;open.value=false;loading.value=false;error.value=false
 if(!exams.length||need.value)return
 loading.value=true
 try{
  const ids=examId.value==null?await initialExams():[examId.value]
  let best:Result|undefined
  for(const id of ids){
   if(!live)return
   const result=await analysis({...params,examId:id}).catch(()=>null)
   if(!live)return
   if(!result)continue
   if(result.stats.pearson!=null){best=result;break}
   if(!best||result.points.length>best.points.length)best=result
  }
  if(!best){error.value=true;return}
  examId.value=best.examId
  if(!best.quadrants.length)groupView.value='groups'
  raw.value=best
 }finally{if(live)loading.value=false}
},{immediate:true})
const sample=computed(()=>{
 const points=raw.value?.points
 if(!points?.length)return
 const scores=points.map(p=>p.score)
 return {seconds:points.reduce((sum,p)=>sum+p.seconds,0)/points.length,
  min:Math.min(...scores),max:Math.max(...scores)}
})
const metricMean=computed(()=>{
 const d=raw.value
 if(d?.stats.meanX==null)return '—'
 if(d.metric==='seconds'||d.metric==='repeated')return d.stats.meanX+' 分钟'
 if(d.metric==='reviews')return d.stats.meanX+' 次'
 return pct(d.stats.meanX)
})
const mastery=computed(()=>metric.value==='node'||metric.value==='chapter')
function outcome(value:number|null){return mastery.value?pct(value):value??'—'}
const chart=computed<EChartsOption>(()=>{
 const d=raw.value!
 const x=d.points.map(t=>t.x),lo=Math.min(...x),hi=Math.max(...x),{slope,intercept}=d.stats
 return {
  grid:{left:48,right:22,bottom:82,top:34},
  xAxis:{type:'value',name:names[d.metric],nameLocation:'middle',nameGap:30,min:0},
  yAxis:{type:'value',name:mastery.value?'考核掌握度（%）':'考试成绩（百分制）',nameLocation:'end',nameTextStyle:{align:'left'},min:0,max:100},
  dataZoom:[{type:'inside',xAxisIndex:0},{type:'slider',height:17,bottom:7,xAxisIndex:0}],
  tooltip:{renderMode:'richText',confine:true,formatter:args=>{
    if(Array.isArray(args))return ''
    const p=d.points[args.dataIndex]
    return p?[p.person.name+'　'+p.person.number,names[d.metric]+' '+p.x,'有效播放 '+clock(p.seconds)+'　重复 '+clock(p.repeated),
      '覆盖率 '+pct(p.coverage)+'　考核 '+p.score+(p.questions?' · '+p.questions+' 题':'')].join('\n'):''
  }},
  series:[{type:'scatter',symbolSize:11,data:d.points.map(p=>[p.x,p.score]),itemStyle:{opacity:.74,color:'#078c7f'}},
    ...(slope!=null&&intercept!=null?[{type:'line' as const,silent:true,symbol:'none',data:[[lo,lo*slope+intercept],[hi,hi*slope+intercept]],lineStyle:{type:'dashed' as const,color:'#a97042'},tooltip:{show:false}}]:[])]
 }
})
const groups=computed(()=>groupView.value==='groups'?raw.value?.groups:raw.value?.quadrants)
const bars=computed<EChartsOption>(()=>({grid:{top:18,bottom:50,left:40,right:10},xAxis:{type:'category',data:groups.value?.map(g=>g.label),axisLabel:{rotate:23}},yAxis:{type:'value',max:100},tooltip:{trigger:'axis'},series:[{name:'平均成绩',type:'bar',barMaxWidth:32,data:groups.value?.map(g=>g.mean??'-')}]}))
function pick(index:number){point.value=raw.value?.points[index];open.value=!!point.value}
async function save(){try{await download('analysis',{...filters.value,examId:raw.value?.examId})}catch{ElMessage.error('导出失败，请重试')}}
function resetRange(){
  asset.value=dates.value=undefined
  if(metric.value!=='chapter')chapterId.value=undefined
}
</script>
<template>
<section class="vs-panel">
 <div class="vs-tools">
  <el-select v-model="examId" @change="rerun++" aria-label="选择考试" placeholder="已发布的独立考试" style="width:240px"><el-option v-for="e in exams" :key="e.id" :label="taskTitle(e.title)" :value="e.id"/></el-select>
  <el-select v-model="metric" aria-label="学习指标" style="width:215px"><el-option v-for="(label,k) in names" :key="k" :label="label" :value="k"/></el-select>
  <el-select v-model="chapterId" :clearable="metric!=='chapter'" filterable :aria-label="metric==='chapter'?'分析章节':'限定章节'" placeholder="全部章节"><el-option v-for="c in data.chapters.filter(c=>c.id)" :key="c.id" :value="c.id" :label="c.title"/></el-select>
  <el-select v-model="asset" clearable filterable aria-label="限定视频" placeholder="全部已布置视频"><el-option v-for="v in data.videos.filter(v=>v.asset.tasks.length)" :key="v.asset.key" :value="v.asset.key" :label="v.asset.title"/></el-select>
  <el-select v-if="metric==='node'" v-model="nodeId" filterable aria-label="知识点" placeholder="知识点"><el-option v-for="[id,label] in nodes" :key="id" :label="label" :value="id"/></el-select>
  <el-date-picker v-model="dates" type="datetimerange" start-placeholder="全部考前记录" end-placeholder="考试开始前" style="max-width:365px"/>
  <el-button v-if="asset || dates || (metric!=='chapter' && chapterId)" @click="resetRange">重置范围</el-button>
  <el-button :disabled="!raw?.points.length" @click="save">导出分析</el-button>
 </div>
</section>
<el-skeleton v-if="loading" animated :rows="6"/>
<el-empty v-else-if="error" description="无法分析，请检查考试及时间范围"><el-button @click="rerun++">重试</el-button></el-empty>
<el-empty v-else-if="!raw" :description="need||'暂无已发布且具备开始时间的独立考试'"/>
<template v-else>
 <section class="vs-panel">
  <div class="vs-head"><h2>{{taskTitle(raw.exam)}}</h2><small>{{raw.since?stamp(raw.since)+' 至 ':''}}{{stamp(raw.until)}} 前</small></div>
  <div v-if="!raw.points.length" class="sample-summary">
    <div class="sample-title">
      <el-icon><DataAnalysis/></el-icon>
      <strong>暂无符合条件的学生</strong>
      <span>有效样本 0 / {{raw.total}} 人</span>
    </div>
    <p>相关系数不可计算。{{raw.stats.message || '没有可用于分析的考前记录。'}}</p>
    <dl v-if="Object.keys(raw.excluded).length">
      <div v-for="(n,k) in raw.excluded" :key="k"><dt>{{k}}</dt><dd>{{n}} 人</dd></div>
    </dl>
  </div>
  <div v-else class="vs-pair">
    <div class="analysis-block">
      <ChartFrame v-if="raw.points.length" :options="chart" style="height:375px" @pick="pick"/>
      <el-empty v-else description="暂无符合条件的学生"/>
    </div>
    <div class="analysis-block stat">
      <h3>关联分析</h3>
      <div>有效样本 <b>{{raw.points.length}} / {{raw.total}} 人</b></div>
      <div>学习指标均值 <b>{{metricMean}}</b></div>
      <div v-if="sample&&raw.metric!=='seconds'">平均有效播放 <b>{{clock(Math.round(sample.seconds))}}</b></div>
      <div>{{mastery?'平均掌握度':'考核平均分'}} <b>{{outcome(raw.stats.meanY)}}</b></div>
      <div v-if="sample&&raw.points.length>1">{{mastery?'掌握度范围':'考核分数范围'}} <b>{{outcome(sample.min)}} – {{outcome(sample.max)}}</b></div>
      <div>Pearson r <strong>{{raw.stats.pearson?.toFixed(4)??'不可计算'}}</strong></div>
      <div>Spearman ρ <b>{{raw.stats.spearman?.toFixed(4)??'—'}}</b></div>
      <p>{{raw.stats.message}}</p>
      <small v-if="raw.total>raw.points.length"><span v-for="(n,k) in raw.excluded" :key="k">{{k}} {{n}} 人　</span></small>
    </div>
  </div>
  <small v-if="raw.stats.slope != null">虚线为拟合趋势，相关性不代表因果关系。</small>
 </section>
 <section v-if="raw.points.length" class="vs-panel">
  <div class="vs-head"><h2>覆盖率分组与成绩</h2><el-radio-group v-model="groupView" size="small"><el-radio-button value="groups">覆盖区间</el-radio-button><el-radio-button :disabled="!raw.quadrants.length" value="quadrants">中位数交叉分组</el-radio-button></el-radio-group></div>
  <small v-if="groupView==='quadrants'">中位数为覆盖率 {{pct(raw.stats.medianCoverage)}}、成绩 {{raw.stats.medianScore}}。相等时归入高组。</small>
  <div class="vs-pair">
    <el-table class="teacher-table analysis-records" :data="groups">
     <el-table-column label="分组" min-width="145" prop="label"/>
     <el-table-column label="人数" width="106">
       <template #default="{row}">{{row.count||'无样本'}} <el-tag v-if="row.count && row.count<3" size="small" type="warning">较少</el-tag></template>
     </el-table-column>
     <el-table-column label="均分"><template #default="{row}">{{row.mean??'—'}}</template></el-table-column>
     <el-table-column label="中位数"><template #default="{row}">{{row.median??'—'}}</template></el-table-column>
     <el-table-column label="及格率"><template #default="{row}">{{pct(row.passRate)}}</template></el-table-column>
     <el-table-column label="平均播放"><template #default="{row}">{{row.seconds==null?'—':clock(row.seconds)}}</template></el-table-column>
    </el-table>
    <div class="analysis-block"><ChartFrame :options="bars"/></div>
  </div>
 </section>
 <el-dialog v-model="open" width="465px" title="考前学习与成绩">
   <div v-if="point" class="stat"><h3>{{point.person.name}}　{{point.person.number}}</h3><p>{{taskTitle(raw.exam)}}</p>
    <div>考核得分 <strong>{{point.score}}</strong></div><div>内容覆盖率 <b>{{pct(point.coverage)}}</b></div><div>完成率 <b>{{pct(point.completion)}}</b></div>
    <div>有效播放 <b>{{clock(point.seconds)}}</b></div><div>重复观看 <b>{{clock(point.repeated)}}</b></div><div>复习会话 <b>{{point.reviews}} 次</b></div>
    <router-link :to="{path:'/teacher/grades',query:{classId:data.classId,taskId:raw.examId,studentId:point.person.id,tab:'tasks'}}">查看考核记录</router-link>
   </div>
 </el-dialog>
</template>
</template>
<style scoped>

.sample-summary { border-top:1px solid #e8eef1; padding:18px 0 4px }
.sample-title,.sample-summary dl,.sample-summary dl div { display:flex; align-items:center; gap:10px; flex-wrap:wrap }
.sample-title .el-icon { font-size:20px; color:var(--el-color-primary) }
.sample-title strong { font-size:16px }
.sample-title span { margin-left:auto; font-variant-numeric:tabular-nums }
.sample-summary p { margin:6px 0 16px 30px; color:#637083 }
.sample-summary dl { margin:0; gap:12px 30px; background:#f6f8fa; padding:12px 16px; border-radius:9px }
.sample-summary dt { color:#52626e }
.sample-summary dd { margin:0; font-weight:600 }
.context-note { margin-top:12px }

.stat{background:#f4f8f8;padding:16px 22px;border-radius:7px}.stat>div{display:flex;align-items:center;justify-content:space-between;line-height:34px}
.stat h3{font-size:15px;margin:4px 0 11px}.stat strong{font-size:22px;color:#087e70}.stat p{margin:12px 0;color:#075f5a}.stat a{color:#008479}


.stat{background:#f4f8f8;padding:16px 22px;border-radius:7px}.stat>div{display:flex;align-items:center;justify-content:space-between;line-height:34px}
.stat.analysis-block{background:#fff;border-radius:8px}
.stat h3{font-size:15px;margin:4px 0 11px}.stat strong{font-size:22px;color:#087e70}.stat p{margin:12px 0;color:#075f5a}.stat a{color:#008479}
</style>

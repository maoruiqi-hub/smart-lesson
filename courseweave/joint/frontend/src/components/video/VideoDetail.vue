<script setup lang="ts">
import ContextNote from '../shared/ContextNote.vue'
import SegmentedControl from '../shared/SegmentedControl.vue'
import { useListTable } from '../../composables/useListTable'
import {computed,watch,ref,nextTick} from 'vue'
import {ElMessage,ElMessageBox} from 'element-plus'
import {detail,marker,download,videoURL,clock,pct,stamp,type Bucket,type Detail,type Params,type Marker} from '../../api/videoStudy'
import {useUserStore} from '../../stores/user'
import {createTask} from '../../api/tasks'
import ChartFrame from './ChartFrame.vue'
import {color,tiles,hint} from './heat'
const tileOptions = (Object.keys(tiles) as (keyof typeof tiles)[]).map(id => ({ id, label:tiles[id] }))
const user=useUserStore()
const props=defineProps<{params:Params}>()
defineEmits<{back:[]}>()
const box=ref<Detail>(),profile=ref<Detail>(),player=ref<HTMLVideoElement>(),wait=ref(false),failure=ref(false),broken=ref(false)
const query=ref(''),state=ref(''),step=ref(10),page=ref(1),refresh=ref(0),mode=ref<keyof typeof tiles>('rate')
const breakdown = ref<HTMLElement>()
const breakdownTabs = [
  {id:'matrix',label:'学生与时间片',short:'时间片'},
  {id:'people',label:'学生明细',short:'明细'},
  {id:'high',label:'重点片段',short:'片段'},
  {id:'marks',label:'知识点标注',short:'标注'},
] as const
const list=ref('matrix'),task=ref(props.params.taskId),left=ref<number>(),right=ref<number>(),zoom=ref(1)
// Keep the tab row in place when a shorter view would clamp the page scroll.
watch(list, () => {
 const panel = breakdown.value
 if (!panel) return
 const bounds = panel.getBoundingClientRect()
 const visible = Math.min(bounds.height, Math.max(0, window.innerHeight - bounds.top))
 panel.style.minHeight = 'min(' + Math.ceil(visible) + 'px, 100dvh)'
})
const keyword=ref('')
watch(query,(text,_,cleanup)=>{
 const timer=window.setTimeout(()=>keyword.value=text,260)
 cleanup(()=>window.clearTimeout(timer))
})
const filter=computed(()=>({...props.params,taskId:task.value,keyword:keyword.value,status:state.value,page:page.value,step:step.value,left:left.value,right:right.value}))
const a=computed(()=>box.value?.video.asset),stats=computed(()=>box.value?.video.stats)
const active=ref(-1),over=ref<Bucket>(),focus=ref(''),drawer=ref(false),selected=ref(''),saving=ref(false)
const form=ref<Partial<Marker>>({start:0,end:10}),publish=ref(false),threshold=ref(90),title=ref(''),deadline=ref<Date>()
const max=computed(()=>Math.max(1,...(box.value?.timeline||[]).map(b=>b[mode.value]||0)))
watch([keyword,state,task,step],()=>page.value=1)
watch([filter,refresh],async(_,__,cleanup)=>{
 let current=true;cleanup(()=>{current=false})
 wait.value=true;failure.value=false
 try{const d=await detail(filter.value);if(current){box.value=d;over.value=undefined}}
 catch{if(current)failure.value=true}finally{if(current)wait.value=false}
},{immediate:true})
const axis=computed(()=>box.value?.timeline.filter(t=>(left.value==null||t.end>left.value)&&(right.value==null||t.start<right.value))||[])
const high=computed(()=>axis.value.filter(b=>b.repeated>0).sort((a,b)=>b.repeated-a.repeated).slice(0,3))
const low=computed(()=>stats.value?.started?axis.value.filter(b=>b.rate!=null&&b.rate<60).sort((a,b)=>a.rate!-b.rate!).slice(0,3):[])
const drops=computed(()=>axis.value.map((b,i)=>({...b,loss:(axis.value[i-1]?.viewers??0)-b.viewers})).filter(b=>b.loss>=2).sort((a,b)=>b.loss-a.loss).slice(0,3))
const views=computed(()=>({
 tooltip:{trigger:'axis' as const},grid:{top:10,left:38,bottom:25,right:12},
 xAxis:{type:'category' as const,data:axis.value.map(b=>clock(b.start))},yAxis:{type:'value' as const,minInterval:1},
 series:[{type:'line' as const,name:'观看人数',symbolSize:5,areaStyle:{opacity:.08},data:axis.value.map(b=>b.viewers)}]
}))
function jump(t:number){
 if(!player.value)return
 player.value.currentTime=t;active.value=t
 focus.value=a.value?.markers.filter(m=>m.start<=t&&m.end>t).map(m=>m.name).join('、')||''
}
function edit(m?:Marker){form.value=m?{...m}:{start:0,end:Math.min(a.value?.duration||0,10)}}
async function change(remove=false){
 if(!a.value||saving.value)return
 if(remove)try{await ElMessageBox.confirm('将移除这段视频的知识点标注。','删除标注')}catch{return}
 saving.value=true
 try{
   await marker(props.params.classId,{...form.value,asset:a.value.key,revision:a.value.revision,remove})
   refresh.value++;edit();ElMessage.success('时间标注已更新')
 }catch{}finally{saving.value=false}
}
async function assign(){
 if(!a.value||!title.value.trim()||!threshold.value||saving.value)return
 if(deadline.value&&deadline.value.getTime()<=Date.now()){ElMessage.warning('截止时间需晚于现在');return}
 saving.value=true
 try{
  const end=deadline.value
  const r=await createTask({classId:props.params.classId,creatorId:user.state.user!.id,taskTitle:title.value.trim(),taskType:'VIDEO',status:'PUBLISHED',
    resourceIds:[Number(a.value.key.split(':')[1])],knowledgeNodeIds:a.value.nodes.map(n=>n.id),catalogNodeId:a.value.chapterId||undefined,
    startAt:new Date(Date.now()-new Date().getTimezoneOffset()*60000).toISOString().slice(0,19),
    deadlineAt:end?new Date(end.getTime()-end.getTimezoneOffset()*60000).toISOString().slice(0,19):undefined,
    submitMethod:'ONLINE',scoreComponent:'',totalScore:10,videoThreshold:threshold.value,allowLateSubmit:false})
  publish.value=false;task.value=r.data.id;ElMessage.success('视频任务已发布')
 }catch{ElMessage.error('未能发布，请核对任务设置')}finally{saving.value=false}
}
let ticket=0
async function inspect(id:number){
 const n=++ticket;profile.value=undefined;drawer.value=true
 try{const d=await detail({...props.params,taskId:task.value,studentId:id});if(n===ticket)profile.value=d}
 catch{if(n===ticket)drawer.value=false}
}
async function save(type:string){
 if(saving.value)return
 saving.value=true
 try{await download(type,{...filter.value,keyword:query.value})}catch{ElMessage.error('导出失败，请重试')}finally{saving.value=false}
}
function resetSearch(){
 selected.value='';query.value='';state.value='';left.value=right.value=undefined;page.value=1
}
function point(kind:'start'|'end'){form.value[kind]=Number((player.value?.currentTime||0).toFixed(2))}
async function showMarkers(){list.value='marks';await nextTick();document.getElementById('study-breakdown')?.scrollIntoView({block:'start'})}
useListTable(page, query, state)
</script>
<template>
<div class="vs-head">
 <div><el-button link type="primary" @click="$emit('back')">返回视频学习</el-button><h1>{{a?.title||'视频学习分析'}}</h1><small>{{a?.chapter}}</small></div>
 <div class="vs-tools" v-if="a">
  <el-select v-model="task" style="width:205px" clearable placeholder="资源整体学习" aria-label="学习范围"><el-option v-for="t in a.tasks" :key="t.id" :label="t.title" :value="t.id"/></el-select>
  <el-button @click="showMarkers">时间标注</el-button>
  <el-button v-if="a.key.startsWith('RESOURCE:')" type="primary" @click="publish=true;title=a.title+' · 视频学习'">发布学习任务</el-button>
 </div>
</div>
<el-empty v-if="failure" description="加载统计失败"><el-button @click="refresh++">重试</el-button></el-empty>
<el-skeleton v-else-if="!box||!a||!stats" :rows="8" animated/>
<template v-else>
 <section class="vs-panel">
  <div class="vs-pair">
    <div>
      <video :key="a.key" ref="player" controls playsinline preload="auto" :src="videoURL(a.url)" @error="broken=true"/>
      <el-alert v-if="broken" title="视频无法播放，请检查资源" type="warning"/>
      <small v-if="active>=0">已定位 {{clock(active)}}　{{focus}}</small>
    </div>
    <div>
      <h2>学习完成情况</h2>
      <div class="figures">
       <div>完成率<b>{{pct(stats.completion)}}</b></div><div>平均覆盖率<b>{{pct(stats.average)}}</b></div>
       <div>已完成 / 应学<b>{{stats.completed}} / {{stats.expected}}</b></div><div>人均有效播放<b>{{clock(stats.meanSeconds||0)}}</b></div>
      </div>
      <small>学习中 {{stats.learning}} 人　未开始 {{stats.untouched}} 人　覆盖达标 {{box.video.threshold}}%</small>
      <h3>分段观看人数</h3>
      <ChartFrame v-if="stats.started" :options="views" style="height:100px" @pick="index=>jump(axis[index]!.start)"/>
      <p v-else class="vs-note">{{a.duration?'暂无学习记录':'视频时长暂不可用'}}</p>
    </div>
  </div>
  <div class="vs-head timeline">
   <h2>观看热力图</h2>
   <div class="vs-tools"><SegmentedControl v-model="mode" variant="inline" label="热力图指标" :options="tileOptions" />
   <el-select v-model="step" size="small" style="width:94px" aria-label="时间片粒度"><el-option v-for="n in [5,10,15,30,60]" :key="n" :label="n+' 秒'" :value="n"/></el-select>
   <el-button size="small" @click="save('timeline')">导出热力统计</el-button></div>
  </div>
  <div class="axis" tabindex="0">
   <div v-for="(b,i) in axis" :key="b.start" class="slice" :style="{flexGrow:b.end-b.start,minWidth:Math.max(14,zoom*27)+'px'}">
    <button type="button" class="tile" :class="{picked:active>=b.start&&active<b.end}" :aria-label="'定位至 '+clock(b.start)"
      :style="{background:color(b[mode],mode==='rate'?100:max,mode==='repeated')}" @mouseenter="over=b" @focus="over=b" @click="jump(b.start);over=b"/>
    <small v-if="i%Math.max(1,Math.ceil(2/zoom))===0">{{clock(b.start)}}</small>
   </div>
  </div>
  <div class="vs-head"><small>{{over?hint(a.title,over):'点击时间片定位视频'}}</small><span class="legend">无覆盖 <i :class="{amber:mode==='repeated'}"/> {{mode==='rate'?'100%':'高'}}　灰色为无数据</span></div>
 </section>
 <section class="vs-panel" id="study-breakdown" ref="breakdown" v-loading="wait">
  <SegmentedControl v-model="list" :options="breakdownTabs" label="学习明细" variant="panel" />
  <div v-if="list==='high'" class="high">
   <div v-for="(set,index) in [high,low,drops]" :key="index"><h3>{{['重复观看集中','覆盖较低','观看人数下降'][index]}}</h3>
    <button v-for="b in set" :key="b.start" @click="jump(b.start);player?.scrollIntoView({block:'center'})">
      {{clock(b.start)}}–{{clock(b.end)}}　{{index===0?b.reviewers+' 人重复 · '+clock(b.repeated):index===1?pct(b.rate):('loss' in b?b.loss:0)+' 人减少'}}
    </button><p v-if="!set.length" class="vs-note">暂无明显片段</p>
   </div>
   <small>观看次数不代表掌握程度。</small>
  </div>
  <div v-else-if="list==='marks'">
    <ContextNote v-if="!a.nodes.length">请先在教学资源中关联本视频的知识点。</ContextNote>
    <div v-else class="vs-tools">
     <el-select v-model="form.nodeId" placeholder="选择知识点" aria-label="标注知识点"><el-option v-for="n in a.nodes" :key="n.id" :value="n.id" :label="n.name"/></el-select>
     <el-input-number v-model="form.start" aria-label="开始秒" :min="0" :max="a.duration" :controls="false" style="width:90px"/><el-button @click="point('start')">取当前为起点</el-button>
     至 <el-input-number v-model="form.end" aria-label="结束秒" :min="0" :max="a.duration" :controls="false" style="width:90px"/><el-button @click="point('end')">取当前为终点</el-button>
     <el-button :disabled="!form.nodeId||saving" type="primary" @click="change()">{{form.id?'保存修改':'添加标注'}}</el-button><el-button v-if="form.id" @click="edit()">取消</el-button>
    </div>
    <el-table :data="a.markers" empty-text="暂无已标注的时间片">
      <el-table-column prop="name" label="知识点"/><el-table-column label="视频区间（秒）"><template #default="{row}"><el-button link type="primary" @click="jump(row.start);player?.scrollIntoView({block:'center'})">{{clock(row.start)}}–{{clock(row.end)}}</el-button></template></el-table-column>
      <el-table-column label="知识点覆盖率"><template #default="{row}">{{pct(box.video.topics.find(n=>n.id===row.nodeId)?.coverage)}}</template></el-table-column>
      <el-table-column label="考核掌握度"><template #default="{row}">{{pct(box.video.topics.find(n=>n.id===row.nodeId)?.mastery)}}</template></el-table-column>
      <el-table-column label="操作"><template #default="{row}"><el-button link type="primary" @click="edit(row)">编辑</el-button><el-button link type="danger" @click="edit(row);change(true)">删除</el-button></template></el-table-column>
    </el-table>
    <small>同一知识点合并计算覆盖率，掌握度取自已发布成绩。</small>
  </div>
  <template v-else>
    <div class="vs-tools">
      <el-input v-model="selected" clearable placeholder="姓名或学号" style="width:156px" @keyup.enter="query=selected" @clear="query=''"/>
      <el-select v-model="state" clearable placeholder="全部学习状态"><el-option v-for="(name,id) in {DONE:'已完成',ACTIVE:'学习中',NEW:'未开始',LOW:'覆盖低于 50%',INCOMPLETE:'未完成'}" :key="id" :value="id" :label="name"/></el-select>
      <template v-if="list==='matrix'">
        <el-input-number v-model="left" :controls="false" :min="0" :precision="0" :max="(right||a.duration)-1" style="width:86px" placeholder="起始秒"/>至
        <el-input-number v-model="right" :controls="false" :min="(left||0)+1" :precision="0" :max="a.duration" style="width:86px" placeholder="结束秒"/>
        <el-select v-model="zoom" style="width:95px" aria-label="时间轴缩放"><el-option v-for="n in [1,2,3]" :key="n" :value="n" :label="n+' 倍宽'"/></el-select>
      </template>
      <el-button type="primary" @click="query=selected">查询</el-button><el-button @click="resetSearch">重置</el-button>
      <el-button @click="save('students')">导出明细</el-button>
    </div>
    <template v-if="list==='matrix'">
     <div class="vs-head matrix-note"><small>点姓名看轨迹，点方格定位视频</small><span class="legend">0% <i/> 100%</span></div>
     <div class="matrix" v-if="box.rows.length&&axis.length">
      <div class="mrow"><b>学生 / 覆盖率</b><span v-for="b in axis" :key="b.start" :style="{minWidth:zoom*49+'px'}">{{clock(b.start)}}</span></div>
      <div class="mrow" v-for="r in box.rows" :key="r.person.id">
        <b><button @click="inspect(r.person.id)">{{r.person.name}}</button>{{pct(r.progress.percent)}}</b>
        <button v-for="b in r.cells" :key="b.start" :title="hint(r.person.name,b)" :style="{minWidth:zoom*49+'px',background:color(b.rate,100)}" @click="jump(b.start);player?.scrollIntoView({block:'center'})"/>
      </div>
     </div><el-empty v-else description="暂无匹配的学生或时间片"/>
    </template>
    <el-table v-else ref="listTable" max-height="58vh" scrollbar-always-on :data="box.rows" empty-text="暂无匹配的学生">
      <el-table-column label="姓名 / 学号" min-width="109" show-overflow-tooltip>
        <template #default="{ row }">{{ row.person.name }}<span class="sc-secondary">{{ row.person.number }}</span></template>
      </el-table-column>
      <el-table-column label="进度 / 状态" width="117"><template #default="{row}">{{pct(row.progress.percent)}} · {{row.progress.complete?'已完成':row.progress.covered?'学习中':'未开始'}}</template></el-table-column>
      <el-table-column label="有效播放" width="85"><template #default="{row}">{{clock(row.progress.seconds)}}</template></el-table-column>
      <el-table-column label="覆盖 / 重复" width="126"><template #default="{row}">{{clock(row.progress.covered)}} / {{clock(row.progress.repeated ?? 0)}}</template></el-table-column>
      <el-table-column label="会话" prop="progress.sessions" width="60"/>
      <el-table-column label="首次 / 最近学习" min-width="147"><template #default="{row}">{{stamp(row.progress.first)}}<br>{{stamp(row.progress.last)}}</template></el-table-column>
      <el-table-column label="剩余内容" width="84"><template #default="{row}">{{clock(a.duration-row.progress.covered)}}</template></el-table-column>
      <el-table-column label="操作" width="96" fixed="right"><template #default="{row}"><el-button link type="primary" @click="inspect(row.person.id)">查看轨迹</el-button></template></el-table-column>
    </el-table>
    <small v-if="task">任务截止 {{a.tasks.find(t=>t.id===task)?.deadline?.replace('T',' ')||'未设置'}}</small>
    <el-pagination v-model:current-page="page" :page-size="12" :total="box.total" layout="total,prev,pager,next"/>
  </template>
 </section>
</template>

<el-dialog class="editor-dialog" v-model="publish" width="510px" title="发布视频学习任务">
 <el-form class="editor-stack" label-position="top">
  <el-form-item label="任务名称"><el-input v-model="title"/></el-form-item>
  <el-form-item label="完成覆盖率（%）"><el-input-number v-model="threshold" aria-label="完成阈值" :min="1" :max="100" :precision="0"/></el-form-item>
  <el-form-item label="截止时间（选填）"><el-date-picker v-model="deadline" type="datetime"/></el-form-item>
 </el-form>
 <ContextNote style="margin-top:14px">发布后立即开始，学生达到覆盖率要求后自动提交。如需计入总评，请从任务中心发布。</ContextNote>
 <template #footer><el-button @click="publish=false">取消</el-button><el-button type="primary" :loading="saving" @click="assign">确认发布</el-button></template>
</el-dialog>
<el-drawer v-model="drawer" title="个人学习轨迹" size="min(650px,94vw)">
 <template v-if="profile?.rows[0]">
  <h2>{{profile.rows[0].person.name}}　{{profile.rows[0].person.number}}</h2>
  <p class="vs-note">{{a?.title}}　覆盖 {{pct(profile.video.mine?.percent)}}　有效播放 {{clock(profile.video.mine?.seconds||0)}}</p>
  <div v-for="(ranges,i) in [profile.video.mine?.watched,profile.video.mine?.gaps,profile.video.mine?.repeatedRanges]" :key="i" class="interval">
   <h3>{{['已观看区间','未观看区间','重复观看区间'][i]}}</h3>
   <el-button v-for="b in ranges" :key="b.start" link type="primary" @click="jump(b.start);drawer=false">{{clock(b.start)}}–{{clock(b.end)}}</el-button>
   <small v-if="!ranges?.length">暂无区间</small>
  </div>
  <el-table :data="profile.video.topics" empty-text="未关联知识点">
    <el-table-column label="知识点" prop="name"/><el-table-column label="片段覆盖"><template #default="{row}">{{pct(row.coverage)}}</template></el-table-column>
    <el-table-column label="考核掌握"><template #default="{row}">{{pct(row.mastery)}}</template></el-table-column>
  </el-table>
  <h3>有效观看记录</h3>
  <el-table :data="profile.history" max-height="300" empty-text="暂无有效播放">
    <el-table-column label="学习时间" min-width="180"><template #default="{row}">{{stamp(row.began)}}</template></el-table-column>
    <el-table-column label="覆盖区间"><template #default="{row}">{{clock(row.start)}}–{{clock(row.end)}}</template></el-table-column>
    <el-table-column label="播放秒数"><template #default="{row}">{{(row.ended-row.began)/1000}}</template></el-table-column>
  </el-table>
 </template><el-skeleton v-else animated/>
</el-drawer>
</template>
<style scoped>
#study-breakdown > .segmented-control { margin-bottom:14px }
#study-breakdown .vs-tools :deep(.el-button + .el-button) { margin-left:0 }
video{width:100%;aspect-ratio:16/9;max-height:345px;display:block;background:#132f3a;border-radius:6px;object-fit:contain}
h3{font-size:14px;margin:14px 0 8px}.figures{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin:12px 0;color:#607784;font-size:13px}.figures b{display:block;color:#143e4a;font-size:22px;margin-top:3px}
.timeline{margin-top:16px;border-top:1px solid #e1ebea;padding-top:16px}
.axis,.matrix{overflow:auto}.axis,.mrow{display:flex;gap:2px;align-items:stretch}
.slice{flex-basis:0;height:70px}.slice small{white-space:nowrap;font-size:11px}
.tile,.mrow button,.high button{border:none;cursor:pointer}.tile{width:100%;height:38px;display:block;margin-bottom:6px;border-radius:3px}
.tile:hover,.tile.picked,.mrow>button:hover{outline:2px solid #18445a;outline-offset:-2px}
.legend{font-size:12px;color:#58717f;white-space:nowrap}.legend i{display:inline-block;background:linear-gradient(90deg,#edf4f3,#087568);height:10px;width:92px;margin:0 4px}.legend i.amber{background:linear-gradient(90deg,#edf4f3,#ac682c)}
.matrix-note{margin:12px 0}.mrow{font-size:12px;text-align:center;height:31px;margin-bottom:2px}.mrow>b{width:155px;flex:none;position:sticky;left:0;background:white;display:flex;justify-content:space-between;align-items:center;padding-right:8px}
.mrow>b button,.high button{background:none;color:#00796f;padding:4px}.mrow>button,.mrow>span{flex:1 0 0;border-radius:2px;line-height:32px}
.high{display:grid;grid-template-columns:repeat(auto-fit,minmax(255px,1fr));gap:16px}.high button{display:block;margin:6px 0}.high small{grid-column:1/-1}.interval{margin-bottom:14px}
</style>

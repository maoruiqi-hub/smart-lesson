<script setup lang="ts">
import KnowledgeTags from '../KnowledgeTags.vue'
import TablePagination from '../TablePagination.vue'
import { useListTable } from '../../composables/useListTable'
import {computed,watch,ref,nextTick} from 'vue'
import {ElMessage,ElMessageBox} from 'element-plus'
import {detail,marker,download,videoURL,clock,pct,stamp,type Bucket,type Detail,type Params,type Marker} from '../../api/videoStudy'
import {useUserStore} from '../../stores/user'
import {createTask} from '../../api/tasks'
import {taskTitle} from '../../utils/taskTitle'
import ChartFrame from '../ChartFrame.vue'
import SegmentStats from './SegmentStats.vue'
import HeatLegend from './HeatLegend.vue'
import {color,tiles,hint} from './heat'
const user=useUserStore()
const props=defineProps<{params:Params}>()
defineEmits<{back:[]}>()
const box=ref<Detail>(),profile=ref<Detail>(),player=ref<HTMLVideoElement>(),wait=ref(false),failure=ref(false),broken=ref(false)
const query=ref(''),state=ref(''),step=ref(10),page=ref(1),refresh=ref(0),mode=ref<keyof typeof tiles>('rate')
const heatMetrics=Object.entries(tiles).map(([value,label])=>({value,label}))
const list=ref('matrix'),task=ref(props.params.taskId),left=ref<number>(),right=ref<number>(),zoom=ref(1)
const breakdown = ref<HTMLElement>()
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
const pageSize=ref(10)
const filter=computed(()=>({...props.params,taskId:task.value,keyword:keyword.value,status:state.value,page:page.value,pageSize:pageSize.value,step:step.value,left:left.value,right:right.value}))
const a=computed(()=>box.value?.video.asset),stats=computed(()=>box.value?.video.stats)
const active=ref(-1),over=ref<Bucket>(),focus=ref(''),drawer=ref(false),selected=ref(''),saving=ref(false)
const form=ref<Partial<Marker>>({start:0,end:10}),publish=ref(false),threshold=ref(90),title=ref(''),deadline=ref<Date>()
const heatMax=computed(()=>mode.value==='rate' ? 100 : Math.max(0,...(box.value?.timeline||[]).map(b=>b[mode.value]??0)))
const heatUnit={rate:'%',viewers:' 人',repeated:' 秒',content:' 秒'}
watch([keyword,state,task,step],()=>page.value=1)
watch([filter,refresh],async(_,__,cleanup)=>{
 let current=true;cleanup(()=>{current=false})
 wait.value=true;failure.value=false
 try{const d=await detail(filter.value);if(current){box.value=d;over.value=undefined}}
 catch{if(current)failure.value=true}finally{if(current)wait.value=false}
},{immediate:true})
const axis=computed(()=>box.value?.timeline.filter(t=>(left.value==null||t.end>left.value)&&(right.value==null||t.start<right.value))||[])
const segment=computed(()=>over.value ?? axis.value.find(b=>active.value>=b.start&&active.value<b.end) ?? axis.value[0])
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
 player.value.currentTime=t;active.value=t;over.value=undefined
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
useListTable(page, pageSize, query, state)
</script>
<template>
<div class="vs-head">
 <div><el-button link type="primary" @click="$emit('back')">返回视频学习</el-button><h1>{{a?.title||'视频学习分析'}}</h1><small>{{a?.chapter}}</small></div>
 <div class="vs-tools" v-if="a">
  <el-select v-model="task" style="width:205px" clearable placeholder="资源整体学习" aria-label="学习范围"><el-option v-for="t in a.tasks" :key="t.id" :label="taskTitle(t.title)" :value="t.id"/></el-select>
  <el-button @click="showMarkers">时间标注</el-button>
  <el-button v-if="a.key.startsWith('RESOURCE:')" type="primary" @click="publish=true;title=taskTitle(a.title)">发布学习任务</el-button>
 </div>
</div>
<el-empty v-if="failure" description="加载统计失败"><el-button @click="refresh++">重试</el-button></el-empty>
<el-skeleton v-else-if="!box||!a||!stats" :rows="8" animated/>
<template v-else>
 <section class="vs-panel video-analysis">
  <div class="vs-pair">
    <div class="analysis-block player-panel">
      <video :key="a.key" ref="player" controls playsinline preload="auto" :src="videoURL(a.url)" @error="broken=true"/>
      <el-alert v-if="broken" title="视频无法播放，请检查资源" type="warning"/>
      <div v-if="active>=0" class="position">已定位 {{clock(active)}}　{{focus}}</div>
    </div>
    <div class="completion">
      <section class="analysis-block">
        <div class="vs-head">
          <h2>学习完成情况</h2>
          <span>达标覆盖率 {{box.video.threshold}}%</span>
        </div>
        <div class="headcounts">
          <el-statistic title="应学" :value="stats.expected" suffix="人"/>
          <el-statistic title="已完成" :value="stats.completed" suffix="人"/>
          <el-statistic title="学习中" :value="stats.learning" suffix="人"/>
          <el-statistic title="未开始" :value="stats.untouched" suffix="人"/>
        </div>
        <div class="completion-rate">
          <span>完成率</span>
          <el-progress v-if="stats.completion!=null" :percentage="stats.completion" :show-text="false" aria-hidden="true"/>
          <b>{{pct(stats.completion)}}</b>
        </div>
        <div class="completion-rate">
          <span>平均覆盖率</span>
          <el-progress v-if="stats.average!=null" :percentage="stats.average" :show-text="false" aria-hidden="true"/>
          <b>{{pct(stats.average)}}</b>
        </div>
        <div class="completion-rate">
          <span>人均有效播放</span>
          <b>{{stats.meanSeconds==null?'—':clock(stats.meanSeconds)}}</b>
        </div>
      </section>
      <section class="analysis-block viewer-chart">
        <h3>分段观看人数</h3>
        <ChartFrame v-if="stats.started" :options="views" class="viewer-plot" @pick="index=>jump(axis[index]!.start)"/>
        <p v-else class="vs-note">{{a.duration?'暂无学习记录':'视频时长暂不可用'}}</p>
      </section>
    </div>
  </div>
  <section class="analysis-block timeline-panel">
    <div class="vs-head timeline">
     <div class="vs-tools"><h2>观看热力图</h2>
      <HeatLegend :max="heatMax" :unit="heatUnit[mode]"/>
     </div>
     <div class="vs-tools">
     <el-segmented v-model="mode" class="heat-metrics" :options="heatMetrics" aria-label="热力图指标" size="small"/>
     <el-select v-model="mode" class="heat-select" aria-label="热力图指标" size="small">
       <el-option v-for="{value,label} in heatMetrics" :key="value" :value="value" :label="label"/>
     </el-select>
     <el-select v-model="step" size="small" style="width:94px" aria-label="时间片粒度"><el-option v-for="n in [5,10,15,30,60]" :key="n" :label="n+' 秒'" :value="n"/></el-select>
     <el-button size="small" @click="save('timeline')">导出热力统计</el-button></div>
    </div>
    <div class="axis" @mouseleave="over=undefined" @focusout="over=undefined">
     <div v-for="(b,i) in axis" :key="b.start" class="slice" :style="{flexGrow:b.end-b.start,minWidth:Math.max(14,zoom*27)+'px'}">
      <button type="button" class="tile" :class="{picked:segment===b}" :aria-label="'定位至 '+clock(b.start)" :aria-description="hint('片段',b)"
        :style="{background:color(b[mode],heatMax)}" @mouseenter="over=b" @focus="over=b" @click="jump(b.start)"/>
      <span v-if="i%Math.max(1,Math.ceil(2/zoom))===0">{{clock(b.start)}}</span>
     </div>
    </div>
    <SegmentStats v-if="segment" :segment="segment"/>
    <el-empty v-else description="暂无可显示的时间片" :image-size="60"/>
  </section>
 </section>
 <section class="vs-panel" ref="breakdown" id="study-breakdown" v-loading="wait">
  <el-tabs v-model="list">
   <el-tab-pane label="学生与时间片" name="matrix"/><el-tab-pane label="学生明细" name="people"/>
   <el-tab-pane label="重点片段" name="high"/><el-tab-pane label="知识点标注" name="marks"/>
  </el-tabs>
  <div v-if="list==='high'" class="high">
   <div v-for="(set,index) in [high,low,drops]" :key="index" class="analysis-block"><h3>{{['重复观看集中','覆盖较低','观看人数下降'][index]}}</h3>
    <button v-for="b in set" :key="b.start" @click="jump(b.start);player?.scrollIntoView({block:'center'})">
      {{clock(b.start)}}–{{clock(b.end)}}　{{index===0?b.reviewers+' 人重复观看，共 '+clock(b.repeated):index===1?pct(b.rate):('loss' in b?b.loss:0)+' 人减少'}}
    </button><p v-if="!set.length" class="vs-note">暂无明显片段</p>
   </div>
  </div>
  <div v-else-if="list==='marks'">
    <p v-if="!a.nodes.length">请先在教学资源中关联本视频的知识点。</p>
    <div v-else class="vs-tools">
     <el-select v-model="form.nodeId" placeholder="选择知识点" aria-label="标注知识点"><el-option v-for="n in a.nodes" :key="n.id" :value="n.id" :label="n.name"/></el-select>
     <el-input-number v-model="form.start" aria-label="开始秒" :min="0" :max="a.duration" :controls="false" style="width:90px"/><el-button @click="point('start')">取当前为起点</el-button>
     至 <el-input-number v-model="form.end" aria-label="结束秒" :min="0" :max="a.duration" :controls="false" style="width:90px"/><el-button @click="point('end')">取当前为终点</el-button>
     <el-button :disabled="!form.nodeId||saving" type="primary" @click="change()">{{form.id?'保存修改':'添加标注'}}</el-button><el-button v-if="form.id" @click="edit()">取消</el-button>
    </div>
    <el-table class="teacher-table analysis-records" :data="a.markers" empty-text="暂无已标注的时间片">
      <el-table-column label="知识点" min-width="154"><template #default="{row}"><KnowledgeTags :items="[row.name]"/></template></el-table-column>
      <el-table-column label="视频区间（秒）"><template #default="{row}"><el-button link type="primary" @click="jump(row.start);player?.scrollIntoView({block:'center'})">{{clock(row.start)}}–{{clock(row.end)}}</el-button></template></el-table-column>
      <el-table-column label="知识点覆盖率">
        <template #header><el-tooltip content="合并同一知识点的标注片段计算"><span>知识点覆盖率</span></el-tooltip></template>
        <template #default="{row}">{{pct(box.video.topics.find(n=>n.id===row.nodeId)?.coverage)}}</template>
      </el-table-column>
      <el-table-column label="考核掌握度">
        <template #header><el-tooltip content="按已发布成绩计算"><span>考核掌握度</span></el-tooltip></template>
        <template #default="{row}">{{pct(box.video.topics.find(n=>n.id===row.nodeId)?.mastery)}}</template>
      </el-table-column>
      <el-table-column label="操作" width="136" align="center"><template #default="{row}"><el-button plain size="small" type="primary" @click="edit(row)">编辑</el-button><el-button plain size="small" type="danger" @click="edit(row);change(true)">删除</el-button></template></el-table-column>
    </el-table>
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
     <div class="analysis-block matrix-panel">
       <div class="vs-head matrix-note"><HeatLegend/></div>
       <div class="matrix" v-if="box.rows.length&&axis.length">
        <div class="mrow"><b>学生 / 覆盖率</b><span v-for="b in axis" :key="b.start" :style="{minWidth:zoom*49+'px'}">{{clock(b.start)}}</span></div>
        <div class="mrow" v-for="r in box.rows" :key="r.person.id">
          <b><button title="查看学习轨迹" @click="inspect(r.person.id)">{{r.person.name}}</button>{{pct(r.progress.percent)}}</b>
          <button v-for="b in r.cells" :key="b.start" :title="hint(r.person.name,b)" :style="{minWidth:zoom*49+'px',background:color(b.rate,100)}" @click="jump(b.start);player?.scrollIntoView({block:'center'})"/>
        </div>
       </div><el-empty v-else description="暂无匹配的学生或时间片"/>
     </div>
    </template>
    <el-table v-else ref="listTable" class="teacher-table analysis-records" :max-height="pageSize>10?'72vh':undefined" scrollbar-always-on :data="box.rows" empty-text="暂无匹配的学生">
      <el-table-column prop="person.number" label="学号" width="105"/><el-table-column prop="person.name" label="姓名" width="90"/>
      <el-table-column label="进度" width="86" align="right"><template #default="{row}">{{pct(row.progress.percent)}}</template></el-table-column>
      <el-table-column label="状态" width="84" align="center">
        <template #default="{row}">
          <el-tag size="small" :type="row.progress.complete?'success':row.progress.covered?'primary':'info'">{{row.progress.complete?'已完成':row.progress.covered?'学习中':'未开始'}}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="有效播放" width="93"><template #default="{row}">{{clock(row.progress.seconds)}}</template></el-table-column>
      <el-table-column label="覆盖 / 重复" width="137"><template #default="{row}">{{clock(row.progress.covered)}} / {{clock(row.progress.repeated)}}</template></el-table-column>
      <el-table-column label="会话" prop="progress.sessions" width="60"/>
      <el-table-column label="首次 / 最近学习" min-width="165"><template #default="{row}">{{stamp(row.progress.first)}}<br>{{stamp(row.progress.last)}}</template></el-table-column>
      <el-table-column label="剩余内容" width="92"><template #default="{row}">{{clock(a.duration-row.progress.covered)}}</template></el-table-column>
      <el-table-column label="操作" align="center" width="100" fixed="right"><template #default="{row}"><el-button plain size="small" type="primary" @click="inspect(row.person.id)">查看轨迹</el-button></template></el-table-column>
    </el-table>
    <small v-if="task">任务截止 {{a.tasks.find(t=>t.id===task)?.deadline?.replace('T',' ')||'未设置'}}</small>
    <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :total="box.total" :disabled="wait"/>
  </template>
 </section>
</template>

<el-dialog v-model="publish" width="510px" title="发布视频学习任务">
 <el-form label-position="top">
  <el-form-item label="任务名称"><el-input v-model="title"/></el-form-item>
  <el-form-item label="完成覆盖率（%）"><el-input-number v-model="threshold" aria-label="完成阈值" :min="1" :max="100" :precision="0"/></el-form-item>
  <el-form-item label="截止时间（选填）"><el-date-picker v-model="deadline" type="datetime"/></el-form-item>
 </el-form>
 <small>立即开始，达标后自动提交。如需计入总评，请从任务中心发布。</small>
 <template #footer><el-button @click="publish=false">取消</el-button><el-button type="primary" :loading="saving" @click="assign">确认发布</el-button></template>
</el-dialog>
<el-drawer v-model="drawer" title="个人学习轨迹" size="min(650px,94vw)"
  header-class="video-trace-header" body-class="video-trace-body">
 <section v-if="profile?.rows[0]" class="video-trace">
  <h2>{{profile.rows[0].person.name}}　{{profile.rows[0].person.number}}</h2>
  <div class="analysis-metrics trace-intervals">
   <div v-for="(ranges,i) in [profile.video.mine?.watched,profile.video.mine?.gaps,profile.video.mine?.repeatedRanges]" :key="i">
    <h3>{{['已观看区间','未观看区间','重复观看区间'][i]}}</h3>
    <div class="range-links">
     <el-button v-for="b in ranges" :key="b.start" link type="primary" @click="jump(b.start);drawer=false">{{clock(b.start)}}–{{clock(b.end)}}</el-button>
     <span v-if="!ranges?.length">暂无区间</span>
    </div>
   </div>
  </div>
  <el-table class="teacher-table analysis-records" :data="profile.video.topics" max-height="30vh" empty-text="未关联知识点">
    <el-table-column label="知识点" min-width="154"><template #default="{row}"><KnowledgeTags :items="[row.name]"/></template></el-table-column>
    <el-table-column label="片段覆盖"><template #default="{row}">{{pct(row.coverage)}}</template></el-table-column>
    <el-table-column label="考核掌握"><template #default="{row}">{{pct(row.mastery)}}</template></el-table-column>
  </el-table>
  <section class="trace-history">
   <h3>有效观看记录</h3>
   <div class="history-space">
    <el-table class="teacher-table analysis-records" :data="profile.history" max-height="100cqh" :scrollbar-always-on="!!profile.history.length" empty-text="暂无有效播放">
     <el-table-column label="学习时间" min-width="138"><template #default="{row}">{{stamp(row.began)}}</template></el-table-column>
     <el-table-column label="覆盖区间" min-width="100"><template #default="{row}">{{clock(row.start)}}–{{clock(row.end)}}</template></el-table-column>
     <el-table-column label="播放秒数" min-width="86" align="right"><template #default="{row}">{{(row.ended-row.began)/1000}}</template></el-table-column>
    </el-table>
   </div>
  </section>
 </section>
 <el-skeleton v-else animated/>
</el-drawer>
</template>
<style scoped>
video{width:100%;aspect-ratio:16/9;max-height:345px;display:block;background:#132f3a;border-radius:6px;object-fit:contain}
h3{font-size:14px;margin:14px 0 8px}
.position{margin-top:8px}
.video-analysis,.completion{display:grid;grid-template-columns:minmax(0,1fr);gap:16px}
.player-panel{padding:10px;display:flex;flex-direction:column}
.completion{container-type:inline-size}
.viewer-chart{display:flex;flex-direction:column}
.viewer-chart h3{margin:0 0 8px;font-size:16px}
.viewer-chart .viewer-plot{height:104px;flex:1 0 104px}
.viewer-chart .vs-note{margin:auto;text-align:center}
.completion .vs-head span,.completion-rate span{color:#526870}
.headcounts{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:12px;margin:14px 0 16px}
.headcounts .el-statistic{--el-statistic-title-color:#526870;--el-statistic-title-font-size:14px;--el-statistic-content-color:#193e4a;--el-statistic-content-font-weight:600;--el-statistic-content-font-size:21px}
.headcounts :deep(.el-statistic__suffix){font-size:14px;font-weight:400;color:#526870}
.completion-rate{display:grid;grid-template-columns:6em minmax(0,1fr) 5em;gap:12px;align-items:center;line-height:28px}
.completion-rate b{grid-column:3;text-align:right;font-weight:600}
@container (max-width:350px){.headcounts{grid-template-columns:repeat(2,minmax(0,1fr))}.completion-rate{gap:6px}}
@container (max-width:195px){
  .completion-rate{grid-template-columns:1fr;gap:0;margin-top:8px}
  .completion-rate b{grid-column:auto;text-align:left}
}
@media(min-width:1111px){
 .vs-pair{grid-template-columns:minmax(0,1.55fr) minmax(395px,1fr)}
 .player-panel video{flex:1 1 0;height:0;min-height:270px;max-height:none;aspect-ratio:auto}
}
.timeline{container-type:inline-size}
.matrix-panel{margin-top:16px}
.high h3{margin-top:0}
#study-breakdown>.analysis-records{margin-top:16px}
.heat-metrics{--el-border-radius-base:7px;min-height:28px}
.vs-tools .heat-select{display:none;width:116px}
@container (max-width:355px){
 .heat-metrics{display:none}
 .vs-tools .heat-select{display:inline-block}
}
.axis,.matrix{overflow:auto}.axis,.mrow{display:flex;gap:2px;align-items:stretch}
.slice{flex-basis:0;height:72px}.slice span{white-space:nowrap;color:#475569}
.tile,.mrow button,.high button{border:none;cursor:pointer}.tile{width:100%;height:38px;display:block;margin-bottom:6px;border-radius:2px}
.tile.picked,.tile:focus-visible,.mrow>button:focus-visible,.mrow>button:hover{
 outline:2px solid #334155;outline-offset:-2px;box-shadow:inset 0 0 0 3px #fff
}
.tile:hover,.mrow>button:hover{box-shadow:inset 0 0 0 3px #fff,0 0 8px rgba(15,23,42,.18)}
.matrix-note{justify-content:flex-end}.mrow{font-size:12px;text-align:center;height:31px;margin-bottom:2px}.mrow>b{width:155px;flex:none;position:sticky;left:0;background:white;display:flex;justify-content:space-between;align-items:center;padding-right:8px}
.mrow>b button,.high button{background:none;color:#00796f;padding:4px}.mrow>button,.mrow>span{flex:1 0 0;padding:0;border-radius:2px;line-height:32px;color:#475569}
.high{display:grid;grid-template-columns:repeat(auto-fit,minmax(255px,1fr));gap:16px}.high button{display:block;margin:6px 0}
:global(.el-drawer__header.video-trace-header){margin-bottom:0;padding-block:16px 12px;border-bottom:1px solid #dfe7f0}
:global(.el-drawer__body.video-trace-body){padding-block:14px 16px}
.video-trace{display:flex;flex-direction:column;gap:14px;height:100%;font-variant-numeric:tabular-nums}
.video-trace>h2,.video-trace>.el-table,.trace-intervals{flex:none}
.video-trace h2{margin:0;font-size:17px;line-height:24px}
.video-trace h3{margin:0;font-size:14px;font-weight:600;line-height:22px}
.trace-intervals{--metric-columns:3;gap:10px}
.trace-intervals>div{padding:10px 12px}
.range-links{display:flex;align-items:center;flex-wrap:wrap;gap:4px 10px;max-height:100px;overflow:auto;margin-top:4px;color:#536b75;line-height:22px}
.range-links .el-button{margin:0;padding:0;min-height:22px}
.trace-history{display:flex;flex-direction:column;gap:8px;flex:1 0 auto}
/* 让表格的滚动区域按抽屉实际剩余高度计算。 */
.history-space{flex:1 0 168px;min-height:0;container-type:size}
@media(max-height:680px),(max-width:560px){
 .video-trace{gap:10px}
 .trace-intervals>div{padding-block:6px}
 .range-links{max-height:48px}
 .history-space{flex-basis:132px}
}
@media(max-width:560px){
 .trace-intervals{--metric-columns:1;gap:6px}
 .trace-intervals>div{display:grid;grid-template-columns:7em minmax(0,1fr);gap:6px;padding:8px 10px}
 .range-links{margin-top:0}
}
</style>

<script setup lang="ts">
import ContextNote from '../../components/shared/ContextNote.vue'
import RecordToolbar from '../../components/teacher/RecordToolbar.vue'
import { Download, VideoPlay, User, CircleCheck, DataLine, Clock } from '@element-plus/icons-vue'
import ListOverview from '../../components/shared/ListOverview.vue'
import ListEmpty from '../../components/shared/ListEmpty.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'

import { useListTable } from '../../composables/useListTable'
import {computed,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {ElMessage} from 'element-plus'
import {teaching,scopedClasses} from '../../stores/teaching'
import {overview,pct,clock,stamp,download,type Overview,type Params} from '../../api/videoStudy'
import VideoDetail from '../../components/video/VideoDetail.vue'
import CorrelationView from '../../components/video/CorrelationView.vue'
import ChartFrame from '../../components/video/ChartFrame.vue'
import '../../components/video/study.css'
const route=useRoute(),router=useRouter()
const cid=computed(()=>teaching.classId || (scopedClasses.value.length===1?scopedClasses.value[0]?.id:undefined))
const tab=ref('videos'),data=ref<Overview>(),loading=ref(false),error=ref(false),reload=ref(0)
function selectView(view: string) {
  if (view === tab.value) return
  tab.value = view
  chapter.value = node.value = task.value = undefined
  q.value = ''
  dates.value = undefined
}
const body=ref<HTMLElement>()
const q=ref(''),chapter=ref<number>(),node=ref<number>(),page=ref(1),task=ref<number>(),order=ref(''),dates=ref<[Date,Date]>(),days=ref(30)
const key=computed(()=>String(route.query.asset||''))
const taskId=computed(()=>Number(route.query.taskId)||undefined)
const params=computed<Params>(()=>({classId:cid.value!,taskId:taskId.value||task.value,chapterId:chapter.value,nodeId:node.value,
  since:dates.value?.[0]?.getTime(),until:dates.value?.[1]?dates.value[1].getTime()+86400000:undefined}))
const full=ref<Overview>()
watch(tab,()=>{ if(body.value) body.value.scrollTop=0 })
watch(()=>[cid.value,key.value,taskId.value],()=>{
 tab.value=route.query.mode==='analysis'?'analysis':'videos';q.value='';node.value=chapter.value=task.value=undefined;dates.value=undefined;page.value=1;full.value=data.value=undefined
},{immediate:true})
watch(()=>[params.value,key.value,reload.value],async(_,__,cleanup)=>{
 let live=true;cleanup(()=>{live=false})
 error.value=false;page.value=1
 if(!cid.value||key.value){loading.value=false;return}
 loading.value=true
 try{const r=await overview(params.value);if(live){data.value=r;if(!full.value)full.value=r}}
 catch{if(live){error.value=true;data.value=undefined}}finally{if(live)loading.value=false}
},{immediate:true})
const tasks=computed(()=>[...new Map(full.value?.videos.flatMap(v=>v.asset.tasks.map(t=>[t.id,t] as const))).values()])
const nodes=computed(()=>[...new Map(full.value?.videos.flatMap(v=>v.asset.nodes.map(t=>[t.id,t] as const))).values()])
const list=computed(()=>{
 const rows=data.value?.videos.filter(v=>v.asset.title.toLowerCase().includes(q.value.trim().toLowerCase()))||[]
 if(order.value)rows.sort((a,b)=>((a.stats.completion??-1)-(b.stats.completion??-1))*(order.value==='asc'?1:-1))
 return rows
})
function open(asset?:string){router.push({path:'/teacher/video-study',query:{classId:cid.value,asset,taskId:asset?(taskId.value||task.value):undefined}})}
function line(){
 const cutoff=dates.value?.[0]?.getTime()??Date.now()-days.value*86400000
 const end=dates.value?.[1]?.getTime()??Date.now()
 const trend=new Map(data.value?.trend.map(t=>[t.day,t]))
 const series=[]
 const at=new Date(cutoff);at.setHours(0,0,0,0)
 if(!dates.value)at.setDate(at.getDate()+1)
 for(;at.getTime()<=end&&series.length<366;at.setDate(at.getDate()+1)){
  const date=at.getFullYear()+'-'+String(at.getMonth()+1).padStart(2,'0')+'-'+String(at.getDate()).padStart(2,'0')
  series.push(trend.get(date)||{day:date,seconds:0,students:0,sessions:0,completed:0})
 }
 return series
}
const trend=computed(()=>line())
const trendConfig=computed(()=>({
 tooltip:{trigger:'axis' as const},legend:{top:0,right:20,itemWidth:13,textStyle:{fontSize:11}},grid:{left:44,top:55,right:42,bottom:25},
 xAxis:{type:'category' as const,data:trend.value.map(d=>d.day.slice(5))},yAxis:[{type:'value' as const,name:'分钟'},{type:'value' as const,name:'人 / 次',minInterval:1}],
 series:['有效播放','学习人数','会话数','新增完成'].map((name,i)=>({name,type:i?'line' as const:'bar' as const,
  yAxisIndex:i?1:0,symbolSize:4,barMaxWidth:26,data:trend.value.map(t=>[Number((t.seconds/60).toFixed(2)),t.students,t.sessions,t.completed][i]!)}))
}))
const follow=ref(false),studentPage=ref(1),studentText=ref('')
const waiting=computed(()=>data.value?.outstanding.filter(r=>(r.person.number+' '+r.person.name).toLowerCase().includes(studentText.value.trim().toLowerCase()))??[])
watch([studentText,data],()=>studentPage.value=1)
watch(cid,()=>{follow.value=false;studentText.value=''})
const exporting=ref(false)
async function save(){
 if(exporting.value)return
 exporting.value=true
 try{await download(tab.value,{...params.value,keyword:q.value||undefined})}
 catch{ElMessage.error('导出失败，请重试')}finally{exporting.value=false}
}
useListTable(page, list)
</script>
<template>
<main class="study-page" :class="{ 'study-index': cid && !key }">
  <template v-if="!cid">
    <WorkspaceHeading title="视频学习分析" />
    <el-empty description="请在顶部选择教学班" />
  </template>
  <VideoDetail v-else-if="key" :key="cid+key" :params="{classId:cid,asset:key,taskId}" @back="open()"/>
  <template v-else>
    <div class="study-banner">
      <ListOverview v-loading="loading && !!data" title="视频学习分析" inline analytics :stats="[
        {label: !data || data.assigned===data.videos.length ? '视频资源' : '视频 · 已布置 ' + data.assigned, value:data?.videos.length ?? '—', icon:VideoPlay, tone:'blue'},
        {label:'平均完成率', value:pct(data?.meanCompletion), icon:CircleCheck, tone:'success'},
        {label:'平均覆盖率', value:pct(data?.meanCoverage), icon:DataLine, tone:'primary'},
        {label:'人均有效播放', value:data ? clock(data.meanSeconds || 0) : '—', icon:Clock, tone:'warning'},
        {label:'参与 / 班级人数', value:data?.active ?? '—', unit:data ? '/ ' + data.people + ' 人' : '', icon:User, tone:'primary'},
      ]" />
      <div class="analysis-tools">
        <SegmentedControl label="视频学习视图" :model-value="tab" @update:model-value="selectView"
          :options="[{id:'videos',label:'学习概览',short:'概览'}, {id:'chapters',label:'章节统计',short:'章节'}, {id:'analysis',label:'学习行为与成绩',short:'行为与成绩'}]" />
        <el-button v-if="taskId" @click="open()">查看全部任务</el-button>
      </div>
    </div>
    <div ref="body" class="study-body" :aria-busy="loading">
      <div v-if="tab!=='analysis'" class="vs-panel period">
        <el-date-picker v-model="dates" type="daterange" range-separator="至" start-placeholder="全部学习日期" end-placeholder="截止日期" />
        <el-button v-if="tab==='videos'" :disabled="!data || loading" @click="follow=true">未完成明细</el-button>
        <el-button :icon="Download" :disabled="!data || loading" :loading="exporting" @click="save">导出{{tab==='chapters'?'章节统计':'视频统计'}}</el-button>
      </div>
    <el-skeleton v-if="loading && !data" animated :rows="7"/>
    <el-empty v-else-if="error" description="加载视频统计失败"><el-button @click="reload++">重试</el-button></el-empty>
    <template v-else-if="data">
      <CorrelationView v-if="tab==='analysis'" :data="full ?? data"/>
      <template v-else>
        <section v-if="tab==='chapters'" class="vs-panel chapters-panel">
          <h2>章节学习与考核</h2>
          <el-table v-loading="loading" max-height="62vh" scrollbar-always-on :data="data.chapters" empty-text="暂无可统计章节">
            <el-table-column label="章节" prop="title" min-width="210"/>
            <el-table-column label="视频数" prop="videos" width="80"/>
            <el-table-column label="已布置" prop="assigned" width="80"/>
            <el-table-column label="内容覆盖率"><template #default="{row}">{{pct(row.coverage)}}</template></el-table-column>
            <el-table-column label="完成率"><template #default="{row}">{{pct(row.completion)}}</template></el-table-column>
            <el-table-column label="有效播放"><template #default="{row}">{{clock(row.seconds)}}</template></el-table-column>
            <el-table-column label="考核掌握度"><template #default="{row}">{{pct(row.mastery)}}</template></el-table-column>
          </el-table>
        </section>
        <template v-else>
          <ListEmpty v-if="!full?.videos.length && !data.videos.length && !data.chapters.length && !trend.some(t=>t.students)"
            class="no-videos" title="当前范围暂无视频学习记录" />
          <div v-else v-loading="loading" class="vs-pair">
            <section class="vs-panel">
              <div class="vs-head"><h2>学习趋势</h2><SegmentedControl v-model="days" variant="inline" label="趋势周期" v-if="!dates" :options="[{id:7,label:'7 天'},{id:30,label:'30 天'}]" /></div>
              <ChartFrame v-if="trend.some(t=>t.students)" :options="trendConfig"/><el-empty v-else description="这段时间暂无学习记录" :image-size="80"/>
            </section>
            <section class="vs-panel">
              <div class="vs-head"><h2>章节视频完成率</h2><el-button link type="primary" @click="tab='chapters'">查看章节</el-button></div>
              <div class="chapters">
                <div v-for="c in data.chapters" :key="c.title"><div class="vs-head">{{c.title}}<strong>{{pct(c.completion)}}</strong></div><el-progress :percentage="c.completion||0" :show-text="false" color="#168f81"/></div>
                <el-empty v-if="!data.chapters.length" description="未关联视频" :image-size="60"/>
              </div>
            </section>
          </div>
          <section v-if="full?.videos.length || data.videos.length || chapter || node || task" class="vs-panel">
            <div class="vs-head"><h2>视频完成情况</h2><el-popover placement="top-end" trigger="click" :width="290" title="视频统计口径">
                <template #reference><el-button link>统计说明</el-button></template>
                <div>完成率按全班应学人数计算，包含未观看的学生。平均完成率只统计已布置的视频。</div>
                <p>重复观看同一片段不增加覆盖率。人均有效播放按实际播放时间计算。</p>
              </el-popover></div>
            <RecordToolbar compact label="筛选视频" :active="[chapter,node,task].filter(Boolean).length">
              <el-input v-model="q" placeholder="搜索视频名称" clearable style="width:190px" @input="page=1"/>
              <el-select v-model="order" clearable placeholder="完成率排序"><el-option label="完成率从低到高" value="asc"/><el-option label="完成率从高到低" value="desc"/></el-select>
              <template #filters>
                <el-select v-model="chapter" aria-label="章节" clearable placeholder="全部章节"><el-option v-for="c in full?.chapters.filter(c=>c.id)" :key="c.id" :label="c.title" :value="c.id"/></el-select>
                <el-select v-model="node" aria-label="知识点" clearable placeholder="全部知识点"><el-option v-for="n in nodes" :key="n.id" :label="n.name" :value="n.id"/></el-select>
                <el-select v-if="!taskId" v-model="task" aria-label="视频任务" clearable placeholder="全部视频任务"><el-option v-for="t in tasks" :key="t.id" :label="t.title" :value="t.id"/></el-select>
                <el-button @click="chapter=node=task=undefined">重置范围</el-button>
              </template>
            </RecordToolbar>
            <el-table ref="listTable" v-loading="loading" max-height="58vh" scrollbar-always-on :data="list.slice((page-1)*10,page*10)" empty-text="没有匹配的视频">
              <el-table-column label="视频与章节" min-width="200" fixed><template #default="{row}"><b>{{row.asset.title}}</b><small class="vs-sub">{{row.asset.chapter}} · {{clock(row.asset.duration)}}</small></template></el-table-column>
              <el-table-column label="知识点" min-width="135" show-overflow-tooltip><template #default="{row}">{{row.asset.nodes.map((n:{name:string})=>n.name).join('、')||'—'}}</template></el-table-column>
              <el-table-column label="应学" prop="stats.expected" width="60"/>
              <el-table-column label="完成" prop="stats.completed" width="60"/>
              <el-table-column label="学习中" prop="stats.learning" width="72"/>
              <el-table-column label="未开始" prop="stats.untouched" width="72"/>
              <el-table-column label="完成率" width="92"><template #default="{row}"><b>{{pct(row.stats.completion)}}</b></template></el-table-column>
              <el-table-column label="平均覆盖" width="92"><template #default="{row}">{{pct(row.stats.average)}}</template></el-table-column>
              <el-table-column label="人均播放" width="94"><template #default="{row}">{{clock(row.stats.meanSeconds||0)}}</template></el-table-column>
              <el-table-column label="操作" width="112" fixed="right"><template #default="{row}"><el-button link type="primary" @click="open(row.asset.key)">查看热力图</el-button></template></el-table-column>
            </el-table>
            <el-pagination v-model:current-page="page" :total="list.length" :page-size="10" layout="total,prev,pager,next"/>
          </section>
        </template>
      </template>
    </template>
    </div>
  </template>
  <el-dialog class="editor-dialog" v-model="follow" title="未完成明细" width="min(930px,94vw)" append-to-body destroy-on-close>
    <ContextNote>仅统计已布置且时长有效的视频，重复资源只计一次。覆盖率和剩余内容只看未达标视频。</ContextNote>
    <el-input v-model="studentText" clearable placeholder="姓名或学号" style="width:220px;margin:8px 0"/>
    <el-table max-height="54vh" scrollbar-always-on :data="waiting.slice((studentPage-1)*8,studentPage*8)" empty-text="暂无符合条件的记录">
      <el-table-column prop="person.number" label="学号" width="108"/>
      <el-table-column prop="person.name" label="姓名" min-width="92"/>
      <el-table-column prop="count" label="未完成数" width="84"/>
      <el-table-column label="覆盖率" width="92"><template #default="{row}">{{pct(row.coverage)}}</template></el-table-column>
      <el-table-column label="剩余内容" width="92"><template #default="{row}">{{clock(row.remaining)}}</template></el-table-column>
      <el-table-column label="最近学习" min-width="152"><template #default="{row}">{{stamp(row.last)}}</template></el-table-column>
      <el-table-column label="最早截止" min-width="151"><template #default="{row}">{{row.deadline?.replace('T',' ')||'未设置'}}</template></el-table-column>
    </el-table>
    <el-pagination v-model:current-page="studentPage" :total="waiting.length" :page-size="8" layout="total,prev,pager,next"/>
  </el-dialog>
</main>
</template>

<style scoped>
.study-page { container-type:inline-size }
.study-index { display:flex; flex-direction:column; flex:1; min-height:0; gap:14px }
/* 标题和正文为系统滚动条预留同样的空间，切换空表与长列表时保持右边线。 */
.study-banner { display:grid; gap:inherit; overflow:hidden; scrollbar-gutter:stable; flex:none; grid-template-columns:minmax(0,1fr) }
.analysis-tools,.period { display:flex; align-items:center; gap:10px; flex-wrap:wrap; justify-content:space-between; flex:none }
.study-body { flex:1 0 200px; min-width:0; overflow:auto; scrollbar-gutter:stable }
.period { padding:14px 18px; justify-content:flex-end; margin-bottom:12px }
.period :deep(.el-date-editor) { flex:0 1 300px; min-width:0; margin-right:auto }
.period .el-button { margin:0 }
.record-toolbar { margin-bottom:12px }
.chapters-panel h2 { margin-bottom:10px }
@container(max-width:680px) {
  .analysis-tools :deep(.segment-btn) { padding-inline:10px }
  .period :deep(.el-date-editor) { flex-basis:100% }
  .period { padding:12px }
}
@media(max-height:600px) {
  .study-index { gap:8px }
  .period { padding-block:8px }
}
.period .el-button:last-child { min-width:138px }
@container(max-width:475px) {
  .period .el-button { padding-inline:9px; min-width:0 }
  .period .el-button:last-child { min-width:122px }
}
</style>

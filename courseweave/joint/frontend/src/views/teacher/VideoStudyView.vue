<script setup lang="ts">
import '../../components/grades/assessment.css'
import KnowledgeTags from '../../components/KnowledgeTags.vue'
import TablePagination from '../../components/TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { taskTitle } from '../../utils/taskTitle'
import { useListTable } from '../../composables/useListTable'
import {computed,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {ElMessage} from 'element-plus'
import {teaching,scopedClasses} from '../../stores/teaching'
import {overview,pct,clock,stamp,download,type Overview,type Params} from '../../api/videoStudy'
import VideoDetail from '../../components/video/VideoDetail.vue'
import CorrelationView from '../../components/video/CorrelationView.vue'
import ChartFrame from '../../components/ChartFrame.vue'
import '../../components/video/study.css'
const route=useRoute(),router=useRouter()
const cid=computed(()=>teaching.classId || (scopedClasses.value.length===1?scopedClasses.value[0]?.id:undefined))
const tab=ref('videos'),data=ref<Overview>(),loading=ref(false),error=ref(false),reload=ref(0)
const q=ref(''),chapter=ref<number>(),node=ref<number>(),task=ref<number>(),order=ref(''),dates=ref<[Date,Date]>(),days=ref(30)
const key=computed(()=>String(route.query.asset||''))
const taskId=computed(()=>Number(route.query.taskId)||undefined)
const params=computed<Params>(()=>({classId:cid.value!,taskId:taskId.value||task.value,chapterId:chapter.value,nodeId:node.value,
  since:dates.value?.[0]?.getTime(),until:dates.value?.[1]?dates.value[1].getTime()+86400000:undefined}))
const full=ref<Overview>()
watch(()=>[cid.value,key.value,taskId.value],()=>{
 tab.value=route.query.mode==='analysis'?'analysis':'videos';q.value='';node.value=chapter.value=task.value=undefined;dates.value=undefined;full.value=undefined
})
watch(()=>[params.value,key.value,reload.value],async(_,__,cleanup)=>{
 let live=true;cleanup(()=>{live=false})
 data.value=undefined;error.value=false
 if(!cid.value||key.value){loading.value=false;return}
 loading.value=true
 try{const r=await overview(params.value);if(live){data.value=r;if(!full.value)full.value=r}}
 catch{if(live)error.value=true}finally{if(live)loading.value=false}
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
const follow=ref(false),studentText=ref('')
const waiting=computed(()=>data.value?.outstanding.filter(r=>(r.person.number+' '+r.person.name).toLowerCase().includes(studentText.value.trim().toLowerCase()))??[])
const {page,pageSize,visibleRows:videos}=useTablePage(()=>list.value)
const {page:chapterPage,pageSize:chapterSize,visibleRows:chapters}=useTablePage(()=>data.value?.chapters??[])
const {page:studentPage,pageSize:studentSize,visibleRows:students}=useTablePage(()=>waiting.value)
watch(cid,()=>{follow.value=false;studentText.value=''})
const exporting=ref(false)
async function save(){
 if(exporting.value)return
 exporting.value=true
 try{await download(tab.value,{...params.value,keyword:q.value||undefined})}
 catch{ElMessage.error('导出失败，请重试')}finally{exporting.value=false}
}
useListTable(page,pageSize,list,chapterPage,chapterSize)
</script>
<template>
<main class="study-page assessment-scope">
  <el-empty v-if="!cid" description="请在顶部选择教学班"/>
  <VideoDetail v-else-if="key" :key="cid+key" :params="{classId:cid,asset:key,taskId}" @back="open()"/>
  <template v-else>
    <div class="vs-head">
      <div class="study-heading"><h1>视频学习分析</h1></div>
      <div class="vs-tools" v-if="tab!=='analysis'">
        <el-button v-if="taskId" @click="open()">查看全部任务</el-button>
        <el-date-picker v-model="dates" type="daterange" range-separator="至" start-placeholder="全部学习日期" end-placeholder="截止日期" style="max-width:290px"/>
        <el-button v-if="tab==='videos'" :disabled="!data || loading" @click="follow=true">未完成明细</el-button>
        <el-button :disabled="!data || loading" :loading="exporting" @click="save">导出{{tab==='chapters'?'章节统计':'视频统计'}}</el-button>
      </div>
    </div>
    <el-tabs :model-value="tab" @tab-change="(v:string|number)=>{tab=String(v);chapter=node=task=undefined;q='';dates=undefined}">
      <el-tab-pane label="学习概览" name="videos"/><el-tab-pane label="章节统计" name="chapters"/><el-tab-pane label="学习行为与成绩" name="analysis"/>
    </el-tabs>
    <el-skeleton v-if="loading" animated :rows="7"/>
    <el-empty v-else-if="error" description="加载视频统计失败"><el-button @click="reload++">重试</el-button></el-empty>
    <template v-else-if="data">
      <CorrelationView v-if="tab==='analysis'" :data="full ?? data"/>
      <template v-else>
        <div class="analysis-metrics vs-numbers">
          <div><small>视频资源</small><strong>{{data.videos.length}}</strong></div>
          <div><small>参与学习</small><strong>{{data.active}} / {{data.people}}</strong></div>
          <div><small>已布置视频平均完成率</small><strong>{{pct(data.meanCompletion)}}</strong></div>
          <div><small>平均覆盖率</small><strong>{{pct(data.meanCoverage)}}</strong></div>
          <div><small>人均有效播放</small><strong>{{clock(data.meanSeconds||0)}}</strong></div>
        </div>
        <section v-if="tab==='chapters'" class="vs-panel">
          <el-table class="teacher-table" ref="listTable" max-height="54vh" scrollbar-always-on :data="chapters" empty-text="暂无可统计章节">
            <el-table-column label="章节" prop="title" min-width="210"/>
            <el-table-column label="视频数" prop="videos" width="80"/>
            <el-table-column label="已布置" prop="assigned" width="80"/>
            <el-table-column label="内容覆盖率"><template #default="{row}">{{pct(row.coverage)}}</template></el-table-column>
            <el-table-column label="完成率"><template #default="{row}">{{pct(row.completion)}}</template></el-table-column>
            <el-table-column label="有效播放"><template #default="{row}">{{clock(row.seconds)}}</template></el-table-column>
            <el-table-column label="考核掌握度"><template #default="{row}">{{pct(row.mastery)}}</template></el-table-column>
          </el-table>
          <TablePagination v-model:current-page="chapterPage" v-model:page-size="chapterSize" :total="data.chapters.length"/>
        </section>
        <template v-else>
          <div class="vs-pair">
            <section class="vs-panel">
              <div class="vs-head"><h2>学习趋势</h2><el-radio-group v-if="!dates" v-model="days" size="small"><el-radio-button :value="7">7 天</el-radio-button><el-radio-button :value="30">30 天</el-radio-button></el-radio-group></div>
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
          <section class="vs-panel">
            <div class="vs-head"><h2>视频完成情况</h2><el-popover placement="top-end" trigger="click" :width="290" title="视频统计口径">
                <template #reference><el-button link>统计说明</el-button></template>
                <div>完成率按全班应学人数计算，包含未观看的学生。平均完成率只统计已布置的视频。</div>
                <p>重复观看同一片段不增加覆盖率。人均有效播放按实际播放时间计算。</p>
              </el-popover></div>
            <div class="vs-tools">
              <el-input v-model="q" placeholder="搜索视频名称" clearable style="width:190px"/>
              <el-select v-model="chapter" clearable placeholder="全部章节"><el-option v-for="c in full?.chapters.filter(c=>c.id)" :key="c.id" :label="c.title" :value="c.id"/></el-select>
              <el-select v-model="node" clearable placeholder="全部知识点"><el-option v-for="n in nodes" :key="n.id" :label="n.name" :value="n.id"/></el-select>
              <el-select v-if="!taskId" v-model="task" clearable placeholder="全部视频任务"><el-option v-for="t in tasks" :key="t.id" :label="taskTitle(t.title)" :value="t.id"/></el-select>
              <el-select v-model="order" clearable placeholder="完成率排序"><el-option label="完成率从低到高" value="asc"/><el-option label="完成率从高到低" value="desc"/></el-select>
            </div>
            <el-table class="teacher-table" ref="listTable" :max-height="pageSize>10?'72vh':undefined" scrollbar-always-on :data="videos" empty-text="没有匹配的视频">
              <el-table-column label="视频与章节" min-width="200" fixed><template #default="{row}"><b>{{row.asset.title}}</b><small class="vs-sub">{{row.asset.chapter}}　{{clock(row.asset.duration)}}</small></template></el-table-column>
              <el-table-column label="知识点" min-width="200">
                <template #default="{row}"><KnowledgeTags :items="row.asset.nodes.map((n:{name:string})=>n.name)" /></template>
              </el-table-column>
              <el-table-column label="应学" prop="stats.expected" align="center" width="60"/>
              <el-table-column label="完成" prop="stats.completed" align="center" width="60"/>
              <el-table-column label="学习中" prop="stats.learning" align="center" width="72"/>
              <el-table-column label="未开始" prop="stats.untouched" align="center" width="72"/>
              <el-table-column label="完成率" align="center" width="92"><template #default="{row}"><b>{{pct(row.stats.completion)}}</b></template></el-table-column>
              <el-table-column label="平均覆盖" align="center" width="92"><template #default="{row}">{{pct(row.stats.average)}}</template></el-table-column>
              <el-table-column label="人均播放" align="center" width="94"><template #default="{row}">{{clock(row.stats.meanSeconds||0)}}</template></el-table-column>
              <el-table-column label="操作" width="120" align="center" fixed="right"><template #default="{row}"><el-button plain size="small" type="primary" @click="open(row.asset.key)">查看热力图</el-button></template></el-table-column>
            </el-table>
            <TablePagination aria-label="视频完成情况分页" v-model:current-page="page" v-model:page-size="pageSize" :total="list.length"/>
          </section>
        </template>
      </template>
    </template>
  </template>
  <el-dialog v-model="follow" title="未完成明细" width="min(930px,94vw)" append-to-body destroy-on-close>
    <div class="vs-head">
      <el-input v-model="studentText" clearable placeholder="姓名或学号" style="width:220px"/>
      <el-popover trigger="click" placement="top-end" :width="290">
        <template #reference><el-button link>统计说明</el-button></template>
        仅统计已布置且时长有效的视频，同一资源只计一次。覆盖率和剩余内容只计算未达标视频。
      </el-popover>
    </div>
    <el-table class="teacher-table" :key="studentPage+'-'+studentSize" max-height="54vh" scrollbar-always-on :data="students" empty-text="暂无符合条件的记录">
      <el-table-column prop="person.number" label="学号" width="108"/>
      <el-table-column prop="person.name" label="姓名" min-width="92"/>
      <el-table-column prop="count" label="未完成数" width="84"/>
      <el-table-column label="覆盖率" width="92"><template #default="{row}">{{pct(row.coverage)}}</template></el-table-column>
      <el-table-column label="剩余内容" width="92"><template #default="{row}">{{clock(row.remaining)}}</template></el-table-column>
      <el-table-column label="最近学习" min-width="152"><template #default="{row}">{{stamp(row.last)}}</template></el-table-column>
      <el-table-column label="最早截止" min-width="151"><template #default="{row}">{{row.deadline?.replace('T',' ')||'未设置'}}</template></el-table-column>
    </el-table>
    <TablePagination v-model:current-page="studentPage" v-model:page-size="studentSize" :total="waiting.length"/>
  </el-dialog>
</main>
</template>

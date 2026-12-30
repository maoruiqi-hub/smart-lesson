<script setup lang="ts">
import {ref,computed,watch} from 'vue'
import {overview,pct,stamp,clock,type Overview,type Video} from '../../api/videoStudy'
import {useRoute} from 'vue-router'
const route=useRoute()
import StudyPlayer from './StudyPlayer.vue'
const props=defineProps<{classId?:number|null,nodeId?:number,teacher?:boolean}>()
const data=ref<Overview>(),active=ref<Video>(),open=ref(false),failed=ref(false),pending=ref(false)
const page=ref(1),todo=ref(false),reload=ref(0)
const list=computed(()=>[...(data.value?.videos||[])].filter(v=>!todo.value||!v.mine?.complete).sort((a,b)=>b.latest-a.latest))
watch(()=>[props.classId,props.nodeId,reload.value],async(_,__,cleanup)=>{
 let valid=true;cleanup(()=>{valid=false})
 active.value=undefined;open.value=false;data.value=undefined;failed.value=false;page.value=1
 if(!props.classId)return
 pending.value=true
 try{const value=await overview({classId:props.classId,nodeId:props.nodeId});if(valid){
   data.value=value
   if(!props.nodeId&&!props.teacher&&route.query.asset&&reload.value===0){
     const match=value.videos.find(v=>v.asset.key===route.query.asset)
     if(match)play(match)
   }
 }}
 catch{if(valid)failed.value=true}finally{if(valid)pending.value=false}
},{immediate:true})
const nextLesson=computed(()=>list.value.find(v=>v.mine&&!v.mine.complete&&v.asset.duration>0&&v.asset.tasks.length))
function play(v:Video){active.value=v;open.value=true}
</script>
<template>
<section class="my-videos" v-loading="pending">
  <div class="heading"><h3>{{nodeId?'关联视频':'视频学习'}}{{data?' · '+data.videos.length+' 个':''}}</h3>
    <el-checkbox v-if="!teacher&&data?.videos.length" v-model="todo" @change="page=1">只看未完成</el-checkbox></div>
  <el-button v-if="failed" @click="reload++">加载失败，重试</el-button>
  <template v-else-if="data">
    <p v-if="!data.videos.length">暂无可用视频</p>
    <template v-else>
      <p v-if="!nodeId">已完成 {{data.completed}} / {{data.videos.length}}　·　内容覆盖 {{pct(data.meanCoverage)}}　·　有效学习 {{clock(data.meanSeconds||0)}}　·　已布置 {{data.assigned}} 个视频</p>
      <div v-if="!nodeId&&!teacher&&nextLesson" class="next">
        {{nextLesson.asset.chapter}}还有未完成的视频，可从《{{nextLesson.asset.title}}》的首个未观看片段（{{clock(nextLesson.mine?.gaps[0]?.start||0)}}）开始。
        <el-button link type="primary" @click="play(nextLesson)">打开视频</el-button>
      </div>
      <div v-if="!nodeId" class="summary">
        <div><strong>最近学习日 · 有效时长</strong>
          <p v-if="!data.trend.length">暂无学习记录</p>
          <div v-for="d in data.trend.slice(-5)" :key="d.day" class="line">{{d.day.slice(5)}}<el-progress :show-text="false" :percentage="100*d.seconds/Math.max(1,...data.trend.map(t=>t.seconds))"/>{{clock(d.seconds)}}</div>
        </div>
        <div><strong>章节进度与考核掌握度</strong>
          <div v-for="c in data.chapters" :key="c.title" class="line">{{c.title}} <span>已覆盖 {{pct(c.coverage)}}　掌握 {{pct(c.mastery)}}</span></div>
        </div>
      </div>
      <div v-for="v in list.slice((page-1)*6,page*6)" :key="v.asset.key" class="row">
        <div><b>{{v.asset.title}}</b><small>{{v.asset.chapter}} · {{clock(v.asset.duration)}}　{{teacher?'已完成 '+v.stats.completed+' 人':stamp(v.latest)}}</small></div>
        <div>{{teacher?'班级平均':v.mine?.complete?'已完成':v.latest?'学习中':'未开始'}}　{{pct(v.mine?.percent??v.stats.average)}}
          <small v-if="nodeId">片段覆盖 {{pct(v.topics.find(n=>n.id===nodeId)?.coverage)}}　掌握 {{pct(v.topics.find(n=>n.id===nodeId)?.mastery)}}</small>
        </div>
        <router-link v-if="teacher" :to="{path:'/teacher/video-study',query:{asset:v.asset.key,classId}}">学习分析</router-link>
        <el-button v-else link type="primary" @click="play(v)">{{v.latest?'继续学习':'开始学习'}}</el-button>
      </div>
      <p v-if="!list.length">暂无未完成视频</p>
      <el-pagination v-if="list.length>6" v-model:current-page="page" :page-size="6" :total="list.length" layout="prev,pager,next"/>
    </template>
  </template>
  <el-dialog v-model="open" append-to-body destroy-on-close width="min(890px,92vw)" :title="active?.asset.title" @closed="reload++">
    <div style="max-height:75vh;overflow:auto"><StudyPlayer v-if="active&&open" :class-id="classId" :asset="active.asset.key"/></div>
  </el-dialog>
</section>
</template>
<style scoped>
.next{padding:10px 14px;background:#eff8f6;color:#245e5a;border-radius:6px;line-height:1.6}
.my-videos{background:white;border:1px solid #e0e9e9;border-radius:9px;padding:18px 22px;margin:14px 0;font-size:14px;color:#234151;min-height:80px}
h3{margin:0}.heading,.row,.line{display:flex;justify-content:space-between;align-items:center;gap:14px;flex-wrap:wrap}
.line{margin:9px 0;color:#4d6677;font-size:13px}.line .el-progress{flex:1}.row{border-top:1px solid #e5eded;padding:13px 0}
.row>div:first-child{min-width:190px;flex:1}.row small{display:block;color:#617888;margin-top:6px}.summary{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(305px,100%),1fr));gap:28px;margin:18px 0}
.my-videos p{color:#557181}.el-pagination{justify-content:end}.my-videos a{color:#087e77}
</style>

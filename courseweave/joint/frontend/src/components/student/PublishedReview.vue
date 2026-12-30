<script setup lang="ts">
import {onMounted,ref} from 'vue'
import {read,path,type Dimension} from '../../api/grading'
import StudyPlayer from '../video/StudyPlayer.vue'
interface Resource {asset:string;title:string;node?:string;start?:number;end?:number;video?:boolean}
interface Result {
  chapter?:string;weighted?:number;score:number;dimensions?:Dimension[]
  points?:{questionId:number;name:string;score:number;maxScore:number}[]
  coverage?:{name:string;status:string;suggestion:string}[]
  questions?:{questionId:number;knowledgeNodeNames:string[]}[]
  strengths?:string[];issues?:string[];improvements?:string[];resources?:Resource[]
}
const props=defineProps<{tid:number;cid?:number|null}>()
const data=ref<Result>()
const video=ref<Resource>()
const error=ref(false)
const clock=(n=0)=>[Math.floor(n/60),Math.floor(n%60)].map(v=>String(v).padStart(2,'0')).join(':')
async function load(){
  error.value=false
  try{data.value=await read<Result>(path(props.tid)+'/feedback')}
  catch{error.value=true}
}
onMounted(load)
</script>
<template>
  <section v-if="data" class="published">
    <p v-if="data.chapter">所属章节　{{data.chapter}}</p>
    <template v-if="data.dimensions?.length">
      <h3>四维表现</h3>
      <p v-if="data.weighted!==data.score">四维加权为 {{data.weighted}} 分，教师调整后的正式成绩为 {{data.score}} 分。</p>
      <article v-for="d in data.dimensions" :key="d.dimensionName">
        <header><strong>{{d.dimensionName}}</strong><span>权重 {{d.weight}}%</span><b>{{d.score}} / 100</b></header>
        <el-progress :percentage="d.score" :show-text="false"/>
        <p>{{d.reason}} {{d.improvement==='无'?'':d.improvement}}</p>
      </article>
      <p v-if="data.strengths?.length"><b>做得好的地方　</b>{{data.strengths.join(' ')}}</p>
      <p v-if="data.issues?.length"><b>还需改进　</b>{{data.issues.join(' ')}}</p>
      <h3 v-if="data.coverage?.length">本次报告涉及的知识点</h3>
      <p v-for="n in data.coverage" :key="n.name">{{n.name}} · {{n.status}}　{{n.suggestion}}</p>
      <h3 v-if="data.improvements?.length">下一步练习</h3>
      <ol><li v-for="tip in data.improvements" :key="tip">{{tip}}</li></ol>
    </template>
    <h3 v-if="data.points?.length">主观题评分明细</h3>
    <p v-for="a in data.points" :key="a.questionId+a.name">第 {{(data.questions?.findIndex(q=>q.questionId===a.questionId)??0)+1}} 题　{{a.name}}　{{a.score}} / {{a.maxScore}} 分</p>
    <h3 v-if="data.resources?.length">建议复习</h3>
    <div v-for="r in data.resources" :key="r.asset">
      <button v-if="r.video||r.start!=null||r.asset.startsWith('VIDEO:')" @click="video=r">{{r.title}}　{{r.node}} <span v-if="r.start!=null">{{clock(r.start)}} – {{clock(r.end)}}</span></button>
      <router-link v-else :to="{name:'student-resources',query:{resourceId:r.asset.split(':')[1]}}">{{r.title}}</router-link>
    </div>
    <el-dialog v-if="video" :model-value="true" :title="video.title" append-to-body width="min(900px,94vw)" @closed="video=undefined" @close="video=undefined">
      <StudyPlayer :class-id="cid" :asset="video.asset" :start="video.start"/>
    </el-dialog>
  </section>
  <el-button v-else-if="error" link @click="load">重新读取评分明细</el-button>
</template>
<style scoped>
.published{line-height:1.75;font-size:14px;color:#28415b}.published:empty{display:none}
h3{margin:22px 0 8px}article{padding:10px 0;border-bottom:1px solid #e5eaf4}header{display:flex;gap:12px;align-items:baseline;margin-bottom:6px}header span{color:#546679;font-size:13px}header b{margin-left:auto;color:#2955d9;font-variant-numeric:tabular-nums}p{margin:7px 0;overflow-wrap:anywhere}button,a{font:inherit;color:#2955d9;cursor:pointer;background:none;border:none;text-align:left;padding:5px 0;text-decoration:underline;text-underline-offset:4px}
</style>

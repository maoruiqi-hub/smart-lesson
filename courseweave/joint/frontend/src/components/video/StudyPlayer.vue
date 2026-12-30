<script setup lang="ts">
import {ref,computed,watch,nextTick} from 'vue'
import {begin,detail,reporter,videoURL,clock,pct,type Detail,type Progress} from '../../api/videoStudy'
import {recordVideo} from './recorder'
const props=defineProps<{classId?:number|null,asset:string,taskId?:number,start?:number}>()
const emit=defineEmits<{completed:[]}>()
const el=ref<HTMLVideoElement>()
const result=ref<Detail>(),progress=ref<Progress>(),resume=ref(0),state=ref(''),error=ref(''),reload=ref(0),speed=ref(1),position=ref(0)
const asset=computed(()=>result.value?.video.asset)
let recorder:ReturnType<typeof recordVideo>|undefined
watch(()=>[props.classId,props.asset,props.taskId,reload.value],async(_,__,cleanup)=>{
  let live=true
  cleanup(()=>{live=false;recorder?.dispose();recorder=undefined})
  progress.value=undefined;result.value=undefined;error.value='';state.value='正在载入';resume.value=0;position.value=0;speed.value=1
  const cid=props.classId
  if(!cid){error.value='请先选择教学班';return}
  try{
    const data=await detail({classId:cid,asset:props.asset,taskId:props.taskId})
    if(!live)return
    const video=data.video.asset
    if(!video.duration){result.value=data;state.value='时长暂不可用，无法计算覆盖率';return}
    const session=await begin(cid,video,props.taskId)
    if(!live)return
    result.value=data;progress.value=session.progress;state.value='等待播放'
    if(session.position>0.5&&session.position<video.duration-.5)resume.value=session.position
    await nextTick()
    if(!live||!el.value)return
    recorder=recordVideo(el.value,session.session,session.serverTime,video.duration,reporter(cid),
      p=>{if(live){if(p.complete&&!progress.value?.complete)emit('completed');progress.value=p}},s=>{if(live)state.value=s})
  }catch{if(live)error.value='加载学习记录失败，请重试'}
},{immediate:true})
function seek(second:number,play=false){
  if(!el.value)return
  resume.value=0
  el.value.currentTime=second
  if(play)void el.value.play().catch(()=>{state.value='请点击播放'})
}
function rate(v:number){if(el.value)el.value.playbackRate=v}
function sync(){if(el.value)position.value=el.value.currentTime}
function coverage(id:number){
  if(!progress.value)return null
  const ranges=asset.value?.markers.filter(x=>x.nodeId===id).sort((a,b)=>a.start-b.start)||[]
  let end=0,total=0,seen=0
  for(const r of ranges){
    const left=Math.max(r.start,end)
    if(r.end>left){
      total+=r.end-left
      for(const m of progress.value.watched)seen+=Math.max(0,Math.min(m.end,r.end)-Math.max(m.start,left))
    }
    end=Math.max(end,r.end)
  }
  return total?100*seen/total:null
}
</script>

<template>
  <section class="study-player">
    <el-alert v-if="error" :closable="false" type="warning"><span>{{error}}</span>　<el-button link type="primary" @click="reload++">重新加载</el-button></el-alert>
    <template v-else-if="asset&&result">
      <video :key="asset.key" ref="el" controls playsinline preload="metadata" :src="videoURL(asset.url)"
        @loadedmetadata="props.start!=null&&seek(props.start)" @timeupdate="sync" @play="resume=0" @ratechange="speed=el?.playbackRate||1" @error="error='视频无法播放，请检查资源或网络'" />
      <div v-if="resume" class="continue">上次学习至 {{clock(resume)}} <el-button size="small" type="primary" @click="seek(resume,true)">继续播放</el-button><el-button size="small" @click="seek(0,true)">从头播放</el-button></div>
      <div class="controls">
        <span>{{clock(position)}} / {{clock(asset.duration)}}</span>
        <el-select v-model="speed" size="small" style="width:94px" @change="rate">
          <el-option v-for="v in [.5,.75,1,1.25,1.5,2]" :key="v" :label="v+' 倍速'" :value="v" />
        </el-select>
        <span v-if="!state.includes('重试')">{{state}}</span><el-button v-else link type="danger" @click="recorder?.retry()">{{state}}</el-button>
      </div>
      <template v-if="progress">
        <div class="controls">
          <b>已覆盖 {{pct(progress.percent)}} · {{progress.complete?'已完成':progress.covered?'学习中':'未开始'}}</b>
          <span>达标 {{result.video.threshold}}%</span><span>有效播放 {{clock(progress.seconds)}}</span><span>重复 {{clock(progress.repeated)}}</span>
        </div>
        <div class="strip" aria-label="个人视频覆盖时间轴">
          <template v-for="(set,index) in [progress.gaps,progress.watched,progress.repeatedRanges]" :key="index">
            <button v-for="range in set" :key="range.start" type="button" :class="'s'+index"
              :style="{left:100*range.start/asset.duration+'%',width:100*(range.end-range.start)/asset.duration+'%'}"
              :title="['未观看','已观看','重复观看'][index]+' '+clock(range.start)+'–'+clock(range.end)" @click="seek(range.start,true)" />
          </template>
        </div>
        <div class="legend"><span>已观看</span><span>重复观看</span><span>未观看</span>
          <el-button v-if="progress.gaps[0]" link type="primary" @click="seek(progress.gaps[0].start,true)">从首个未观看片段继续</el-button>
        </div>
        <div v-for="n in result.video.topics" :key="n.id" class="node">
          <strong>{{n.name}}</strong>
          <button v-for="m in asset.markers.filter(m=>m.nodeId===n.id)" :key="m.id" type="button" @click="seek(m.start)">{{clock(m.start)}}–{{clock(m.end)}}</button>
          <span>片段覆盖 {{pct(coverage(n.id))}}</span><span>考核掌握 {{pct(n.mastery)}}</span>
        </div>
      </template>
    </template>
    <el-skeleton v-else :rows="4" animated/>
  </section>
</template>
<style scoped>
.study-player{--el-color-primary:#3b6cff;--el-color-primary-dark-2:#2955d9;--el-color-primary-light-3:#547dff;--el-color-primary-light-9:#eff4ff;width:100%;min-width:0;background:white;color:#344156;border-radius:8px;overflow:hidden;text-align:left;font-size:13px}
video{display:block;margin:auto;width:100%;max-height:47vh;aspect-ratio:16/9;background:#10232d;object-fit:contain}
.controls,.legend,.continue,.node{display:flex;align-items:center;gap:12px;flex-wrap:wrap;padding:9px 14px}
.controls span:last-child,.legend .el-button{margin-left:auto}
.controls b,.node button{color:#2955d9}
.continue{background:#eef3ff}
.strip{position:relative;height:15px;margin:2px 14px}
.strip button{position:absolute;top:0;height:100%;border:0;padding:0;cursor:pointer}
.s0{background:#e1e7f1}.s1{background:#8fadff}.s2{background:#315de9}
.legend{font-size:12px;color:#627083}
.legend span:before{content:'';display:inline-block;background:#8fadff;margin-right:5px;width:9px;height:9px}
.legend span+span:before{background:#315de9}.legend span+span+span:before{background:#e1e7f1}
.node{border-top:1px solid #e7edf4}.node button{background:none;border:0;cursor:pointer}.node span{color:#607585}
</style>

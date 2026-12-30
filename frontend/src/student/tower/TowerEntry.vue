<template>
  <template v-if="legacy">
    <button class="legacy-back" @click="legacy=false">返回登塔入口</button>
    <LegacyMap :initial-node="run.selected?.nodeId" />
  </template>
  <div v-else class="ember" :class="scene">
    <div v-if="page!=='report'" class="backdrop" :style="{'--art':`var(--${art})`}" />
    <div class="ember-screen">
      <CampHeader v-if="!immersive && page!=='report'" :game="game" :course-name="courseName" @show="panel=$event">
        <template #leading><button class="link" @click="home">‹　返回营地</button></template>
      </CampHeader>
      <div v-if="loading || error" class="glass quest-panel">
        <h2>{{loading?'正在读取进度…':'暂时无法读取进度'}}</h2>
        <p v-if="error" role="alert">{{error}}</p>
        <button v-if="error" class="btn" @click="load">重新读取</button>
      </div>
      <section v-else-if="page==='history'" class="glass quest-panel ledger">
        <div class="spread"><h1>历次战报</h1><button class="link" @click="exitHistory">{{['profile','progress'].includes(route.query.from)?'返回成长档案':active?'继续本局':'返回登塔入口'}}</button></div>
        <p v-if="!history.items.length">{{history.page===1?'完成一场挑战后，就能在这里逐题回顾。':'这一页没有已结束的挑战。'}}</p>
        <button v-for="r of history.items" :key="r.evaluationId" class="entry" @click="showReport(r)">
          <span><b>{{r.review?'复习 · ':''}}{{r.title}}</b><small>{{r.createdAt?.slice(0,16).replace('T',' ')}}　{{resultName(r)}}</small></span>
          <span>{{r.answeredCount ? `答对 ${r.correctCount} / ${r.answeredCount} 题` : '尚未作答'}}　›</span>
        </button>
        <div class="spread"><button v-if="history.page>1" class="link" @click="showHistory(history.page-1)">上一页</button><button v-if="history.hasNext" class="link" @click="showHistory(history.page+1)">下一页</button></div>
      </section>
      <BattleReport v-else-if="page==='report'" :key="reportId" :run="reportRun" :evaluation-id="reportId"
        :current-run="currentReport ? run : null" @learn="learn" @mistakes="reviewMistakes"
        @home="home" @history="showHistory()" @achievements="openAchievements">
        <StageActions v-if="currentReport" :flow="finish" :busy="busy" @back="leaveResult" @proceed="proceed"/>
        <StageActions v-else :flow="{back:'返回营地',label:active?'继续本局':'返回登塔入口'}" @back="home" @proceed="backMap"/>
      </BattleReport>
      <div v-else-if="!game || (!active && !immersive)" class="glass quest-panel">
        <small>{{courseName}}　·　知识之塔</small>
        <h1>{{active?'继续旧局':run?.status==='completed'?'登顶成功':run?.status==='failed'?'这次旅途结束了':'准备登塔'}}</h1>
        <p v-if="run && active">已完成 {{run.nodes.filter(n=>n.status==='cleared').length}} / {{run.nodes.length}} 处。旧局保留关卡进度，未提交的答案无法恢复。</p>
        <p v-else-if="run">重新开局会恢复 100 点生命，重置金币和道具。你的学习记录与历次战报都会保留。</p>
        <p v-else>每局有 100 点生命。沿着塔图向上挑战，途中可以随时回营地。只有确认开局才会保存进度。</p>
        <p v-if="preview?.adaptive && preview.battles">首关是「{{preview.first}}」，所有人题目相同。<strong class="trial-note">首关新手保护：本关答错不扣血，答完后选择后续难度</strong></p>
        <p v-else-if="preview?.battles">从「{{preview.first || '第一关'}}」出发，本章共 {{preview.battles}} 场挑战，最后一场由守关骑士把守。</p>
        <p v-else-if="preview">{{preview.warnings.length?'这门课暂时没有可用的练习，先去看看课程资料吧。':'当前没有待挑战的关卡。知识图谱中已开放的内容可以随时复习。'}}</p>
        <button v-if="active && run.nodes.length" class="btn" @click="legacy=true">打开旧局地图</button>
        <button v-for="r of run?.pendingRewards" :key="r.nodeId" class="btn" :disabled="busy" @click="openReward(r.nodeId)">查看待领奖励</button>
        <button v-for="opt in reward?.options" :key="opt.optionId" class="btn" :disabled="busy" @click="claim(opt)">{{opt.title}} · {{opt.description}}</button>
        <button v-if="!run?.pendingRewards?.length && preview?.battles!==0" class="primary" :disabled="busy" @click="startOrConfirm">{{active?'归档旧局并开始登塔':'确认登塔'}}</button>
        <button v-if="preview?.battles===0" class="btn" @click="go('resources')">查看课程资料</button>
        <p v-if="notice" role="alert">{{notice}}</p>
        <div class="spread"><button class="link" @click="showHistory()">历次战报</button></div>
      </div>
      <BattleRoom v-else-if="immersive" :run="run" :node="node" :feed="feed" :choosing="page==='event'" :busy="busy" :modal="quickId ? 'knowledge' : panel"  :notice="notice"
        @tutor="mergeTutor" @reload="load" @back="backMap" @pause="panel='pause'" @help="panel='help'" @path="path" @turn="turn" @next="next" @repair="send('repair')"/>
      <RouteMap v-else-if="node" ref="mapView" @difficulty="panel='difficulty'" :run="run" :node="node" :busy="busy"
        @select="selectNode" @open="openRoom" @history="showHistory()" @learn="learn()">
        <template #supply>
          <p v-if="notice" role="status">{{notice}}</p>
        <template v-if="node.roomType==='shop'">
          <p>你有 <b>{{game.gold}}</b> 金币。背包上限：恢复药 {{game.potionCount}} / {{game.maxPotions}} 瓶。</p>
          <button v-for="p in products" :key="p.id" class="entry" :disabled="busy || game.gold < p.price || isProductFull(p)" @click="buyItem(p)">
            <span><b>{{items[p.id]}}（+{{p.power}} 生命，{{p.price}} 金）</b><small>已有 {{game.inventory[p.id] || 0}} 瓶</small></span>
            <span>{{isProductFull(p) ? '背包已满' : game.gold < p.price ? '还差 '+(p.price-game.gold)+' 金' : p.price+' 金 · 购买'}}</span>
          </button>
        </template>
        <template v-else>
          <p>{{rested?'你在这处篝火休息过了，可以坐下来挑一关独立复习。':`当前生命 ${game.hp} / 100。每处篝火只能休息一次，最多恢复 20 点生命。`}}</p>
          <button class="primary" :disabled="busy || game.hp===100 || rested" @click="send('actions',{choice:'rest'})">{{rested?'已休息':game.hp===100?'生命已满':`坐下休息　生命 +${Math.min(20,100-game.hp)}`}}</button>
          <div v-if="reviewableNodes.length" class="review-list">
            <h3>独立复习已通关关卡</h3>
            <small>不扣生命、不重复发金币，完成后同步更新知识点掌握度。</small>
            <button v-for="r in reviewableNodes" :key="r.nodeId" class="entry" :disabled="busy" @click="send('review', { nodeId: r.nodeId })">
              <span><b>{{r.kpName}}</b><small>{{r.roomType==='elite'?'精英复习':'普通复习'}} · {{r.total}} 题</small></span>
              <span>开始复习　›</span>
            </button>
          </div>
          <button class="btn" @click="learn()">查看当前知识点资料</button>
        </template>
        </template>
      </RouteMap>
      <div v-else class="glass quest-panel"><p>本课还没有开放关卡。</p></div>
    </div>
    <CampDialog v-if="panel" :key="panel" :kind="panel" :title="titles[panel]" :game="game" :ended="!active" :busy="busy" @close="closeDialog" @shop="locateShop" @potion="send('actions',{choice:$event})">
      <DifficultyPicker v-if="panel==='difficulty'" :journey="run.journey" :cleared="progress.cleared" :busy="busy" @choose="choice=>send('difficulty',{choice},needsGoal)"/>
      <template v-else-if="panel==='pause'">
        <p>已保存到当前题。查资料或回营地后，仍可从这里继续。</p>
        <button class="primary" @click="panel=''">继续挑战</button>
        <button class="btn" @click="learn()">复习知识点</button><button class="btn" @click="home">回营地</button>
        <button class="link" @click="panel='help'">玩法说明</button>
        <button v-if="b.phase==='answering' && !feed" class="link" @click="panel='abandon'">{{b.review?'结束复习':'撤退'}}</button>
      </template>
      <template v-else-if="confirmText"><p>{{confirmText}}</p><p v-if="notice" role="alert">{{notice}}</p>
        <button class="primary" :disabled="busy" @click="confirm">{{busy?'正在确认…':'确认'}}</button>
        <button class="link" :disabled="busy" @click="closeDialog">取消</button>
      </template>
    </CampDialog>
    <KnowledgeQuickModal v-if="quickId" :course="course" :kp-id="quickId" @close="quickId=''" />
  </div>
</template>
<script setup>
import { computed, ref, onMounted, onBeforeUnmount, defineAsyncComponent, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { courseLabel, getCourseId, getStudentId, clearIdentity } from '../../utils/authContext'
import { handleIntegrationAuthFailure } from '../../integration/guard'
import { destination } from './navigation'
import { unwrap } from '../study/api'
import CampHeader from '../camp/CampHeader.vue'
import CampDialog from '../camp/CampDialog.vue'
import BattleRoom from './BattleRoom.vue'
import BattleReport from './BattleReport.vue'
import StageActions from './StageActions.vue'
import KnowledgeQuickModal from './KnowledgeQuickModal.vue'
import RouteMap from './RouteMap.vue'
import DifficultyPicker from './DifficultyPicker.vue'
import { latestRun,startRoute,getTowerNodeOptions,chooseTowerNodeOption,battleAction,newActionId,battleHistory,previewRoute,archiveLegacy } from './api'
import { items } from './rooms'
import { readRun, campGame, battleProgress, resultName, nextRoom, settlementActions } from './model'
import { feedbackFor } from './turnDraft'
const LegacyMap=defineAsyncComponent(()=>import('../../views/TowerMap.vue'))
const route=useRoute(), router=useRouter(),student=getStudentId(),course=getCourseId(route),courseName=courseLabel(course)
const preview=ref(null),loading=ref(true),busy=ref(false),error=ref(''),notice=ref(''),run=ref(null),legacy=ref(false),reward=ref(),panel=ref(''),page=ref('tower'),selected=ref(''),history=ref({items:[]}),feed=ref(null)
let disposed=false
onBeforeUnmount(()=>{disposed=true})
const active=computed(()=>run.value?.status==='active'),b=computed(()=>run.value?.battle),game=computed(()=>campGame(run.value))
const progress=computed(()=>battleProgress(run.value?.nodes||[]))
const immersive=computed(()=>!loading.value&&!error.value&&(page.value==='battle'||page.value==='event'))
const scene=computed(()=>page.value), art=computed(()=>immersive.value ? node.value?.roomType==='boss'?'boss':'arena' : 'room')
const node=computed(()=>run.value?.nodes.find(n=>n.nodeId===(page.value==='battle'?b.value?.nodeId:selected.value)) || run.value?.selected)
const reportId=computed(()=>route.query.reportId||b.value?.evaluationId)
const reportRun=computed(()=>({runId:route.query.reportId?route.query.runId||run.value?.runId:run.value?.runId,courseCode:course}))
const currentReport=computed(()=>b.value?.phase==='settled' && b.value.evaluationId===reportId.value && reportRun.value.runId===run.value.runId)
const finish=computed(()=>settlementActions(run.value))
const needsGoal=computed(()=>currentReport.value && finish.value?.action==='difficulty')
const quickId=ref(''), mapView=ref()
const rested=computed(()=>b.value?.rested?.includes(node.value?.nodeId)),products=computed(()=>b.value?.products||[])
const reviewableNodes=computed(()=>(run.value?.nodes||[]).filter(n=>n.status==='cleared' && ['battle','elite'].includes(n.roomType)))
const isProductFull=()=>game.value.potionCount >= game.value.maxPotions
const titles={difficulty:'选择登塔难度',legacy:'归档旧局',restart:'开启新局',bag:'角色与背包',help:'玩法手册',pause:'已暂停',direct:'直接迎战',prepare:'先练三题',abandon:'确认撤退'}
const confirmText=computed(()=>({
  legacy:'确认后旧局将归档。学习记录会保留，若新路线无法开启，旧局保持原样。',
  restart:'新局会重置金币、道具与生命，保留你的学习记录和战报。',
  direct:'本关将不再提供备战练习。通过精英战多得 10 金币，失败扣 25 生命但可继续直攻重试。',
  prepare:'三题全对跳关并得 15 金，答对两题获小恢复药（满 3 瓶折算 15 金）。确认后不能改为直攻。',
  abandon:b.value?.review?'结束本次复习，不扣生命。':'撤退会失去 25 点生命并中断连胜。只想暂时离开，可以选择回营地。',
}[panel.value]))
const go=key=>router.push(destination(key,{courseId:course,from:'map'})),home=()=>go('home')
const reportContext=r=>({courseId:course,from:'report',reportId:r.evaluationId,runId:r.runId,nodeId:r.nodeId})
function learn(kpId=node.value?.kpId){
  if(kpId) quickId.value=String(kpId)
}
function openAchievements(){
  router.push(destination('achievements',{courseId:course,from:'report',runId:reportRun.value.runId,reportId:reportId.value}))
}
function reviewMistakes(r){
  const target=destination('mistakes',{courseId:course})
  Object.assign(target.query,reportContext(r),{attempt:r.evaluationId,practice:r.practiceId||undefined})
  router.push(target)
}
function showHistory(index=Number(route.query.page)||1){router.push({name:'TowerMap',query:{courseId:course,from:route.query.from,view:'history',page:index}})}
function exitHistory(){if(['profile','progress'].includes(route.query.from))go(route.query.from);else backMap()}
function showReport(r){router.push({name:'TowerMap',query:{...reportContext(r),from:route.query.from,page:history.value.page}})}
function buyItem(p){if(!isProductFull(p))send('actions',{choice:p.id})}
function locateShop(id){closeDialog();backMap();nextTick(()=>mapView.value?.inspect(id))}
function selectNode(id){selected.value=id;notice.value=''}
function backMap(){
  if(route.query.reportId || route.query.view)return router.replace(destination('map',{courseId:course}))
  page.value='tower';notice.value=''
}
function openRoom(){
  const n=node.value
  notice.value=''
  if(n.roomType==='event' && b.value.strategies?.[n.nodeId])return send('event',{choice:b.value.strategies[n.nodeId]})
  if(n.roomType==='event')page.value=n.roomType
  else send(n.status==='cleared'?'review':'enter')
}
function path(key){if(key==='learn')learn();else {notice.value='';panel.value=key}}
function closeDialog(){if(!busy.value){panel.value='';if(!immersive.value)notice.value=''}}
function confirm(){
  if(panel.value==='restart'||panel.value==='legacy')return start()
  if(panel.value==='direct'||panel.value==='prepare')return send('event',{choice:panel.value==='direct'?'rush':'drill'})
  send(panel.value)
}
watch(scene,()=>nextTick(()=>window.scrollTo(0,0)))
function accept(data,target={}){
  run.value=readRun(data,course,target)
  selected.value=run.value?.selected?.nodeId
  panel.value='';notice.value='';page.value='tower';feed.value=null
  if(!b.value)return
  if(b.value.resumedLegacy)ElMessage.info('已恢复到旧版关卡。未提交的题目需要重新作答。')
  if(b.value.phase!=='map' && (active.value || b.value.phase==='settled')){
    const feedback=feedbackFor(student,run.value)
    if(b.value.phase==='settled'){
      feedback.clear()
      page.value='report'
    }else{
      feed.value=feedback.read(b.value)
      page.value='battle'
    }
  }
}
async function load(){
  loading.value=true;error.value=''
  try{
    const data=await unwrap(latestRun(student,course))
    if(disposed)return
    accept(data,route.query)
    if(route.query.view==='history'){
      history.value=await unwrap(battleHistory(student,course,Math.max(1,Number(route.query.page)||1)))
      page.value='history'
    }else if(route.query.reportId && reportRun.value.runId)page.value='report'
    else if(route.query.view==='encounter' && b.value?.phase==='map' && node.value?.roomType==='event' &&
      node.value.nodeId===nextRoom(run.value)?.nodeId && !b.value.strategies?.[node.value.nodeId])page.value='event'
    else if(route.query.view==='difficulty' && needsGoal.value)panel.value='difficulty'
    else if(route.query.view==='route' && needsGoal.value)page.value='tower'
    else if(page.value==='tower' && (!game.value || !active.value))preview.value=await unwrap(previewRoute(student,course,route.query.kpId)).catch(()=>null)
    else if(route.query.kpId && route.query.kpId!==node.value?.kpId)ElMessage.info('这个知识点不在当前路线，已回到本局进度。')
  } catch(e){
    error.value='请检查网络后重新读取，或回营地切换课程。'
    if(!disposed && (e.code===401||e.response?.status===401) && student===getStudentId()){
      if(handleIntegrationAuthFailure(route))return
      clearIdentity();router.replace({name:'Login',query:{redirect:route.fullPath}})
    }
  } finally{loading.value=false}
}
async function perform(fn){
  if(busy.value||student!==getStudentId())return
  busy.value=true;notice.value=''
  try{await fn()}
  catch(e){
    if(disposed)return
    const text=e.isAxiosError?'未收到确认，正在重新读取进度。':e.message
    if(e.progressChanged||e.isAxiosError||[404,409].includes(e.code)||/进度有变化|恢复存档/.test(text))await load()
    notice.value=text;ElMessage.warning(text)
  }finally{busy.value=false}
}
function startOrConfirm(){if(active.value)panel.value='legacy';else start()}
function start(){return perform(async()=>{
  const data=await unwrap(panel.value==='legacy'?archiveLegacy(student,run.value):startRoute(student,course,route.query.kpId))
  if(route.query.reportId || route.query.view==='history'|| route.query.runId)return router.replace(destination('map',{courseId:course}))
  accept(data)
})}
function turn(extra){feedbackFor(student,run.value).mark(b.value);send('turns',{...extra,turnIndex:b.value.turnIndex,questionId:b.value.question.questionId})}
function next(){feedbackFor(student,run.value).clear();feed.value=null;notice.value=''}
function leaveResult(){
  if(busy.value || !finish.value)return
  // The first route is created only after a difficulty choice. Keep its settled
  // revision while reading the map so a refresh never rerolls the trial.
  if(needsGoal.value)return router.replace({name:'TowerMap',query:{courseId:course,view:'route'}})
  if(['advance','retry'].includes(finish.value.action))return send('dismiss')
  feedbackFor(student,run.value).clear()
  return home()
}
function proceed(){
  if(busy.value || !finish.value)return
  switch(finish.value.action){
    case 'difficulty': panel.value='difficulty';return
    case 'restart': panel.value='restart';return
    case 'map': return send('dismiss')
    case 'advance':
    case 'retry': return send('dismiss',{},true)
  }
}
function postAction(source,op,target,extra={}){
  const prior=source.battle
  const action={actionId:newActionId(),revision:prior.revision,nodeId:target,evaluationId:prior.evaluationId,packId:prior.packId,...extra}
  return unwrap(battleAction(student,source,op,action))
}
// Continue only from the map revision just committed by this tab. Do not pick
// a strategy for the player or skip their next room if another tab moved on.
async function advanceFromMap(revision){
  const data=await unwrap(latestRun(student,course))
  if(disposed || student!==getStudentId())return
  if(!data || data.runId!==run.value.runId || data.status!=='active' || data.battle?.phase!=='map' || data.battle.revision!==revision)return load()
  const room=nextRoom(data)
  if(!room)return accept(data)
  const choice=data.battle.strategies?.[room.nodeId]
  const encounter=room.roomType==='event'
  const linked=route.query.reportId || route.query.nodeId || route.query.kpId || route.query.view
  if(encounter && !choice){
    if(linked)return router.replace({name:'TowerMap',query:{courseId:course,runId:data.runId,nodeId:room.nodeId,view:'encounter'}})
    accept(data)
    selectNode(room.nodeId)
    page.value='event'
    return
  }
  const battle=await postAction(data,encounter?'event':'enter',room.nodeId,encounter?{choice}:{})
  if(disposed)return
  if(linked)return router.replace(destination('map',{courseId:course}))
  accept({...data,battle,currentNodeId:room.nodeId})
}
function mergeTutor({coins,revision,tutorRewarded}) {
  // Only the wallet and draft version can change. Keep the live turn and feedback intact.
  Object.assign(b.value,{coins,revision,tutorRewarded})
}
function send(op,extra={},advance=false){return perform(async()=>{
  const prior=b.value
  let target=extra.nodeId || node.value?.nodeId || run.value.currentNodeId
  if (op==='difficulty') target=needsGoal.value?prior.nodeId:nextRoom(run.value)?.nodeId
  else if (['turns','abandon','dismiss','repair'].includes(op)) target=prior.nodeId
  const reply=await postAction(run.value,op,target,extra)
  if(disposed)return
  if(advance && reply.phase==='map'){
    // A failed follow-up request must restore the committed map, never replay settlement.
    try{return await advanceFromMap(reply.revision)}
    catch(e){e.progressChanged=true;throw e}
  }
  panel.value=''
  if(op==='actions'){
    run.value.battle=reply
    notice.value=extra.choice.startsWith('use')||extra.choice==='rest'?`生命 +${reply.life-prior.life}`:`已放入背包 · ${items[extra.choice]}`
    if(extra.choice.startsWith('use'))ElMessage.success(notice.value)
    return
  }
  if(['dismiss','difficulty'].includes(op) && (route.query.reportId || route.query.nodeId || route.query.kpId || route.query.view)){return router.replace(destination('map',{courseId:course}))}
  if(reply.phase==='map'||reply.phase==='settled'){
    // Fetch committed room states (including chapter changes) before offering another move.
    try{accept(await unwrap(latestRun(student,course)))}catch{await load()}
  }else{
    run.value.battle=reply
    feed.value=op==='turns'?feedbackFor(student,run.value).read(reply):null
    page.value='battle'
  }
})}
function openReward(id){return perform(async()=>{reward.value=await unwrap(getTowerNodeOptions(student,run.value.runId,id))})}
function claim(option){return perform(async()=>{
  const {runId,nodeId}=reward.value
  await unwrap(chooseTowerNodeOption(student,runId,nodeId,option.optionId,'legacy-'+option.optionId))
  reward.value=null;await load()
})}
// A goal save in another tab replaces future node IDs, never the live question.
let routeChanged=false
function syncMap(){
  if(routeChanged && !document.hidden && !busy.value && page.value==='tower' && b.value?.phase==='map'){
    routeChanged=false
    load()
  }
}
function onGoalChange(event){
  if(event.key!=='tower.goal.changed' || !event.newValue)return
  try{
    const [owner,code]=JSON.parse(event.newValue)
    if(owner===student && String(code)===String(course)){
      routeChanged=true
      syncMap()
    }
  }catch { /* Ignore unrelated or obsolete storage values. */ }
}
watch([busy,page],syncMap)
onMounted(()=>{
  window.addEventListener('storage',onGoalChange)
  document.addEventListener('visibilitychange',syncMap)
  load()
})
onBeforeUnmount(()=>{
  window.removeEventListener('storage',onGoalChange)
  document.removeEventListener('visibilitychange',syncMap)
})
</script>
<style scoped>
.legacy-back{width:100%;padding:12px;cursor:pointer;color:#ead6ac;background:#182324;border:0}
.review-list{display:flex;flex-direction:column;gap:8px;padding-top:10px;border-top:1px solid rgba(235,198,126,.28)}
.review-list h3{margin:0;font-size:15px;color:#f8dfa5}
</style>
<style scoped>
.trial-note {display:block;margin-top:12px;padding:12px;color:#ffe999;background:#613813;border:1px solid #d0974a;border-radius:8px}
</style>

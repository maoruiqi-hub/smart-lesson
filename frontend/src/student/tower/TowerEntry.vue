<template>
  <template v-if="legacy">
    <button class="legacy-back" @click="legacy=false">返回登塔入口</button>
    <LegacyMap :initial-node="run.selected?.nodeId" />
  </template>
  <div v-else class="ember" :class="scene">
    <div class="backdrop" :style="{'--art':`var(--${art})`}" />
    <div class="ember-screen">
      <CampHeader v-if="!immersive" :game="game" :course-name="courseName" @show="panel=$event"/>
      <div v-if="loading || error" class="glass quest-panel">
        <h2>{{loading?'正在读取进度…':'暂时无法读取进度'}}</h2>
        <p v-if="error" role="alert">{{error}}</p>
        <button v-if="error" class="btn" @click="load">重新读取</button><button class="link" @click="home">回营地</button>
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
      <BattleReport v-else-if="page==='report'" :run="reportRun" :evaluation-id="reportId" @home="home" @learn="learn" @mistakes="reviewMistakes">
        <p v-if="currentReport && !active">{{run.status==='failed'?'生命已耗尽，本局结束。':'你已登顶！'}} 本章通过 {{progress.cleared}} / {{progress.required.length}} 场挑战。重新开局会保留学习记录和战报。</p>
        <div class="spread report-links">
          <button class="link" @click="showHistory()">历次战报</button>
          <button v-if="!currentReport" class="btn" @click="backMap">{{active?'继续本局':'返回登塔入口'}}</button>
          <button v-else-if="active" class="primary" :disabled="busy" @click="send('dismiss')">{{game.nextSection?'前往下一章':'返回塔图'}}</button>
          <button v-else class="primary" :disabled="busy" @click="panel='restart'">{{run.status==='failed'?'重新挑战':'开启新局'}}</button>
        </div>
      </BattleReport>
      <!-- The last graded answer still belongs to the battle even after the server closes the run. -->
      <div v-else-if="!game || (!active && !immersive)" class="glass quest-panel">
        <small>{{courseName}}　·　知识之塔</small>
        <h1>{{active?'继续旧局':run?.status==='completed'?'登顶成功':run?.status==='failed'?'这次旅途结束了':'准备登塔'}}</h1>
        <p v-if="run && active">已完成 {{run.nodes.filter(n=>n.status==='cleared').length}} / {{run.nodes.length}} 处。旧局保留关卡进度，未提交的答案无法恢复。</p>
        <p v-else-if="run">重新开局会恢复 100 点生命，重置金币和道具。你的学习记录与历次战报都会保留。</p>
        <p v-else>每局有 100 点生命。沿着塔图向上挑战，途中可以随时回营地。只有确认开局才会保存进度。</p>
        <p v-if="preview?.battles">从「{{preview.first || '第一关'}}」出发，本章共 {{preview.battles}} 场挑战，最后一场由守关骑士把守。</p>
        <p v-else-if="preview">{{preview.warnings.length?'这门课暂时没有可用的练习，先去看看课程资料吧。':'当前没有待挑战的关卡。知识图谱中已开放的内容可以随时复习。'}}</p>
        <button v-if="active && run.nodes.length" class="btn" @click="legacy=true">打开旧局地图</button>
        <button v-for="r of run?.pendingRewards" :key="r.nodeId" class="btn" :disabled="busy" @click="openReward(r.nodeId)">查看待领奖励</button>
        <button v-for="opt in reward?.options" :key="opt.optionId" class="btn" :disabled="busy" @click="claim(opt)">{{opt.title}} · {{opt.description}}</button>
        <button v-if="!run?.pendingRewards?.length && preview?.battles!==0" class="primary" :disabled="busy" @click="startOrConfirm">{{active?'归档旧局并开始登塔':'确认登塔'}}</button>
        <button v-if="preview?.battles===0" class="btn" @click="go('resources')">查看课程资料</button>
        <p v-if="notice" role="alert">{{notice}}</p>
        <div class="spread"><button class="link" @click="home">回营地</button><button class="link" @click="go('graph')">知识图谱</button><button class="link" @click="showHistory()">历次战报</button></div>
      </div>
      <BattleRoom v-else-if="immersive" :run="run" :node="node" :feed="feed" :choosing="page==='event'" :busy="busy" :modal="panel" :notice="notice"
        @back="page='tower'" @pause="panel='pause'" @help="panel='help'" @path="path" @turn="turn" @next="next" @repair="send('repair')" />
      <div v-else-if="page==='shop' || page==='rest'" class="glass quest-panel supply-panel">
        <div class="spread"><h1>{{page==='shop'?'旅人书店':'林间篝火'}}</h1><button class="link" @click="backMap">返回塔图</button></div>
        <template v-if="page==='shop'">
          <p>你有 {{game.gold}} 金币。护盾在答题时使用，恢复药可以在背包里喝下。</p>
          <button v-for="p in products" :key="p.id" class="entry" :disabled="busy||game.gold<p.price" @click="selectItem(p)">
            <span><b>{{items[p.id]}}</b><small>{{p.power?`抵挡 ${p.power} 点伤害`:'恢复 20 生命'}}　已有 {{game.inventory[p.id==='weak'?'light':p.id]||0}}</small></span>
            <span>{{game.gold<p.price?'还差 '+(p.price-game.gold):p.price}} 金</span>
          </button>
        </template>
        <template v-else>
          <p>{{rested?'你在这处篝火休息过了，可以坐下来翻一翻笔记。':`当前生命 ${game.hp} / 100。每处篝火只能休息一次，最多恢复 20 点生命。`}}</p>
          <button class="primary" :disabled="busy || game.hp===100 || rested" @click="send('actions',{choice:'rest'})">{{rested?'已休息':game.hp===100?'生命已满':`坐下休息　生命 +${Math.min(20,100-game.hp)}`}}</button>
          <button class="btn" @click="learn()">复习本关知识点</button>
        </template>
      </div>
      <RouteMap v-else-if="node" :run="run" :node="node" :busy="busy" @select="selectNode" @open="openRoom" @history="showHistory()" @home="home" @learn="learn()" />
      <div v-else class="glass quest-panel"><p>本课还没有开放关卡。</p><button class="btn" @click="home">回营地</button></div>
      <CampDock v-if="!immersive" :context="dockContext"/>
    </div>
    <CampDialog v-if="panel" :key="panel" :kind="panel" :title="titles[panel]" :game="game" :ended="!active" :busy="busy" @close="closeDialog" @shop="locateShop" @potion="send('actions',{choice:'use'})">
      <template v-if="panel==='pause'">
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
  </div>
</template>
<script setup>
import { computed, ref, onMounted, onBeforeUnmount, defineAsyncComponent, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { courseLabel, getCourseId, getStudentId, clearIdentity } from '../../utils/authContext'
import { destination } from './navigation'
import { unwrap } from '../study/api'
import CampHeader from '../camp/CampHeader.vue'
import CampDialog from '../camp/CampDialog.vue'
import CampDock from '../camp/CampDock.vue'
import BattleRoom from './BattleRoom.vue'
import BattleReport from './BattleReport.vue'
import RouteMap from './RouteMap.vue'
import { latestRun,startRoute,getTowerNodeOptions,chooseTowerNodeOption,battleAction,newActionId,battleHistory,previewRoute,archiveLegacy } from './api'
import { items } from './rooms'
import { readRun, campGame, battleProgress, resultName } from './model'
import { feedbackFor } from './turnDraft'
const LegacyMap=defineAsyncComponent(()=>import('../../views/TowerMap.vue'))
const route=useRoute(), router=useRouter(),student=getStudentId(),course=getCourseId(route),courseName=courseLabel(course)
const preview=ref(null),loading=ref(true),busy=ref(false),error=ref(''),notice=ref(''),run=ref(null),legacy=ref(false),reward=ref(),panel=ref(''),page=ref('tower'),selected=ref(''),history=ref({items:[]}),item=ref(null),feed=ref(null)
let disposed=false
onBeforeUnmount(()=>{disposed=true})
const active=computed(()=>run.value?.status==='active'),b=computed(()=>run.value?.battle),game=computed(()=>campGame(run.value))
const progress=computed(()=>battleProgress(run.value?.nodes||[]))
const immersive=computed(()=>!loading.value&&!error.value&&(page.value==='battle'||page.value==='event'))
const scene=computed(()=>page.value), art=computed(()=>immersive.value ? node.value?.roomType==='boss'?'boss':'arena' : page.value==='shop'?'shop':'room')
const node=computed(()=>run.value?.nodes.find(n=>n.nodeId===(page.value==='battle'?b.value?.nodeId:selected.value)) || run.value?.selected)
const reportId=computed(()=>route.query.reportId||b.value?.evaluationId)
const reportRun=computed(()=>({runId:route.query.reportId?route.query.runId||run.value?.runId:run.value?.runId,courseCode:course}))
const currentReport=computed(()=>b.value?.phase==='settled' && b.value.evaluationId===reportId.value && reportRun.value.runId===run.value.runId)
const dockContext=computed(()=>({courseId:course,runId:run.value?.runId,nodeId:node.value?.nodeId,from:'map'}))
const rested=computed(()=>b.value?.rested?.includes(node.value?.nodeId)),products=computed(()=>b.value?.products||[])
const titles={legacy:'归档旧局',restart:'开启新局',bag:'角色与背包',help:'玩法手册',pause:'已暂停',direct:'直接迎战',prepare:'先练三题',abandon:'确认撤退',buy:'确认购买',enter:'准备挑战',review:'复习本关',retry:'重试精英战'}
const confirmText=computed(()=>({
  legacy:'确认后旧局将归档。学习记录会保留，若新路线无法开启，旧局保持原样。',
  restart:'新局会重置金币、道具与生命，保留你的学习记录和战报。',
  direct:'本关将不再提供备战练习。通过精英战多得 10 金币，失败后可重试。',
  prepare:'三题全对直接过关，答对两题获得一张本场可用的备战盾。确认后不能改为直攻。',
  abandon:b.value?.review?'结束本次复习，不扣生命。':'撤退会失去 25 点生命并中断连胜。只想暂时离开，可以选择回营地。',
  buy:item.value && game.value ? `购买一份${items[item.value.id]}，花费 ${item.value.price} 金币。余额 ${game.value.gold-item.value.price} 金币，购买后共有 ${1+(game.value.inventory[item.value.id==='weak'?'light':item.value.id]||0)} 份。`:'',
  enter:`${node.value?.roomType==='boss'?'章节首领':node.value?.kpName} · ${node.value?.total} 题。初始体力 30，${node.value?.roomType==='boss'?'必须击败首领才能通过。':'答完且存活即可过关。'}`,
  review:'复习只更新学习记录，不改变生命、道具和金币。',
  retry:'沿用上次选择，重新迎战守书鸮。上次的备战盾不会重复发放。',
}[panel.value]))
const go=key=>router.push(destination(key,{courseId:course,from:'map'})),home=()=>go('home')
const reportContext=r=>({courseId:course,from:'report',reportId:r.evaluationId,runId:r.runId,nodeId:r.nodeId})
function learn(kpId=node.value.kpId,report){
  const ctx=report?reportContext(report):dockContext.value
  router.push({name:'KnowledgePointDetail',params:{knowledgePointId:kpId},query:{...ctx,kpId}})
}
function reviewMistakes(r){
  const target=destination('mistakes',{courseId:course})
  Object.assign(target.query,reportContext(r),{attempt:r.evaluationId,practice:r.practiceId||undefined})
  router.push(target)
}
function showHistory(index=Number(route.query.page)||1){router.push({name:'TowerMap',query:{courseId:course,from:route.query.from,view:'history',page:index}})}
function exitHistory(){if(['profile','progress'].includes(route.query.from))go(route.query.from);else backMap()}
function showReport(r){router.push({name:'TowerMap',query:{...reportContext(r),from:route.query.from,page:history.value.page}})}
function selectItem(p){item.value=p;panel.value='buy'}
function locateShop(id){closeDialog();backMap();selectNode(id)}
function selectNode(id){selected.value=id;notice.value=''}
function backMap(){
  if(route.query.reportId || route.query.view==='history')return router.replace(destination('map',{courseId:course}))
  page.value='tower';notice.value=''
}
function openRoom(){
  const n=node.value
  notice.value=''
  if(n.roomType==='event' && b.value.strategies?.[n.nodeId])panel.value='retry'
  else if(n.optional || n.roomType==='event')page.value=n.roomType
  else panel.value=n.status==='cleared'?'review':'enter'
}
function path(key){if(key==='learn')learn();else {notice.value='';panel.value=key}}
function closeDialog(){if(!busy.value){panel.value='';if(!immersive.value)notice.value=''}}
function confirm(){
  if(panel.value==='restart'||panel.value==='legacy')return start()
  if(panel.value==='direct'||panel.value==='prepare'||panel.value==='retry')return send('event',{choice:panel.value==='retry'?b.value.strategies[node.value.nodeId]:panel.value==='direct'?'rush':'drill'})
  if(panel.value==='buy')return send('actions',{choice:item.value.id})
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
    feed.value=feedbackFor(student,run.value).read(b.value)
    page.value=feed.value||b.value.phase!=='settled'?'battle':'report'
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
    else if(page.value==='tower' && (!game.value || !active.value))preview.value=await unwrap(previewRoute(student,course,route.query.kpId)).catch(()=>null)
    else if(route.query.kpId && route.query.kpId!==node.value?.kpId)ElMessage.info('这个知识点不在当前路线，已回到本局进度。')
  } catch(e){
    error.value='请检查网络后重新读取，或回营地切换课程。'
    if(!disposed && (e.code===401||e.response?.status===401) && student===getStudentId()){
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
    if(e.progressChanged||e.isAxiosError||/进度有变化|恢复存档/.test(text))await load()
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
function next(){feedbackFor(student,run.value).clear();feed.value=null;page.value=b.value.phase==='settled'?'report':'battle';notice.value=''}
function send(op,extra={}){return perform(async()=>{
  const prior=b.value, target= ['turns','abandon','dismiss','repair'].includes(op)?prior.nodeId:node.value?.nodeId||run.value.currentNodeId
  const action={actionId:newActionId(),revision:prior.revision,nodeId:target,evaluationId:prior.evaluationId,packId:prior.packId,...extra}
  const reply=await unwrap(battleAction(student,run.value,op,action))
  if(disposed)return
  panel.value=''
  if(op==='actions'){
    run.value.battle=reply
    ElMessage.success(extra.choice==='use'||extra.choice==='rest'?`生命 +${reply.life-prior.life}`:`已放入背包 · ${items[extra.choice]}`);return
  }
  if(op==='dismiss' && (route.query.reportId || route.query.nodeId || route.query.kpId)){return router.replace(destination('map',{courseId:course}))}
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
onMounted(load)
</script>
<style scoped>
.legacy-back{width:100%;padding:12px;cursor:pointer;color:#ead6ac;background:#182324;border:0}
</style>

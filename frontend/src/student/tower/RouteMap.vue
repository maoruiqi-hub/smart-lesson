<template>
  <section class="atlas">
    <header>
      <div><small>{{ courseName }}　/　学院试炼</small><h1>探索路线</h1></div>
      <GameStatus :life="state.life" :coins="state.coins" />
      <span class="progress">必经战　{{ cleared }} / {{ required.length }}</span>
      <button class="bag" :disabled="busy" @click="bag.open()">背包 · {{ inventory }}</button>
      <button :disabled="busy" @click="emit('refresh')">刷新</button>
      <router-link v-if="!busy" class="exit" :to="destination('home',runContext)">返回平台</router-link>
    </header>
    <GameModal ref="bag" title="试炼背包" :busy="busy" @close="warning='';message=''">
      <GameStatus :life="state.life" :coins="state.coins" />
      <p>{{ stock }}　·　连胜 {{ state.winStreak }}</p>
      <p>恢复道具 × {{ state.potions }}　每次恢复 20 生命值，上限 100。</p>
      <p v-if="message && !entered" role="status">{{ message }}</p>
      <p v-if="warning && !entered" class="message" role="alert">{{ warning }}</p>
      <template #actions>
        <button class="primary" :disabled="busy || !state.potions || state.life>=100" @click="supply('use',supplyPoint)">使用恢复道具</button>
        <button :disabled="busy" @click="bag.close()">返回地图</button>
      </template>
    </GameModal>
    <p class="notice message" v-if="notice || run.warnings.length || run.remaining.length">
      {{ notice }} {{ run.warnings.join(' · ') }}
      <span v-if="run.remaining.length">后续目标：{{ run.remaining.join('、') }}</span>
    </p>
    <div class="workspace">
      <div class="scroll" ref="scroll">
        <div class="canvas" :style="{width:width+'px',height:height+'px'}">
          <svg :width="width" :height="height" aria-hidden="true">
            <path v-for="edge in run.edges" :key="edge.fromNodeId+edge.toNodeId" :d="line(edge)"
              :class="{branch:edge.kind==='optional',lit:edge.toNodeId===selected.nodeId || edge.fromNodeId===selected.nodeId}" />
          </svg>
          <button v-for="n in run.nodes" :key="n.nodeId" :data-node="n.nodeId"
            :class="['pin',n.status,{chosen:selected.nodeId===n.nodeId}]" :aria-pressed="selected.nodeId===n.nodeId"
            :style="{left:xy[n.nodeId].x+'px',top:xy[n.nodeId].y+'px'}" @click="preview(n)">
            <img v-if="monsters[n.roomType]" :src="monsters[n.roomType].src" alt="" />
            <component v-else :is="icons[n.roomType]" />
            <span><small>{{ labels[n.roomType] }} · {{ states[n.status] }}</small>
              <b>{{ title(n) }}</b></span>
          </button>
        </div>
      </div>
      <article class="panel" aria-live="polite">
        <button class="locate" :disabled="busy" @click="locate(selected)">定位节点</button>
        <small v-if="selected.nodeId===run.selected.nodeId && $route.query.kpId===selected.kpId">推荐目标 · </small>
        <small>{{ entered ? '已进入房间' : '节点预览' }}　/　{{ labels[selected.roomType] }}</small>
        <h2>{{ title(selected) }}</h2>
        <p>{{ selected.reason }}{{ selected.optional ? '，不影响通关' : '' }}</p>
        <p v-if="selected.roomType==='event'">绑定精英 · {{ lookup[selected.boundEliteId]?.kpName }}。三题全对跳过精英，答对两题得盾，直攻通关额外获得 10 金币。</p>
        <p v-if="selected.roomType==='shop'">出售护盾和恢复生命值的道具。</p>
        <p v-if="selected.roomType==='rest'">可恢复一次生命值，也可反复复习。</p>
        <p v-if="canReview">独立复习只记录学习结果，不消耗资源，不发放奖励。</p>
        <p v-else-if="selected.enemyHp">预计 {{ selected.total }} 题 · 敌方血量 {{ selected.enemyHp }}<br>答错伤害 12 · 基础 {{ gold[selected.roomType] }} 金币<br>击败额外获得 5 金币</p>
        <p v-if="selected.roomType!=='boss' && !selected.optional">掌握度　{{ selected.mastery == null ? '暂无记录' : selected.mastery+'%' }}</p>
        <template v-if="selected.missing.length">
          <small>尚需完成 · 点击定位</small>
          <button class="dep" v-for="id in selected.missing" :key="id" @click="locate(lookup[id])">
            {{ labels[lookup[id].roomType] }} · {{ title(lookup[id]) }} ↗
          </button>
        </template>
        <p v-if="warning && !entered" class="message" role="alert">{{ warning }}</p>
        <GameModal v-if="entered" ref="modal" :busy="busy" :title="labels[selected.roomType] + (!selected.optional && selected.kpName ? ' · '+selected.kpName : '')" @close="entered=false;message='';warning=''">
          <template v-if="selected.roomType==='event'">
            <p>专项全对可跳过本场精英战，答对两题获得一张护盾。</p>
            <p>直接挑战并通关，额外获得 10 金币。</p>
          </template>
          <template v-else>
            <GameStatus :life="state.life" :coins="state.coins" />
            <template v-if="selected.roomType==='shop'">
              <p>{{ stock }}　·　恢复道具 × {{ state.potions }}</p>
              <button v-for="item in state.products" :key="item.id" class="product"
                :disabled="busy || state.coins<item.price" @click="supply(item.id,selected)">
                <span>{{ names[item.id] }} · {{ item.power ? '抵消 '+item.power+' 伤害' : '生命 +20' }}</span>
                <b>{{ item.price }} 金币{{ state.coins<item.price ? ' · 不足' : '' }}</b>
              </button>
              <small v-if="!message">购买后放入背包，恢复道具可在地图上使用。</small>
            </template>
            <template v-else>
              <button class="primary enter" :disabled="busy || rested || state.life>=100" @click="supply('rest',selected)">
                {{ rested ? '此处已恢复' : state.life>=100 ? '生命值已满' : '休息 · 生命 +20' }}
              </button>
              <p>独立复习 · 不消耗资源，不发奖励</p>
              <button class="product" v-for="room in reviews" :disabled="busy" :key="room.nodeId" @click="review(room)">
                复习 · {{ title(room) }}<span>{{ labels[room.roomType] }} ›</span>
              </button>
            </template>
            <small v-if="message" role="status">{{ message }}</small>
          </template>
          <p v-if="warning" class="message" role="alert">{{ warning }}</p>
          <template #actions>
            <template v-if="selected.roomType==='event'">
              <button class="primary" :disabled="busy" @click="practice">{{ receipt ? '使用专项结果' : run.battle.externalDrill ? '前往平台专项' : '三题专项' }}</button>
              <button :disabled="busy" @click="begin('rush')">直接挑战</button>
            </template>
            <button :disabled="busy" @click="modal.close()">返回地图</button>
          </template>
        </GameModal>
        <button v-if="canReview" class="primary enter" :disabled="busy" @click="review(selected)">独立复习</button>
        <button v-else class="primary enter" :disabled="busy || !['available','failed'].includes(selected.status)" @click="visit">
          {{ busy ? '正在核对进度…' : selected.status==='available' ? '确认进入' : states[selected.status] }}
        </button>
      </article>
    </div>
  </section>
</template>

<script setup>
import { monsters } from './monsters'
import GameModal from './GameModal.vue'
import GameStatus from './GameStatus.vue'
import { ref, onMounted, onBeforeUnmount, nextTick, computed } from 'vue'
import { Reading, Trophy, MagicStick, Sunny, ShoppingBag, Lightning } from '@element-plus/icons-vue'
import { getStudentId } from '../../utils/authContext'
import { useRoute, useRouter } from 'vue-router'
import { battleAction, newActionId, visitRoom } from './api'
import { battleProgress } from './model'
import { destination } from './navigation'

const props = defineProps({run:Object,courseName:String,notice:String})
const emit = defineEmits(['refresh'])
const {run} = props
const state = ref(run.battle)
const names = {weak:'弱盾',strong:'强盾',potion:'恢复道具'}
const bag = ref(null)
const message = ref('')
const inventory = computed(()=>Object.keys(state.value.shields).length + state.value.potions)
const stock = computed(()=>{
  const powers=Object.values(state.value.shields)
  return '弱盾 × '+powers.filter(n=>n===8).length+'　强盾 × '+powers.filter(n=>n===12).length
})
const runContext = {courseId:run.courseCode}
const student = getStudentId()
const labels = {battle:'普通战',elite:'精英战',event:'事件房',rest:'休息点',shop:'商店',boss:'最终 Boss'}
const icons = {battle:Reading,elite:Lightning,event:MagicStick,rest:Sunny,shop:ShoppingBag,boss:Trophy}
const states = {locked:'未解锁',available:'可进入',failed:'重试',cleared:'已通关',disabled:'暂不可用'}
const gold = {battle:10,elite:15,boss:20}
const title = n => n.optional ? labels[n.roomType] : n.roomType==='boss' ? '本段综合试炼' : n.kpName
const { required, cleared } = battleProgress(run.nodes)
const lookup = Object.fromEntries(run.nodes.map(n=>[n.nodeId,n]))
const route = useRoute()
const router = useRouter()
const returned = run.nodes.find(n => n.boundEliteId && n.boundEliteId===route.query.nodeId && route.query.runId===run.runId && route.query.attemptId && n.status!=='cleared')
const selected = ref(returned || run.selected)
const reviews = required.filter(n=>n.status==='cleared' && ['battle','elite'].includes(n.roomType))
const canReview = computed(()=>reviews.some(n=>n.nodeId===selected.value.nodeId))
const rested = computed(()=>state.value.rested.includes(selected.value.nodeId))
let pendingSupply
const supplyPoint = lookup[run.currentNodeId] || run.nodes[0]
async function supply(choice,room) {
  if (!room || busy.value || student!==getStudentId()) return
  busy.value=true
  warning.value=message.value=''
  const before=state.value
  try {
    if (pendingSupply?.choice!==choice || pendingSupply?.nodeId!==room.nodeId ||
        pendingSupply?.revision!==before.revision) {
      pendingSupply={actionId:newActionId(),revision:before.revision,nodeId:room.nodeId,choice}
    }
    const {data}=await battleAction(student,run,'actions',pendingSupply)
    pendingSupply=null
    if (data.code!==200) { warning.value=data.msg; return }
    state.value=data.data
    message.value=names[choice] ? names[choice]+'已放入背包' : '已恢复 '+(data.data.life-before.life)+' 点生命值'
  } catch (e) {
    if (e.progressChanged || e.response?.status===409) emit('refresh')
    else warning.value='未收到确认，请联网后重试，或刷新地图核对库存。'
  } finally { busy.value=false }
}
const review = room => begin('review',room)
const receipt = computed(()=>returned && selected.value.nodeId===returned.nodeId ? route.query.attemptId : null)
function practice() {
  if (!run.battle.externalDrill || receipt.value) return begin('drill')
  router.push(destination('drill',{ courseId:run.courseCode,runId:run.runId,nodeId:selected.value.boundEliteId,kpId:selected.value.kpId,from:'map' }))
}
async function begin(choice,room=selected.value) {
  if (busy.value || student!==getStudentId()) return
  busy.value=true
  warning.value=''
  const event=room.roomType==='event'
  try {
    const {data}=await battleAction(student,run,choice==='review'?'review':event?'event':'enter',{
      actionId:newActionId(),revision:state.value.revision,nodeId:room.nodeId,
      choice,attemptId:choice==='drill'?receipt.value:null
    })
    if (data.code!==200) { warning.value=data.msg; return }
    emit('refresh')
  } catch (e) {
    if (e.response?.status===409) warning.value='进度或专项凭证已变化，请刷新地图核对。'
    else emit('refresh')
  }
  finally { busy.value=false }
}
const scroll = ref(null)
const entered = ref(false)
const modal = ref(null)
const busy = ref(false)
const warning = ref('')
const rows = Math.max(...run.nodes.map(n=>n.row))
const width = Math.max(440,Math.max(...run.nodes.map(n=>n.col))*216+28)
const height = rows*132+24
const xy = {}
for (const n of run.nodes) {
  const count = run.nodes.filter(other=>other.row===n.row).length
  xy[n.nodeId] = {x:width/2+(n.col-(count+1)/2)*216,y:(rows-n.row)*132+78}
}
function line(edge) {
  const a = xy[edge.fromNodeId], b = xy[edge.toNodeId]
  const y = (a.y+b.y)/2
  return 'M '+a.x+' '+a.y+' C '+a.x+' '+y+' '+b.x+' '+y+' '+b.x+' '+b.y
}
function preview(node) {
  if (busy.value) return
  selected.value = node
  entered.value = false
  warning.value = ''
}
function locate(node) {
  preview(node)
  center(node)
}
function center(node) {
  const el = scroll.value
  if (!el) return
  const pos = xy[node.nodeId]
  el.scrollTo({left:pos.x-el.clientWidth/2,top:pos.y-el.clientHeight/2})
}
let viewport
onMounted(()=>{
  center(selected.value)
  viewport = new ResizeObserver(()=>center(selected.value))
  viewport.observe(scroll.value)
})
onBeforeUnmount(()=>viewport?.disconnect())
async function visit() {
  if (selected.value.enemyHp) return begin()
  if (busy.value || student!==getStudentId()) return
  busy.value = true
  try {
    const {data} = await visitRoom(student,run.courseCode,run.runId,selected.value.nodeId)
    if (data.code!==200 || data.data?.currentNodeId!==selected.value.nodeId) throw new Error()
    entered.value = true
    await nextTick()
    modal.value?.open()
  } catch (e) {
    warning.value = e.response?.status===409 ? '前置条件或题库已变化，请刷新地图或返回平台查看学习资源。' : '未能确认入场，请刷新核对进度。'
  } finally { busy.value = false }
}
</script>

<style scoped>
.atlas{height:100%;display:flex;flex-direction:column}
header,.workspace,.pin{display:flex;align-items:center;gap:14px}
header{padding:12px 3%;white-space:nowrap}
header div{margin-right:auto;min-width:0;overflow:hidden;text-overflow:ellipsis}
h1,h2,p{margin:4px 0 14px}h1{font-size:22px;margin:0}small{color:#486e85}
.workspace{min-height:0;flex:1;align-items:stretch;padding:0 3% 18px}
.scroll{flex:1;overflow:auto;min-width:0;scrollbar-color:#27688888 transparent}
.canvas{margin:auto;position:relative}
path{fill:none;stroke:#35688a;stroke-width:4;filter:drop-shadow(0 0 2px white)}
.branch{stroke-dasharray:6 6}.lit{stroke:#154f79;stroke-width:5}
.pin{position:absolute;transform:translate(-50%,-50%);width:194px;height:74px;text-align:left;justify-content:flex-start;padding:6px 9px;gap:9px;background:#fffef7f5;border:2px solid #b39253;border-radius:40px 12px 12px 40px;box-shadow:0 4px 0 #927644,0 8px 14px #15374c44}
.pin img,.pin svg{width:52px;height:52px;object-fit:contain;flex:none;filter:drop-shadow(0 2px 2px #22436528)}
.pin svg{background:linear-gradient(#397c9a,#184778);color:#ffdf9b;border:2px solid #e5c383;border-radius:50%;padding:10px}
.pin.locked img{filter:grayscale(.7)}.pin span{min-width:0}.pin small{white-space:nowrap;font-size:12px}.pin b{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.locked{background:#e9f0f6f5;color:#50697c;border-color:#a0b5bd;box-shadow:0 3px 0 #81989d,0 6px 12px #18406735}.cleared{background:#d6f6e6}.chosen{outline:3px solid #fff9d8;outline-offset:2px;background:#164f79;color:white;box-shadow:0 0 0 7px #20517e,0 10px 22px #10386477}.chosen small{color:#ffe292}
article.panel{align-self:center;max-height:100%;padding:24px;width:320px}
.dep,.enter{display:block;width:100%;margin-top:10px}
.notice{padding:6px 3%;margin:0;max-height:15vh;overflow:auto}
@media(max-width:960px),(max-height:520px){
  header{padding:4px 2%;font-size:14px;gap:8px}
  header small{display:none}header button,header .exit{padding:6px 10px}
  h1{font-size:18px}.workspace{padding:4px 6px;gap:5px}
  article.panel{width:260px;padding:14px;font-size:14px}
}
@media(max-width:740px){.progress{display:none}}
@media(max-width:585px){header div{display:none}header{justify-content:space-between;gap:3px;font-size:12px}}
.product{width:100%;justify-content:space-between;gap:10px;margin-bottom:8px}
.product b{white-space:nowrap}
.locate{float:right;min-height:32px;font-size:13px;padding:4px 10px}
@media(max-height:490px){dialog p{margin:3px 0}.product{margin-bottom:3px;padding:5px 10px}}
</style>

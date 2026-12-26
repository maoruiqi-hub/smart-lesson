<template>
  <section class="route-stage" aria-label="登塔路线图">
    <div class="act-header">
      <div>
        <span class="kicker">{{ run.journey ? placement ? '第一关' : `${modeNames[run.journey.difficulty]} · 第 ${battleNumber(run)} 关` : `第 ${run.section || 1} 章` }}</span>
        <h1>{{ placement ? '首关试炼' : '登塔路线' }}</h1>
      </div>
      <div class="route-tools">
        <button v-if="run.journey?.difficulty" :disabled="busy" @click="emit('difficulty')">切换难度 ›</button>
        <button v-if="!placement" @click="locate">定位当前关</button>
        <button @click="emit('history')">历次战报</button>
      </div>
    </div>
    <div class="map-stage">
      <div ref="scroll" class="route-scroll" tabindex="0" aria-label="上下滚动查看路线">
        <div class="route-map" :style="{'--rows':board.rows,'--cols':board.columns}">
          <svg class="paths" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
            <path v-if="placement" d="M46 70 C46 49,62 51,56 30"/>
            <path v-for="e in board.edges" :key="e.key" :d="e.d" :class="{active:e.active,done:e.done,optional:e.optional}"/>
          </svg>
          <button v-if="awaitingChoice" class="future" :disabled="busy" @click="emit('difficulty')">
            <img :src="mapLegendIcons.unknown" alt=""/><span>选择难度</span>
          </button>
          <div v-else-if="placement" class="future" aria-hidden="true">
            <img :src="mapLegendIcons.unknown" alt=""/><span>首关后选择难度</span>
          </div>
          <button v-for="m in board.markers" :key="m.nodeId" type="button"
            :aria-label="`${label(m)}，${title(m)}，${stateText[m.status]}`" :aria-pressed="m.nodeId===picked"
            :title="`${title(m)} · ${stateText[m.status]}`" :data-node="m.nodeId"
            class="route-node" :class="[m.status,m.roomType,{selected:m.nodeId===picked}]"
            :style="{left:m.x+'%',top:m.y+'%'}" @click="emit('select',m.nodeId)">
            <img :src="icons[m.roomType] || mapLegendIcons.unknown" class="node-icon" alt=""/>
            <strong>{{m.status==='cleared'?'✓ ':''}}{{label(m)}}</strong>
          </button>
        </div>
      </div>
    </div>
    <aside class="node-panel" aria-label="关卡详情" aria-live="polite">
      <div class="topline"><span class="kicker">{{ label(marker) }}</span><span>{{stateText[node.status]}}</span></div>
      <h2>{{ node.roomType==='event'?node.kpName:title(node) }}</h2>
      <p>{{ description }}</p>
      <dl v-if="awaitingChoice" class="intel-list">
        <div><dt>答对题数</dt><dd>{{ run.battle.correctCount }} / {{ run.battle.answeredCount }}</dd></div>
        <div><dt>当前金币</dt><dd>{{ run.battle.coins }}</dd></div>
      </dl>
      <dl v-else-if="fight?.enemyHp && !node.missing.length" class="intel-list">
        <div v-if="node.roomType!=='boss' && node.mastery!=null"><dt>出发时掌握度</dt><dd>{{ node.mastery }}%</dd></div>
        <div><dt>{{node.roomType==='event'?'直攻题量':'题量'}}</dt><dd>{{fight.total}} 题</dd></div>
        <div><dt>敌方生命</dt><dd>{{fight.enemyHp}}</dd></div>
        <div v-if="node.status!=='cleared'"><dt>预计金币</dt><dd>{{ reward }}</dd></div>
        <div v-if="node.status!=='cleared' && !placement"><dt>护盾</dt><dd>每场限用 1 张</dd></div>
      </dl>
      <div v-if="node.missing.length" class="prereqs">
        <button v-for="id of node.missing" :key="id" @click="emit('select',board.resolve(id))">先去 {{ title(byId[id]) }} ›</button>
      </div>
      <button v-if="awaitingChoice" class="spire-button" :disabled="busy" @click="emit('difficulty')">选择登塔难度</button>
      <button v-else-if="node.status==='locked' || (node.status==='cleared' && !node.enemyHp)" class="spire-button" @click="locate">定位下一关</button>
      <button v-else class="spire-button" :disabled="busy" @click="emit('open')">{{ action }}</button>
      <button v-if="node.kpId && !node.optional && node.roomType!=='boss'" class="learn" @click="emit('learn')">查看知识点 ›</button>
      <small v-if="branchChoice">两条路线都要通过，可以任选一边先走。</small>
      <details v-if="run.warnings?.length"><summary>路线说明</summary><small v-for="msg in run.warnings" :key="msg">{{msg}}<br></small></details>
    </aside>
  </section>
</template>
<script setup>
import { computed, ref, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { mapLegendIcons, referenceTokenIcons } from '../../data/gameAssetManifest'
import { battleNumber, modeNames, nextRoom } from './model'
import { roomTitle } from './rooms'
import { routeBoard } from './routeBoard'
const props = defineProps({ run: Object, node: Object, busy: Boolean })
const emit = defineEmits(['select', 'history', 'learn', 'open', 'difficulty'])
const scroll = ref()
const icons = {battle:mapLegendIcons.enemy,elite:mapLegendIcons.elite,boss:referenceTokenIcons.bossHeartFlame,
  event:mapLegendIcons.elite,rest:mapLegendIcons.rest,shop:mapLegendIcons.merchant,diagnosis:referenceTokenIcons.magicOrb}
const stateText = {available:'可进入',failed:'可重试',locked:'未开放',cleared:'已通过'}
const board = computed(()=>routeBoard(props.run))
const picked = computed(()=>board.value.resolve(props.node.nodeId))
const marker = computed(()=>board.value.markers.find(m=>m.nodeId===picked.value))
const placement = computed(()=>props.run.journey?.difficulty==='')
const awaitingChoice = computed(()=>placement.value && props.run.battle.phase==='settled' && props.run.battle.outcome!=='failed')
const byId = computed(()=>Object.fromEntries(props.run.nodes.map(n=>[n.nodeId,n])))
const fight = computed(()=>byId.value[props.node.boundEliteId] || props.node)
const label = n => props.run.journey && n.level===1 ? '第 1 关 · 试炼' : n.level ? `第 ${n.level} 关 · ${n.roomType==='event'?'精英战':roomTitle[n.roomType]}` : roomTitle[n.roomType]
const title = n => n.optional ? roomTitle[n.roomType] : n.roomType==='boss'?'守关骑士':n.kpName
const reward = computed(()=>{
  if (fight.value.roomType==='boss') return '25 金'
  if (fight.value.roomType!=='elite') return '10–15 金'
  if (strategy.value==='rush') return '25–30 金'
  return strategy.value==='drill' ? '15–20 金' : '15–30 金'
})
const branchChoice = computed(()=>props.run.nodes.filter(n=>!n.optional && n.row===props.node.row && ['available','failed'].includes(n.status)).length>1)
const strategy = computed(()=>props.run.battle.strategies?.[props.node.nodeId])
const action = computed(()=>{
  const n=props.node
  if (n.status==='cleared') return '复习本关'
  if (n.roomType==='event') return strategy.value?'重试精英战':'选择打法'
  return n.optional?'进入'+roomTitle[n.roomType]:'进入挑战'
})
const description = computed(()=>{
  const n=props.node
  if (awaitingChoice.value) return '首关已完成。选好难度后，从第二关继续。'
  if (placement.value) return '大家从同一组题出发。答错不扣体力，答完后选择登塔难度。'
  if (n.status==='failed' && props.run.journey && !strategy.value) return '可以重试本关，也可以切换难度。已消耗的生命和道具不会返还。'
  if (n.missing.length) return '通过前面的关卡后，这里就会开放。'
  if (n.status==='cleared') return n.enemyHp?'复习会更新学习记录，不消耗道具，也不重复发放奖励。':'此处已经完成。'
  if (strategy.value==='drill') return '已完成备战。重试时直接进入精英战，不重复发放护盾。'
  if (strategy.value==='rush') return '已选择直攻。首次通过额外获得 10 金币，失败后可重试。'
  return {
    event:n.total>=3?'备战三题，全对直接过关，答对两题获得通用强盾。直接迎战可多得 10 金币。':'可以先看资料，再直接迎战。',
    rest:'恢复 20 生命。也能复习已通过的关卡。每处篝火只能恢复一次。',
    shop:'用金币购买轻盾、强盾或恢复药。',
    boss:'综合本局知识，答完所有题并击败守关骑士。',
  }[n.roomType] || '答错扣 12 体力。答完所有题且体力大于零即可过关。'
})
function locate(){
  emit('select',nextRoom(props.run)?.nodeId || props.run.currentNodeId)
  nextTick(centerSelection)
}
function centerSelection(){
  const root=scroll.value, el=root?.querySelector('[aria-pressed=true]')
  if (!el) return
  root.scrollTop=el.offsetTop-root.clientHeight*.56
  root.scrollLeft=el.offsetLeft-root.clientWidth/2
}
let observer
onMounted(()=>{
  centerSelection()
  if(typeof ResizeObserver==='undefined')return
  observer=new ResizeObserver(centerSelection)
  observer.observe(scroll.value)
})
onBeforeUnmount(()=>observer?.disconnect())
watch(picked,()=>{
  const root=scroll.value, el=root?.querySelector('[aria-pressed=true]')
  if (el && (el.offsetTop-root.scrollTop<54 || el.offsetTop-root.scrollTop>root.clientHeight-54)) centerSelection()
},{flush:'post'})
</script>
<style scoped>
.route-stage {
  flex:1; position:relative; display:grid; grid-template-columns:24% 52% 24%; align-items:center;
  min-height:530px; color:#f8edcf; background:linear-gradient(180deg,#06080c26,#06080c42),var(--map) center/100% 100% no-repeat;
}
.act-header {align-self:start;display:grid;justify-items:start;gap:22px;padding:clamp(24px,3vw,56px);text-shadow:0 2px 8px #000}
.act-header h1,.node-panel h2 {margin:4px 0 0;font:700 clamp(27px,2.5vw,42px)/1.35 var(--serif);color:#ffeac4}
.kicker {color:#e9bb74;font-size:14px;font-weight:600;letter-spacing:.1em}
.route-tools {display:grid;justify-items:start;gap:4px}
.route-stage button:not(.route-node):not(.spire-button){color:#f1d5a0;font-size:15px;text-shadow:0 1px 4px #140900}
.route-stage button:hover:enabled {color:#fff4d8;filter:brightness(1.15)}
.route-stage button:focus-visible,.route-scroll:focus-visible {outline:2px solid #dfab53;outline-offset:3px}
.map-stage {position:relative;align-self:stretch;min-width:0}
.route-scroll {position:absolute;inset:7% 1% 8%;overflow:auto;scrollbar-width:thin;scrollbar-color:#68431b73 transparent;overscroll-behavior:contain}
.route-map {position:relative;height:max(100%,calc(var(--rows) * 103px + 36px));min-width:calc(var(--cols) * 108px)}
.paths {position:absolute;inset:0;width:100%;height:100%;pointer-events:none}
.paths path {fill:none;stroke:#513114ab;stroke-width:2.5;stroke-dasharray:5 6;vector-effect:non-scaling-stroke;stroke-linecap:round}
.paths .active {stroke:#59250f;stroke-width:3.5}.paths .done {stroke-dasharray:none;stroke:#354b36}.paths .optional {stroke-dasharray:2 7;stroke-width:2.5}
.route-stage .route-node,.future {position:absolute;display:grid;justify-items:center;align-content:center;gap:0;width:108px;min-height:92px;transform:translate(-50%,-50%);background:none;isolation:isolate}
.route-node:before {content:'';position:absolute;inset:0;z-index:-1;background:radial-gradient(ellipse,#ecc892 7%,#dfb578b3 40%,transparent 70%);opacity:0}
.route-node.selected:before,.route-node.available:before,.route-node.failed:before {opacity:1}
.node-icon,.future img {width:63px;height:63px;object-fit:contain;filter:drop-shadow(0 3px 4px #3a1d0d60);transition:transform .18s ease-out}
.route-node.boss .node-icon {width:75px;height:75px}
.route-node.locked .node-icon,.future img {filter:grayscale(1) sepia(.35);opacity:.56}
.route-node.selected .node-icon,.route-node:hover .node-icon {transform:translateY(-3px) scale(1.08);opacity:1;filter:drop-shadow(0 2px 3px #fff1b9)}
.route-node strong,.future span {color:#342210;line-height:1.5;background:#e1bd86cc;border-radius:3px;font-size:13px;padding:1px 6px;white-space:nowrap;font-weight:700}
.route-node.selected strong {background:#642e1d;color:#ffebbd;box-shadow:0 1px 5px #28140877}
.route-node.cleared:not(.selected) strong {color:#f3e6bb;background:#3e513b}
.future {left:56%;top:30%}.future img{width:48px;height:48px}
.node-panel {display:grid;gap:13px;position:relative;z-index:1;margin:20px 8% 20px -5%;padding:clamp(16px,1.55vw,32px);border:1px solid #e8b85c61;border-radius:8px;background:linear-gradient(180deg,#4b2319eb,#100e0ef5);box-shadow:0 20px 46px #0006;backdrop-filter:blur(8px);overflow-wrap:anywhere}
.node-panel h2 {font-size:clamp(24px,2vw,32px);margin:0}.node-panel p {margin:0;color:#dec8a4;font-size:15px;line-height:1.7}
.topline,.intel-list div {display:flex;align-items:center;justify-content:space-between;gap:6px;font-size:14px;color:#e5ca9d}
.intel-list {display:grid;gap:6px;margin:0}.intel-list div {padding:7px 10px;background:#ffffff12;border-radius:5px}.intel-list dd {margin:0;font-weight:600;color:#fff4d4}
.node-panel .spire-button {min-height:46px;width:100%;border:1px solid #da9a4d;border-radius:5px;color:#fff5d6;background:linear-gradient(180deg,#b75b28,#73301f);font-weight:700;letter-spacing:.08em}
.node-panel .learn {min-height:32px}.prereqs{display:grid}.node-panel small{color:#e5ca9d}.node-panel summary {cursor:pointer}
@media(min-width:951px) and (max-width:1170px){.node-panel{margin-left:-12%;margin-right:5%;gap:9px}.act-header{padding:24px}.route-scroll{right:6%}}
@media(max-width:950px){
  .route-stage {grid-template-columns:1fr;align-content:start;gap:10px;padding:12px 4vw 22px;background:#100f0e;min-height:0}
  .act-header {display:flex;justify-content:space-between;align-items:center;gap:8px;padding:0;flex-wrap:wrap}
  .act-header h1{display:none}.act-header .kicker{letter-spacing:0}.route-tools{display:flex;gap:18px;flex-wrap:wrap}
  .map-stage {height:clamp(300px,46dvh,500px);background:var(--map) center/176% 100% no-repeat}
  .route-scroll{inset:7% 6% 8%}.route-map{height:max(100%,calc(var(--rows) * 95px + 30px))}
  .node-panel {margin:0;gap:9px}.intel-list{grid-template-columns:1fr 1fr}.node-panel .learn {min-height:32px}
}
@media(max-width:570px){
  .route-stage{gap:6px;padding:6px 3vw 14px}.act-header{gap:0}.route-stage button:not(.route-node):not(.spire-button){font-size:14px;min-height:34px}
  .route-tools{justify-content:space-between;width:100%;gap:6px}
  .map-stage{height:clamp(245px,36dvh,335px)}.node-panel{padding:13px}.node-panel p,.intel-list div{font-size:13px}.intel-list div {padding:5px 7px}
  .node-icon,.future img{width:49px;height:49px}.route-node.boss .node-icon{width:58px;height:58px}.route-node strong,.future span{font-size:12px}
  .route-stage .route-node,.future{min-height:72px;width:96px}.route-map{height:max(100%,calc(var(--rows) * 80px + 18px))}
}
@media(prefers-reduced-motion:reduce){.node-icon{transition:none}}
.route-stage button.future {display:flex;flex-direction:column;gap:4px}
.route-stage button.future img {opacity:1;filter:none}
</style>

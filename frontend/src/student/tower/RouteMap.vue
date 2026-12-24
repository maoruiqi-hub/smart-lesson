<template>
  <section class="atlas">
    <div class="rotate">请旋转设备，横屏探索地图</div>
    <header>
      <div><small>{{ courseName }}　/　学院试炼</small><h1>探索路线</h1></div>
      <span>必经战　{{ cleared }} / {{ required.length }}</span>
      <button @click="locate(selected)">定位节点</button>
      <button @click="emit('refresh')">刷新</button>
    </header>
    <p class="notice" v-if="notice || run.warnings.length || run.remaining.length">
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
            <component :is="icons[n.roomType]" />
            <span><small>{{ labels[n.roomType] }} · {{ states[n.status] }}</small>
              <b>{{ title(n) }}</b></span>
          </button>
        </div>
      </div>
      <article aria-live="polite">
        <small v-if="selected.nodeId===run.selected.nodeId && $route.query.kpId===selected.kpId">推荐目标 · </small>
        <small>{{ entered ? '已进入房间' : '节点预览' }}　/　{{ labels[selected.roomType] }}</small>
        <h2>{{ title(selected) }}</h2>
        <p>{{ selected.reason }}{{ selected.optional ? '，不影响通关' : '' }}</p>
        <p v-if="selected.roomType==='event'">绑定精英 · {{ lookup[selected.boundEliteId]?.kpName }}。三题全对跳过精英，答对两题得盾，直攻通关额外获得 10 金币。</p>
        <p v-if="selected.roomType==='shop'">出售护盾和恢复生命值的道具。</p>
        <p v-if="selected.roomType==='rest'">可恢复一次生命值，也可反复复习。</p>
        <p v-if="selected.enemyHp">预计 {{ selected.total }} 题 · 敌方血量 {{ selected.enemyHp }}<br>答错伤害 12 · 基础 {{ gold[selected.roomType] }} 金币<br>击败额外获得 5 金币</p>
        <p v-if="selected.roomType!=='boss' && !selected.optional">掌握度　{{ selected.mastery == null ? '暂无记录' : selected.mastery+'%' }}</p>
        <template v-if="selected.missing.length">
          <small>尚需完成 · 点击定位</small>
          <button class="dep" v-for="id in selected.missing" :key="id" @click="locate(lookup[id])">
            {{ labels[lookup[id].roomType] }} · {{ title(lookup[id]) }} ↗
          </button>
        </template>
        <p v-if="warning" role="alert">{{ warning }}</p>
        <template v-if="entered && !selected.enemyHp">
          <dialog ref="modal" @close="entered=false">
            <small>已进入房间</small>
            <h2>{{ labels[selected.roomType] }} · {{ selected.kpName }}</h2>
            <p>{{ selected.reason }}</p>
            <p>位置已保存，房间内操作尚未接入。</p>
            <button class="primary" @click="modal.close()">返回地图</button>
          </dialog>
        </template>
        <template v-else-if="entered">
          <p>位置已保存。当前版本仅开放地图探索，房间内操作尚未接入。</p>
          <button class="primary" @click="entered=false">返回地图</button>
        </template>
        <button v-else class="primary" :disabled="busy || !['available','failed'].includes(selected.status)" @click="visit">
          {{ busy ? '正在核对进度…' : selected.status==='available' ? '确认进入' : states[selected.status] }}
        </button>
        <footer><router-link :to="destination('home',runContext)">返回营地</router-link>
          <router-link :to="destination('resources',runContext)">学习资源</router-link></footer>
      </article>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted, nextTick } from 'vue'
import { Reading, Trophy, MagicStick, Sunny, ShoppingBag, Lightning } from '@element-plus/icons-vue'
import { getStudentId } from '../../utils/authContext'
import { visitRoom } from './api'
import { destination } from './navigation'

const props = defineProps({run:Object,courseName:String,notice:String})
const emit = defineEmits(['refresh'])
const {run} = props
const runContext = {courseId:run.courseCode}
const student = getStudentId()
const labels = {battle:'普通战',elite:'精英战',event:'事件房',rest:'休息点',shop:'商店',boss:'最终 Boss'}
const icons = {battle:Reading,elite:Lightning,event:MagicStick,rest:Sunny,shop:ShoppingBag,boss:Trophy}
const states = {locked:'未解锁',available:'可进入',failed:'重试',cleared:'已通关',disabled:'暂不可用'}
const gold = {battle:10,elite:15,boss:20}
const title = n => n.optional ? labels[n.roomType] : n.roomType==='boss' ? '本段综合试炼' : n.kpName
const required = run.nodes.filter(n=>n.enemyHp>0)
const cleared = required.filter(n=>n.status==='cleared').length
const lookup = Object.fromEntries(run.nodes.map(n=>[n.nodeId,n]))
const selected = ref(run.selected)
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
  const el = scroll.value
  const pos = xy[node.nodeId]
  el.scrollTo({left:pos.x-el.clientWidth/2,top:pos.y-el.clientHeight/2})
}
onMounted(()=>locate(selected.value))
async function visit() {
  if (busy.value || student!==getStudentId()) return
  busy.value = true
  try {
    const {data} = await visitRoom(student,run.courseCode,run.runId,selected.value.nodeId)
    if (data.code!==200 || data.data?.currentNodeId!==selected.value.nodeId) throw new Error()
    entered.value = true
    await nextTick()
    modal.value?.showModal()
  } catch (e) {
    warning.value = e.response?.status===409 ? '前置条件或题库已变化，请刷新地图或查看学习资源。' : '未能确认入场，请刷新核对进度。'
  } finally { busy.value = false }
}
</script>

<style scoped>
.rotate{display:none}
dialog{border:0;border-radius:20px;padding:24px;color:#193d54;max-width:min(420px,80vw);max-height:80dvh}
dialog::backdrop{background:#12365455}
.atlas{height:calc(100dvh - 54px);display:flex;flex-direction:column;color:#193d54;background:linear-gradient(130deg,#e1f5ff,#f0faf5);font:16px/1.55 system-ui}
header,footer,.workspace,.pin{display:flex;align-items:center;gap:14px}
header{padding:14px 4%;background:#ffffff8a}header div{margin-right:auto}
h1,h2,p{margin:4px 0 14px}h1{font-size:24px;margin:0}small{color:#486e85}
button,a{font:inherit;color:#156085;cursor:pointer;text-decoration:none}
button{border:1px solid #c9e2ed;background:white;border-radius:12px;padding:9px 14px}
button:disabled{cursor:default;background:#e0ebf0;color:#486277}
.workspace{min-height:0;flex:1;align-items:stretch;padding:0 3% 18px}
.scroll{flex:1;overflow:auto;min-width:0;background:radial-gradient(#87bcd24d 1px,transparent 1px) 0 0/22px 22px}
.canvas{margin:auto;position:relative}
path{fill:none;stroke:#86b6ca;stroke-width:3}
.branch{stroke-dasharray:6 6}.lit{stroke:#167cb0;stroke-width:4}
.pin{position:absolute;transform:translate(-50%,-50%);width:194px;height:82px;text-align:left;box-shadow:0 6px 16px #38668214}
.pin svg{width:26px;flex:none}.pin span{min-width:0}.pin b{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.locked{background:#f2f7fa;color:#50697c}.cleared{background:#d6f6e6}.chosen{outline:3px solid #158cc7;outline-offset:3px}
article{margin-top:16px;align-self:center;max-height:100%;overflow:auto;box-sizing:border-box;background:white;padding:26px;width:320px;border-radius:22px;box-shadow:0 10px 30px #31658912;overflow-wrap:anywhere}
.dep,.primary{display:block;width:100%;margin:8px 0}.primary{color:white;background:#116e9b;margin:18px 0}
.notice{padding:6px 4%;margin:0;background:#fff9de;max-height:15vh;overflow:auto}
@media(max-width:960px),(max-height:520px){header{padding:4px 2%;font-size:14px}header small{display:none}h1{font-size:18px}.workspace{padding:0 6px;gap:5px}article{width:260px;margin:0;padding:14px;font-size:14px}.rotate{display:none}
dialog{border:0;border-radius:20px;padding:24px;color:#193d54;max-width:min(420px,80vw);max-height:80dvh}
dialog::backdrop{background:#12365455}
.atlas{height:calc(100dvh - 58px)}}
@media(orientation:portrait) and (max-width:600px){.atlas .workspace,.atlas header,.atlas .notice{display:none}.rotate{display:block;margin:auto}}
</style>

<template>
  <section class="stageMap">
    <div ref="scroll" class="paper scroll-map">
      <div
        class="map-board"
        :style="{ height: `max(100%, ${board.height}px)`, '--columns':board.cols }"
      >
        <svg class="mapline" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
          <path
            v-for="edge in board.edges"
            :key="edge.key"
            :d="edge.d"
            fill="none"
            vector-effect="non-scaling-stroke"
            :stroke="edge.hint ? '#9e3c16' : edge.done ? '#42605a' : '#80552a'"
            :stroke-width="edge.hint ? 4 : edge.optional ? 2 : 3"
            :stroke-dasharray="edge.optional ? '6 7' : 'none'"
          />
        </svg>
        <button
          v-for="m in board.markers"
          :key="m.nodeId"
          :data-node="m.nodeId"
          :aria-label="`${title(m)}，${roomTitle[m.roomType]}，${stateText[m.status] || ''}`"
          :title="title(m)"
          :aria-pressed="m.nodeId === node.nodeId"
          class="token"
          :class="[
            m.status === 'locked' ? 'locked' : m.status === 'cleared' ? 'done' : 'open',
            { focus: m.nodeId === node.nodeId, prerequisite: node.missing.includes(m.nodeId) },
          ]"
          :style="{ left: m.x + '%', top: m.y + '%' }"
          @click="emit('select', m.nodeId)"
        >
          <span class="coin"><Stamp :id="stamp[m.roomType]" /></span
          ><b
            ><Stamp v-if="m.status === 'locked'" :id="13" />{{ m.status === 'cleared' ? '✓ ' : ''
            }}<span>{{ title(m) }}</span></b
          >
        </button>
      </div>
      <div class="legend">实线 · 主线　┄ 补给</div>
    </div>
    <div class="glass mapinfo">
      <span class="eyebrow">第 {{ run.section || 1 }} 章　/　塔图</span>
      <h1>{{ roomTitle[node.roomType] }}</h1>
      <span class="tag"
        >{{ !node.optional && node.roomType !== 'boss' && node.kpName ? `${node.kpName} · ` : ''
        }}{{ stateText[node.status] }}</span
      >
      <div class="line" />
      <p>{{ description }}</p>
      <div v-if="node.missing.length" class="buttons">
        <button v-for="id of node.missing" :key="id" class="link" @click="emit('select', id)">
          先去 {{ title(byId[id]) }} ›
        </button>
      </div>
      <div v-else-if="battle || node.roomType === 'event'" class="tray">
        <div v-if="node.mastery != null && node.roomType !== 'boss'" class="spread">
          当前掌握度<strong>{{ Math.round(node.mastery) }}%</strong>
        </div>
        <div class="spread">
          题量<strong>{{ node.total }} 题</strong>
        </div>
        <div v-if="battle" class="spread">
          敌方生命<strong>{{ node.enemyHp }}</strong>
        </div>
        <div class="spread">
          预计金币<strong>{{ goldExpectation }}</strong>
        </div>
        <div class="spread">单场护盾<span>最多使用 1 张</span></div>
      </div>
      <div class="buttons">
        <button
          v-if="node.status === 'locked' || (node.status === 'cleared' && !battle)"
          class="primary"
          @click="emit('select', run.currentNodeId)"
        >
          定位下一关
        </button>
        <button v-else class="primary" :disabled="busy" @click="emit('open')">
          {{
            node.status === 'cleared'
              ? '复习本关'
              : node.roomType === 'event'
              ? run.battle.strategies?.[node.nodeId] ? '重试精英战' : '选择打法'
              : node.optional
              ? '进入' + roomTitle[node.roomType]
              : '进入挑战'
          }}
        </button>
        <button v-if="node.kpId && !node.optional && node.roomType !== 'boss'" class="btn" @click="emit('learn')">查看知识点</button>
      </div>
      <div class="line" />
      <small v-if="branchChoice" class="branch-note">两条路线都要通过，你可以任选一边先走。</small>
      <small
        >本章已完成 {{ done }} / {{ battles.length }} 场挑战　·　<button
          class="link"
          @click="emit('history')"
        >
          历次战报
        </button></small
      >
      <details v-if="run.warnings?.length">
        <summary>路线说明</summary>
        <small v-for="msg in run.warnings" :key="msg">{{ msg }}<br /></small>
      </details>
    </div>
  </section>
</template>
<script setup>
import { computed, ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { roomTitle, stamp } from './rooms'
import Stamp from '../camp/Stamp.vue'
const props = defineProps({ run: Object, node: Object, busy: Boolean })
const emit = defineEmits(['select', 'act', 'history', 'learn', 'open'])
const scroll = ref()
const stateText = { available: '可进入', failed: '可重试', locked: '未开放', cleared: '已通过' }
const title = (m) => roomTitle[m.roomType] || m.kpName
const byId = computed(() => Object.fromEntries(props.run.nodes.map((n) => [n.nodeId, n])))
const battles = computed(() => props.run.nodes.filter((n) => n.enemyHp))
const branchChoice = computed(() => props.run.nodes.filter(n =>
  !n.optional && n.row === props.node.row && ['available', 'failed'].includes(n.status)
).length === 2)
const battle = computed(() => !!props.node.enemyHp)
const done = computed(() => battles.value.filter((n) => n.status === 'cleared').length)
const goldExpectation = computed(() => {
  const t = props.node.roomType
  if (t === 'boss') return '20–25 金 · 通关回满生命'
  if (t === 'event' || t === 'elite') return '15–20 金（直攻最高 30）'
  return '10–15 金'
})
const description = computed(() => {
  const n = props.node
  if (n.missing.length) return '沿着亮起的路线，先完成下方标出的关卡。'
  if (n.status === 'cleared')
    return battle.value ? '复习更新学习记录，不消耗道具，也不重复发放奖励。' : '此处已经完成。'
  if (props.run.battle.strategies?.[n.nodeId] === 'drill') return '已完成备战。重试将直接进入精英战，不会再次领取护盾。'
  if (props.run.battle.practiceShield && props.run.battle.nodeId === n.nodeId) return '你有一张备战盾，可在本关抵挡一次 12 点伤害。'
  if (props.run.battle.strategies?.[n.nodeId] === 'rush')
    return '已选择直攻。首次通过额外获得 10 金，失败可重试。'
  return (
    {
      event: n.total>=3?'先练三题，答对两题拿盾，全对直接过关。也可以直攻，过关多得 10 金币。':'本关可先看资料，再直接迎战。',
      rest: '每个篝火可恢复 20 生命一次。满血时保留机会。',
      shop: '使用金币购买轻盾、强盾或恢复药。',
      boss: '综合本章知识，答完所有题并击败守关骑士。',
    }[n.roomType] || '答完所有题目且体力大于零即可通过。提前击败对手可追击回血。'
  )
})
const board = computed(() => {
  const nodes = props.run.nodes,
    rows = Math.max(...nodes.map((n) => n.row)),
    cols = Math.max(...nodes.map((n) => n.col))
  const markers = nodes.map((n) => {
    const count = nodes.filter((m) => m.row === n.row).length
    return {
      ...n,
      x: count === 1 ? 50 + Math.sin(n.row * 1.9) * 12 : (100 * (n.col - 0.5)) / count,
      y: (100 * (rows - n.row + 0.65)) / (rows + 0.42),
    }
  })
  const coords = Object.fromEntries(markers.map((m) => [m.nodeId, m]))
  const edges = props.run.edges.map((e) => {
    const a = coords[e.fromNodeId],
      b = coords[e.toNodeId],
      mid = (a.y + b.y) / 2
    return {
      key: a.nodeId + b.nodeId,
      d: `M${a.x} ${a.y} C${a.x} ${mid},${b.x} ${mid},${b.x} ${b.y}`,
      done: a.status === 'cleared',
      hint: b.nodeId === props.node.nodeId && props.node.missing.includes(a.nodeId),
      optional: b.optional,
    }
  })
  return { markers, edges, cols, height: rows * 114 + 50 }
})
function centerSelection() {
  const root = scroll.value
  const el = root?.querySelector('[aria-pressed=true]')
  if (!el) return
  root.scrollTop = el.offsetTop - root.clientHeight * 0.55
  root.scrollLeft = el.offsetLeft - root.clientWidth / 2
}
let observer
onMounted(() => {
  centerSelection()
  if (typeof ResizeObserver === 'undefined') return
  observer = new ResizeObserver(centerSelection)
  observer.observe(scroll.value)
})
onBeforeUnmount(() => observer?.disconnect())
watch(() => props.node.nodeId, centerSelection, { flush: 'post' })
</script>

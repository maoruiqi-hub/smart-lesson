<template>
  <div class="network-stage">
    <div class="view-bar">
      <div class="layers" aria-label="关系图层">
        <button
          v-for="layer in options"
          :key="layer.key"
          :aria-pressed="mode === layer.key"
          @click="changeMode(layer)"
        >
          {{ layer.title }}
        </button>
      </div>
      <button class="orbit" :aria-pressed="spinning" @click="spinning = !spinning">
        {{ spinning ? '暂停旋转' : '自动旋转' }}
      </button>
    </div>
    <div class="space" ref="scene">
      <svg class="field" :viewBox="viewBox" aria-hidden="true">
        <defs>
          <marker :id="uid" orient="auto" markerWidth="6" markerHeight="6" refX="4.5" refY="3">
            <path d="M0 0 6 3 0 6 1 3Z" fill="#ffe6b4" />
          </marker>
        </defs>
        <g v-for="edge in curves" :key="edge.id" :opacity="edge.lit ? 1 : 0.56">
          <path :d="edge.path" fill="none" stroke="#1d1108" stroke-width="4" opacity=".42" />
          <path
            :d="edge.path"
            fill="none"
            :stroke="edge.color"
            :stroke-width="edge.direct ? 1.65 : 1.05"
            :stroke-dasharray="edge.direct ? null : edge.type === 'material' ? '3 6' : '1 2'"
            :marker-end="edge.direct ? 'url(#' + uid + ')' : null"
          />
          <circle
            v-if="edge.direct"
            :cx="edge.mx"
            :cy="edge.my"
            r="4.1"
            :stroke="edge.color"
            fill="#312013"
            stroke-width="1.6"
          />
          <circle v-if="edge.lit && !reduced" :r="edge.direct ? 2.3 : 1.6" fill="#ddf6ff">
            <animateMotion :dur="edge.speed + 's'" repeatCount="indefinite" :path="edge.path" />
          </circle>
        </g>
      </svg>
      <canvas ref="field" aria-hidden="true"></canvas>
      <svg
        class="interaction"
        tabindex="0"
        :viewBox="viewBox"
        role="group"
        aria-label="立体知识图谱，拖动或使用方向键旋转，点击节点与连线查看信息"
        @keydown="rotate"
        @pointerdown="down"
        @pointermove="move"
        @pointerup="up"
        @pointercancel="up"
        @wheel.prevent="zoom($event.deltaY < 0 ? 1.1 : 0.91)"
      >
        <path
          v-for="edge in curves"
          :key="edge.id"
          :d="edge.path"
          class="hit-edge"
          stroke-width="13"
          fill="none"
          role="button"
          tabindex="0"
          :aria-label="edge.description"
          @mouseenter="hover = edge.id"
          @mouseleave="hover = ''"
          @click="open(edge)"
          @keydown.enter.stop.prevent="open(edge, true)"
          @keydown.space.stop.prevent="open(edge, true)"
        >
          <title>{{ edge.description }}</title>
        </path>
        <circle
          v-for="edge in curves.filter((e) => e.direct)"
          :key="'pick-' + edge.id"
          class="relation-handle"
          :cx="edge.mx"
          :cy="edge.my"
          r="9"
          fill="transparent"
          aria-hidden="true"
          @mouseenter="hover = edge.id"
          @mouseleave="hover = ''"
          @click="open(edge)"
        >
          <title>{{ edge.description }}</title>
        </circle>
        <g
          v-for="p in display"
          :key="p.id"
          class="vertex"
          tabindex="0"
          role="button"
          :aria-label="p.label + ' ' + p.meta + ' ' + types[p.type]"
          :aria-pressed="p.id === active"
          :transform="'translate(' + p.x + ' ' + p.y + ')'"
          @click="open(p)"
          @mouseenter="hover = p.id"
          @mouseleave="hover = ''"
          @keydown.enter.stop.prevent="open(p, true)"
          @keydown.space.stop.prevent="open(p, true)"
        >
          <title>{{ types[p.type] }} · {{ p.label }} {{ p.meta }}</title>
          <circle :r="Math.max(16, p.radius + 4)" fill="transparent" />
          <g v-if="p.box" :transform="'translate(' + (p.box.x - p.x) + ' ' + (p.box.y - p.y) + ')'">
            <line
              v-if="p.box.guide"
              :x1="p.x - p.box.x"
              :y1="p.y - p.box.y"
              x2="0"
              y2="0"
              :stroke="p.color"
              opacity=".45"
            />
            <rect
              :x="-p.box.w / 2"
              :y="-p.box.h / 2"
              :width="p.box.w"
              :height="p.box.h"
              rx="3"
              :fill="p.id === active ? '#392516' : '#1b110eeb'"
              :stroke="p.color"
              :stroke-opacity="p.id === active ? 0.94 : 0.19"
            />
            <text
              text-anchor="middle"
              :fill="p.strong ? '#fff6e5' : '#f5ecdd'"
              :font-weight="p.strong ? 650 : 450"
              :font-size="p.box.font"
              y="5"
            >
              {{ p.box.text }}
            </text>
          </g>
        </g>
      </svg>
      <div class="metrics">{{ display.length }} 节点　/　{{ curves.length }} 关联</div>
      <div class="orientation">
        <svg viewBox="0 0 80 80" aria-hidden="true">
          <g v-for="axis in axes" :key="axis.text" :stroke="axis.color">
            <path :d="'M40 40 L' + axis.x + ' ' + axis.y" />
            <circle :cx="axis.x" :cy="axis.y" r="2.4" :fill="axis.color" />
            <text :x="axis.x + 4" :y="axis.y - 3" :fill="axis.color" stroke="none" font-size="10">
              {{ axis.text }}
            </text>
          </g>
        </svg>
      </div>
      <div class="space-controls">
        <button aria-label="放大图谱" @click="zoom(1.2)">＋</button>
        <button aria-label="缩小图谱" @click="zoom(0.83)">−</button>
        <button aria-label="重置视图" @click="reset"><Icon name="compass" /></button>
      </div>
    </div>
    <div class="type-key" aria-label="节点类型">
      <span v-for="type in layer.layers" :key="type" :style="{ color: tones[type] }">
        {{ { skill: '⬡', resource: '◇', task: '□', error: '◎', drill: '△' }[type] }}
        {{ types[type] }} {{ layout.particles.filter((n) => n.type === type).length }}
      </span>
    </div>
    <div class="view-caption">
      <span>{{ hoverText || modeDescription }}</span>
      <span>{{ Math.round(camera.scale * 100) }}%　拖动旋转 · 滚轮缩放</span>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, useId, watch } from 'vue'
import { networkLayout, project, types, tones } from './learningNetwork'
import { drawField } from './networkScene'
import Icon from './TrailIcon.vue'
const props = defineProps({ graph: Object, focus: String, active: String })
const emit = defineEmits(['choose', 'inspect', 'layer'])
const uid = useId(),
  field = ref(),
  scene = ref(),
  hover = ref(''),
  mode = ref('all'),
  spinning = ref(false)
const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
const camera = reactive({ width: 850, height: 520, scale: 1, yaw: 0, pitch: 0 })
const viewBox = computed(() => '0 0 ' + camera.width + ' ' + camera.height)
const options = [
  {
    key: 'all',
    title: '全景',
    layers: ['skill', 'task', 'error', 'drill', 'resource'],
    hint: '实线箭头指向后续知识点，点选节点或连线查看详情。',
  },
  { key: 'path', title: '知识脉络', layers: ['skill'], hint: '查看知识点之间的先修路径和课程能力映射。' },
  {
    key: 'study',
    title: '资料与任务',
    layers: ['task', 'resource'],
    hint: '查看关联材料和任务，点击资料可定位讲解时间。',
  },
  { key: 'history', title: '个人记录', layers: ['error', 'drill'], hint: '查看错题来源和近期专项记录。' },
]
const layer = computed(() => options.find((x) => x.key === mode.value))
function changeMode(item) {
  mode.value = item.key
  hover.value = ''
  emit('layer', item)
  reset()
}
const layout = computed(() =>
  networkLayout(props.graph, props.focus, props.active, layer.value.layers, camera.width, camera.height)
)
const modeDescription = computed(() => {
  const count = props.graph.nodes.filter(
    (n) => n.type === 'knowledge' || layer.value.layers.includes(n.type)
  ).length
  if (layout.value.particles.length < count)
    return '聚焦附近 ' + layout.value.particles.length + ' / ' + count + ' 个节点，其余可从索引或详情打开。'
  return layer.value.hint
})
const axes = computed(() =>
  [
    [22, 0, 0, 'X', '#72d1ff'],
    [0, -22, 0, 'Y', '#60dfb3'],
    [0, 0, 22, 'Z', '#c5adff'],
  ].map(([x, y, z, text, color]) => ({
    ...project(x, y, z, {
      width: 80,
      height: 80,
      scale: 1,
      pitch: camera.pitch - 0.36,
      yaw: camera.yaw - 0.59,
    }),
    text,
    color,
  }))
)
const marked = computed(() => hover.value || props.active)
const nearby = computed(() => {
  const set = new Set([marked.value])
  for (const e of layout.value.edges)
    if ([e.id, e.from, e.to].includes(marked.value)) {
      set.add(e.from)
      set.add(e.to)
    }
  return set
})
const positions = computed(() =>
  layout.value.particles
    .map((n) => {
      const v = project(n.x, n.y, n.z, camera)
      const strong = n.type === 'knowledge',
        active = n.id === props.active
      const r = strong ? (n.kpId === props.focus ? 39 : 24) : active ? 11 : 8
      return {
        ...n,
        ...v,
        strong,
        radius: Math.max(5, r * Math.min(1.28, v.k) * (camera.width < 580 ? 0.76 : 1)),
      }
    })
    .sort((a, b) => a.z - b.z)
)

// Label placement uses screen-space collision checks after projection, including during rotation.
const display = computed(() => {
  const boxes = [],
    byId = new Map()
  const sorted = [...positions.value].sort(
    (a, b) =>
      Number(b.id === props.active) - Number(a.id === props.active) ||
      Number(b.strong) - Number(a.strong) ||
      b.z - a.z
  )
  const narrow = camera.width < 580
  for (const p of sorted) {
    const font = (p.strong ? 15 : 12.5) - (narrow ? 1 : 0)
    let text = p.label.length > (narrow ? 6 : 10) ? p.label.slice(0, narrow ? 5 : 9) + '…' : p.label
    if (p.strong || p.type === 'error') text += '  ' + p.meta
    const w = [...text].reduce((sum, ch) => sum + (ch.charCodeAt(0) > 127 ? font : font * 0.61), 16),
      h = p.strong ? 27 : 22
    const off = p.radius + (p.id === props.active ? 11 : 4)
    for (const [dx, dy] of [
      [0, 1],
      [0, -1],
      [1, 0],
      [-1, 0],
      [-1, -1],
      [1, 1],
      [1, -1],
      [-1, 1],
      [0, 1.85],
      [0, -1.85],
    ]) {
      const x = p.x + dx * (off + w / 2),
        y = p.y + dy * (off + h / 2)
      if (x - w / 2 < 3 || x + w / 2 > camera.width - 3 || y - h / 2 < 4 || y + h / 2 > camera.height - 4)
        continue
      if (boxes.some((b) => Math.abs(b.x - x) < (b.w + w) / 2 + 3 && Math.abs(b.y - y) < (b.h + h) / 2 + 4))
        continue
      if (
        sorted.some(
          (other) =>
            other !== p &&
            Math.abs(other.x - x) < w / 2 + other.radius + 4 &&
            Math.abs(other.y - y) < h / 2 + other.radius + 4
        )
      )
        continue
      const box = { x, y, w, h, font, text, guide: Math.abs(dy) > 1 || !!(dx && dy) }
      boxes.push(box)
      byId.set(p.id, box)
      break
    }
    if (!byId.has(p.id) && p.x >= 0 && p.x <= camera.width && p.y >= 0 && p.y <= camera.height) {
      for (const sign of [1, -1]) {
        const x = Math.max(w / 2 + 5, Math.min(camera.width - w / 2 - 5, p.x)),
          y = p.y + sign * (off + h / 2 + 8)
        if (
          y - h / 2 < 0 ||
          y + h / 2 > camera.height ||
          boxes.some((b) => Math.abs(b.x - x) < (b.w + w) / 2 && Math.abs(b.y - y) < (b.h + h) / 2)
        )
          continue
        const box = { x, y, w, h, font, text, guide: true }
        boxes.push(box)
        byId.set(p.id, box)
        break
      }
    }
  }
  return positions.value.map((p) => ({ ...p, box: byId.get(p.id) }))
})
const curves = computed(() => {
  const map = new Map(positions.value.map((p) => [p.id, p]))
  return layout.value.edges.flatMap((edge, i) => {
    const a = map.get(edge.from),
      b = map.get(edge.to)
    const dx = b.x - a.x,
      dy = b.y - a.y,
      d = Math.hypot(dx, dy)
    if (d < 10) return []
    const direct = edge.type === 'prerequisite'
    const bend = (i % 2 === 0 ? 1 : -1) * Math.min(52, d * 0.17) + (b.z - a.z) * 0.05
    const mid = { x: (a.x + b.x) / 2 - (dy / d) * bend, y: (a.y + b.y) / 2 + (dx / d) * bend }
    function cap(p, gap) {
      const length = Math.max(1, Math.hypot(mid.x - p.x, mid.y - p.y))
      return [p.x + ((mid.x - p.x) / length) * gap, p.y + ((mid.y - p.y) / length) * gap]
    }
    const start = cap(a, a.radius + 2),
      end = cap(b, b.radius + (direct ? 9 : 3))
    const path = 'M' + start.join(' ') + ' Q' + mid.x + ' ' + mid.y + ' ' + end.join(' ')
    const mx = (start[0] + 2 * mid.x + end[0]) / 4,
      my = (start[1] + 2 * mid.y + end[1]) / 4
    const lit = [edge.id, edge.from, edge.to].includes(marked.value)
    const color = hover.value === edge.id ? '#ffffff' : direct ? '#ffe1a2' : b.color
    return [
      {
        ...edge,
        mx,
        my,
        description: a.label + ' → ' + b.label + ' · ' + edge.label,
        lit,
        color,
        direct,
        path,
        speed: 3 + (i % 4),
      },
    ]
  })
})
const hoverText = computed(() => {
  const n = props.graph.index.get(hover.value)
  return n
    ? types[n.type] + ' · ' + n.label + '　' + n.meta
    : curves.value.find((e) => e.id === hover.value)?.description
})
let observer,
  visibility,
  drag,
  moved = false,
  raf,
  last = 0,
  dirty = true,
  onscreen = true
function zoom(f) {
  camera.scale = Math.max(0.55, Math.min(2.3, camera.scale * f))
}
function reset() {
  Object.assign(camera, { scale: 1, yaw: 0, pitch: 0 })
  spinning.value = false
  hover.value = ''
}
function open(p, keyboard = false) {
  if (!keyboard && moved) return
  spinning.value = false
  if (p.type === 'knowledge') emit('choose', p.kpId)
  else emit('inspect', p.id)
}
function down(e) {
  if (e.button !== 0 || !e.isPrimary) return
  spinning.value = false
  moved = false
  drag = { x: e.clientX, y: e.clientY, yaw: camera.yaw, pitch: camera.pitch }
}
function move(e) {
  if (!drag || !e.isPrimary) return
  const dx = e.clientX - drag.x,
    dy = e.clientY - drag.y
  if (!moved && Math.hypot(dx, dy) < 4) return
  if (!moved) e.currentTarget.setPointerCapture(e.pointerId)
  moved = true
  camera.yaw = drag.yaw + dx * 0.006
  camera.pitch = drag.pitch - dy * 0.006
}
function up() {
  drag = null
}
function rotate(e) {
  if (!e.key.startsWith('Arrow')) return
  e.preventDefault()
  spinning.value = false
  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight') camera.yaw += e.key === 'ArrowRight' ? 0.13 : -0.13
  else camera.pitch += e.key === 'ArrowUp' ? 0.13 : -0.13
}
watch(
  () => props.focus,
  () => {
    reset()
    hover.value = ''
  }
)
watch([positions, marked], () => {
  dirty = true
})
function tick(time) {
  if (onscreen && !document.hidden && (dirty || ((!reduced || spinning.value) && time - last >= 42))) {
    if (spinning.value) camera.yaw += Math.min(70, time - last) * 0.00011
    if (field.value)
      drawField(field.value, camera, positions.value, props.active, nearby.value, reduced ? 0 : time)
    last = time
    dirty = false
  }
  raf = requestAnimationFrame(tick)
}
onMounted(() => {
  if (typeof ResizeObserver === 'undefined') return
  observer = new ResizeObserver(([entry]) => {
    const { width, height } = entry.contentRect
    if (width > 0 && height > 0) Object.assign(camera, { width, height })
  })
  observer.observe(scene.value)
  if (typeof IntersectionObserver !== 'undefined') {
    visibility = new IntersectionObserver(([entry]) => {
      onscreen = entry.isIntersecting
      dirty = true
    })
    visibility.observe(scene.value)
  }
  raf = requestAnimationFrame(tick)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  visibility?.disconnect()
  cancelAnimationFrame(raf)
})
defineExpose({ reset, zoom })
</script>
<style scoped>
.type-key {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 5px 19px;
  padding: 8px 12px;
  font-size: 12px;
  background: #1c110fdb;
  border-top: 1px solid #bc874c54;
}
.network-stage {
  color: #fff0d3;
  background: transparent;
}
.view-bar,
.view-caption,
.layers,
.space-controls {
  display: flex;
  align-items: center;
}
.view-bar,
.view-caption {
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  padding: 9px 16px;
  border-top: 1px solid #bb895f57;
  font-size: 12px;
  color: #edd8b7;
  background: #27190ef0;
}
.view-bar {
  padding: 9px 14px;
  background: #2c1c14ec;
}
.study .view-bar button,
.study .space-controls button {
  color: #f5dfbb;
  font-size: 13px;
  padding: 6px 10px;
  border-radius: 5px;
}
.study .view-bar button:hover,
.study .view-bar [aria-pressed='true'],
.study .space-controls button:hover {
  color: #ffe6ae;
  background: #704329;
}
.study .orbit {
  border: 1px solid #996737;
}
.space {
  position: relative;
  height: clamp(430px, 52vh, 790px);
  overflow: hidden;
  isolation: isolate;
  background: radial-gradient(ellipse at center, #2b130850, #160b09aa);
  border-top: 1px solid #705135;
}
.relation-handle {
  cursor: pointer;
  pointer-events: all;
}
.relation-handle:hover {
  stroke: #ffdf88;
  stroke-width: 1.5px;
}
.field,
.interaction,
canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  display: block;
  overflow: hidden;
}
.interaction {
  touch-action: none;
  user-select: none;
  cursor: grab;
}
.interaction:active {
  cursor: grabbing;
}
.hit-edge {
  stroke: transparent;
  cursor: pointer;
  pointer-events: stroke;
}
.hit-edge:hover,
.hit-edge:focus-visible {
  stroke: #ffebbc42;
  outline: none;
}
.vertex {
  cursor: pointer;
}
.vertex:hover rect,
.vertex:focus-visible rect {
  stroke: #ffe1a2;
  stroke-opacity: 1;
}
.vertex:focus-visible {
  outline: none;
}
.metrics,
.orientation {
  position: absolute;
  color: #e8d3ab;
  text-shadow: 0 1px 3px #180b05;
  font-size: 12px;
  pointer-events: none;
}
.metrics {
  left: 16px;
  top: 10px;
  letter-spacing: 0.05em;
  font-variant-numeric: tabular-nums;
}
.orientation {
  left: 5px;
  bottom: 3px;
  width: 70px;
}
.space-controls {
  position: absolute;
  right: 10px;
  bottom: 10px;
  flex-direction: column;
  padding: 2px;
  background: #23160fe8;
  border: 1px solid #996737;
  border-radius: 7px;
}
.study .space-controls button {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  padding: 0;
  font-size: 19px;
}
@media (max-width: 650px) {
  .view-bar {
    padding: 6px;
  }
  .study .view-bar button {
    font-size: 12px;
    padding: 6px;
  }
  .space {
    height: 440px;
  }
  .view-caption {
    padding: 7px 12px;
  }
  .orientation {
    display: none;
  }
  .space-controls {
    right: 5px;
    bottom: 6px;
  }
  .view-caption span + span {
    display: none;
  }
}
</style>

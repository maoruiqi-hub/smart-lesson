<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { ArrowRight, FullScreen, Minus, Plus, RefreshLeft, ScaleToOriginal } from '@element-plus/icons-vue'
import type { KnowledgeNodeRecord as Node, KnowledgeEdgeRecord as Edge } from '../../../api/knowledge'
import { authState } from '../../../stores/authStorage'
import { mindMapLayout, rootWidth, topicHeight } from './mindMap'
import { nodeLayout, nodeWidth, nodeHeight, relationNames, statusNames, type ChapterGroup, type Relation } from './graph'

type Shading = Record<number,{ label:string; hint:string; color:string; ink:string }>
const props = defineProps<{
  groups: ChapterGroup[]
  nodes: Node[]
  edges: Edge[]
  courseName: string
  selected?: Node
  chapter?: string
  expanded: boolean
  relations: Relation[]
  shading?: Shading
  chapterShading?: Shading
}>()
function tone(item?:Shading[number]) {
  return item ? { backgroundColor:item.color, color:item.ink, borderColor:item.color } : {}
}
const emit = defineEmits<{
  chapter: [id?: number]
  select: [node?: Node]
  toggle: [type: Relation]
  reset: []
  expand: []
}>()
const surface = ref<HTMLElement>()
const overview = computed(() => !props.selected && !props.chapter)
const mapMode = ref(true)
const compact = ref(false)
const folded = ref(new Set<number>())
const branchColors = ['#4082d4', '#0c9986', '#cf7c29', '#8764c6', '#ca617c', '#288faa']
const branchColor = (i: number) => branchColors[i % branchColors.length]
const chapterName = (name: string) => name.replace(/^第\s*\d+\s*章\s*/, '') || name
const map = computed(() => !overview.value && !props.selected && mapMode.value
  ? mindMapLayout(props.nodes, props.edges, folded.value, compact.value) : null)
function nodeTitle(node: Node) {
  return props.shading?.[node.id]?.hint ?? [node.nodeName, node.nodeCode, node.difficulty, node.description].filter(Boolean).join(' · ')
}
function toggleBranch(id: number) {
  if (folded.value.has(id)) folded.value.delete(id)
  else folded.value.add(id)
}
function reset() {
  folded.value.clear()
  mapMode.value = true
  emit('reset')
  fit(true)
}
watch(() => props.chapter, () => folded.value.clear())
const box = { width: 246, height: 62, row: 80, gap: 70, root: 232 }
const treeWidth = box.width * 2 + box.gap * 2 + box.root
const treeRows = computed(() => Math.ceil(props.groups.length / 2))
const treeHeight = computed(() => Math.max(1, treeRows.value) * box.row - (box.row - box.height))
const chapterPoints = computed(() => props.groups.map(({ chapter, count }, i) => {
  const left = i < treeRows.value
  const x = left ? 0 : treeWidth - box.width
  const y = (left ? i : i - props.groups.length / 2) * box.row
  const start = box.width + (left ? box.gap : box.gap + box.root)
  const mid = start + (left ? -1 : 1) * box.gap / 2
  const end = left ? box.width : x
  const targetY = y + box.height / 2
  const fromY = treeHeight.value / 2 + Math.max(-26, Math.min(26, (targetY - treeHeight.value / 2) * .13))
  const path = `M${start} ${fromY} C${mid} ${fromY} ${mid} ${targetY} ${end} ${targetY}`
  return { id: chapter.id, title: chapter.title, name: chapterName(chapter.title), count, x, y, path }
}))

const drawnEdges = computed(() => props.edges.filter(e => props.relations.includes(e.relationType as Relation)))
type Spot = {x:number;y:number}
const placements = ref<Record<number,Spot>>({})
const layoutKey = computed(() => ['cw.graph.1',authState.user?.id,props.nodes[0]?.courseId,props.chapter,props.selected?.id,props.nodes.map(n=>n.id).join(',')].join(':'))
watch(layoutKey, key=>{
  try { placements.value=JSON.parse(localStorage.getItem(key)||'{}') || {} } catch {placements.value={}}
}, {immediate:true})
function undoLayout(){
  placements.value={}
  try {localStorage.removeItem(layoutKey.value)}catch{ /* session only */ }
}
const graph = computed(() => overview.value || map.value ? null
  : nodeLayout(props.nodes, props.selected ? drawnEdges.value : props.edges, props.selected, placements.value))
const paths = computed(() => graph.value?.paths.filter(({ edge }) => props.relations.includes(edge.relationType as Relation)))
const width = computed(() => map.value?.width ?? graph.value?.width ?? treeWidth)
const height = computed(() => map.value?.height ?? graph.value?.height ?? treeHeight.value)
const scale = ref(1)
const tx = ref(0)
const ty = ref(0)
const hovered = ref<number>()
const transform = computed(() => `translate(${tx.value}px, ${ty.value}px) scale(${scale.value})`)
const transformPoint = (x: number, y: number) => ({ left: x + 'px', top: y + 'px' })
function fit(initial = false) {
  const el = surface.value
  if (!el?.clientWidth || !el.clientHeight) return
  const padding = compact.value ? 48 : 64
  const max = Math.min((el.clientWidth - padding) / width.value, (el.clientHeight - 32) / height.value)
  scale.value = Math.max(.05, Math.min(initial && graph.value ? 1.1 : 1.24, max))
  tx.value = (el.clientWidth - width.value * scale.value) / 2
  ty.value = (el.clientHeight - height.value * scale.value) / 2
}
function zoom(factor: number, event?: WheelEvent) {
  const rect = surface.value!.getBoundingClientRect()
  const x = event ? event.clientX - rect.left : rect.width / 2
  const y = event ? event.clientY - rect.top : rect.height / 2
  const next = Math.max(.05, Math.min(2.6, scale.value * factor))
  tx.value = x - (x - tx.value) * next / scale.value
  ty.value = y - (y - ty.value) * next / scale.value
  scale.value = next
}
let moving: {id:number;x:number;y:number}|undefined
let drag: { x: number; y: number; pointer: number; left: number; top: number } | undefined
const panning = ref(false)
function start(event: PointerEvent) {
  if (event.button !== 0 || !event.isPrimary) return
  const id=Number((event.target as Element).closest('[data-node-id]')?.getAttribute('data-node-id'))
  const p=graph.value?.points.find(v=>v.node.id===id)
  moving=p ? {id,x:p.x,y:p.y} : undefined
  drag = { x: event.clientX, y: event.clientY, pointer: event.pointerId, left: tx.value, top: ty.value }
}
function move(event: PointerEvent) {
  if (!drag || drag.pointer !== event.pointerId) return
  if (!event.buttons) { stop(); return }
  const dx = event.clientX - drag.x
  const dy = event.clientY - drag.y
  if (!panning.value && Math.hypot(dx, dy) <= 4) return
  if (!panning.value) surface.value?.setPointerCapture(event.pointerId)
  panning.value = true
  if (moving) {
    placements.value[moving.id]={
      x:Math.max(-16,Math.min(width.value-nodeWidth+16,moving.x+dx/scale.value)),
      y:Math.max(-16,Math.min(height.value-nodeHeight+16,moving.y+dy/scale.value))
    }
    return
  }
  tx.value = drag.left + dx
  ty.value = drag.top + dy
}
function stop() {
  if(moving && panning.value) {
    try { localStorage.setItem(layoutKey.value,JSON.stringify(placements.value)) } catch { /* browser storage unavailable */ }
  }
  moving=undefined
  drag = undefined
  panning.value = false
}
function clear(event: PointerEvent) {
  if (drag && !panning.value && !(event.target as Element).closest('button')) emit('select')
  stop()
}
let observer: ResizeObserver
onMounted(() => {
  observer = new ResizeObserver(() => {
    compact.value = (surface.value?.clientWidth ?? 0) < 1050
    fit(true)
  })
  observer.observe(surface.value!)
  window.addEventListener('pointerup', stop)
})
onBeforeUnmount(() => {
  observer.disconnect()
  window.removeEventListener('pointerup', stop)
})
watch([layoutKey, map, chapterPoints, mapMode, drawnEdges], () => { hovered.value = undefined; fit(true) }, { flush: 'post' })
</script>

<template>
  <div class="graph-stage">
    <div class="scene-bar">
      <nav v-if="!overview" aria-label="当前图谱">
        <button @click="emit('chapter')">总览</button>
        <template v-if="chapter">
          <el-icon><ArrowRight /></el-icon>
          <button v-if="selected" :title="chapter" @click="emit('select')">{{ chapter }}</button>
          <strong v-else :title="chapter">{{ chapter }}</strong>
        </template>
        <template v-if="selected"><el-icon><ArrowRight /></el-icon><strong>邻接关系</strong></template>
      </nav>
      <strong v-else>课程总览</strong>
      <div v-if="graph" class="legend">
        <button v-for="(name, type) in relationNames" :key="type" :aria-pressed="relations.includes(type)"
          :data-relation="type" @click="emit('toggle', type)"><i />{{ name }}</button>
      </div>
      <div v-if="chapter && !selected" class="map-switch" role="group" aria-label="章节视图">
        <button :aria-pressed="mapMode" @click="mapMode = true">思维导图</button>
        <button :aria-pressed="!mapMode" @click="mapMode = false">关系图</button>
      </div>
    </div>
    <div ref="surface" class="graph-canvas" :class="{ panning }" role="group" aria-label="课程知识图谱" title="关系图中拖动节点调整布局，拖动空白平移画布"
      @wheel.prevent="zoom(Math.exp(-Math.sign($event.deltaY) * .12), $event)"
      @pointerdown="start" @pointermove="move" @pointerup="clear" @pointercancel="stop">
      <div v-if="overview" class="chapter-list">
        <button v-for="point in chapterPoints" :key="point.id" @click="emit('chapter',point.id)">
          <strong>{{point.title}}</strong><span>{{point.count}} 个知识点</span>
        </button>
      </div>
      <div class="plane" :class="{overview}" :style="{ transform }">
        <svg :width="width" :height="height" aria-hidden="true" fill="none">
          <defs>
            <marker id="knowledge-arrow" markerWidth="8" markerHeight="8" refX="7.5" refY="4"
              markerUnits="userSpaceOnUse" orient="auto">
              <path d="M0 0L8 4L0 8Z" fill="#088373" />
            </marker>
          </defs>
          <template v-if="overview">
            <path v-for="(point, i) in chapterPoints" :key="point.id" :d="point.path" stroke-width="2.3"
              :stroke="branchColor(i)" :opacity="hovered && hovered !== point.id ? .35 : 1" />
          </template>
          <g v-else-if="map" :transform="`translate(${map.origin} 0)`">
            <g v-for="p in map.points" :key="p.node.id" :stroke="branchColor(p.branch)"
              :stroke-width="p.primary ? 3 : 2" stroke-linecap="round">
              <path :d="p.path" />
              <path v-if="!p.primary && !p.hasChildren" :d="`M${p.x} ${p.y + topicHeight - 4} h${p.width}`" />
            </g>
          </g>
          <template v-else>
            <path v-for="{ edge, path } in paths" :key="edge.id" :d="path" :class="edge.relationType"
              :opacity="hovered && edge.sourceNodeId !== hovered && edge.targetNodeId !== hovered ? .18 : 1"
              :marker-end="edge.relationType === 'PREREQUISITE' ? 'url(#knowledge-arrow)' : undefined" />
          </template>
        </svg>
        <template v-if="overview">
          <div class="course-root" :style="{ ...transformPoint(box.width + box.gap, treeHeight / 2), width: box.root + 'px' }">
            <strong>{{ courseName }}</strong>
            <span>{{ groups.length }} 章 · {{ nodes.length }} 个知识点</span>
          </div>
          <button v-for="(point, i) in chapterPoints" :key="point.id" class="chapter" :class="{ shaded:chapterShading }"
            :title="chapterShading?.[point.id]?.hint ?? point.title"
            :style="{ ...transformPoint(point.x, point.y), '--branch': branchColor(i), width: box.width + 'px', height: box.height + 'px', ...tone(chapterShading?.[point.id]) }"
            :aria-label="point.title" :data-graph-chapter="point.id" @click="emit('chapter', point.id)"
            @mouseenter="hovered = point.id" @mouseleave="hovered = undefined">
            <span class="ordinal">{{ String(i + 1).padStart(2, '0') }}</span>
            <span class="label"><strong>{{ point.name }}</strong><small>{{ chapterShading?.[point.id]?.label ?? point.count + ' 个知识点' }}</small></span>
            <el-icon><ArrowRight /></el-icon>
          </button>
        </template>
        <template v-else-if="map">
          <div class="course-root chapter-root" :style="{ ...transformPoint(map.origin, height / 2), width: rootWidth + 'px' }">
            <strong :title="chapter">{{ chapterName(chapter ?? '') }}</strong>
          </div>
          <div v-for="p in map.points" :key="p.node.id" class="topic"
            :style="{ ...transformPoint(map.origin + p.x, p.y), width: p.width + 'px', height: topicHeight + 'px', '--branch': branchColor(p.branch) }">
            <button :data-node-id="p.node.id" class="graph-node map-node"
              :class="{ leaf: !p.primary && !p.hasChildren, secondary: p.node.status !== 'CONFIRMED', shaded: shading }"
              :style="tone(shading?.[p.node.id])"
              :title="nodeTitle(p.node)"
              @click="emit('select', p.node)">
              <strong>{{ p.node.nodeName }}</strong>
              <small v-if="shading?.[p.node.id]">{{ shading[p.node.id]?.label }}</small>
              <small v-else-if="p.node.status !== 'CONFIRMED'">{{ statusNames[p.node.status] }}</small>
            </button>
            <button v-if="p.hasChildren" class="fold-branch" :class="{ left: p.left }"
              :aria-expanded="!folded.has(p.node.id)"
              :aria-label="(folded.has(p.node.id) ? '展开' : '收起') + p.node.nodeName"
              :title="(folded.has(p.node.id) ? '展开' : '收起') + p.node.nodeName"
              @click="toggleBranch(p.node.id)">
              <el-icon><Plus v-if="folded.has(p.node.id)" /><Minus v-else /></el-icon>
            </button>
          </div>
        </template>
        <template v-else>
          <button v-for="{ node, x, y } in graph?.points" :key="node.id" :data-node-id="node.id"
            class="graph-node" :class="{ current: selected?.id === node.id, secondary: node.status !== 'CONFIRMED', shaded:shading }"
            :title="nodeTitle(node)"
            :style="{ ...transformPoint(x, y), width: nodeWidth + 'px', height: nodeHeight + 'px', ...tone(shading?.[node.id]) }"
            @click="emit('select', selected?.id === node.id ? undefined : node)"
            @mouseenter="hovered = node.id" @mouseleave="hovered = undefined">
            <strong>{{ node.nodeName }}</strong>
            <small v-if="shading?.[node.id]">{{ shading[node.id]?.label }}</small>
            <small v-else-if="node.status !== 'CONFIRMED'">{{ statusNames[node.status] }}</small>
          </button>
        </template>
      </div>
    </div>
    <div class="scene-bar bottom">
      <div class="zoom">
        <button v-if="graph && Object.keys(placements).length" @click="undoLayout">自动布局</button>
        <button title="缩小" aria-label="缩小" @click="zoom(.85)"><el-icon><Minus /></el-icon></button>
        <output>{{ Math.round(scale * 100) }}%</output>
        <button title="放大" aria-label="放大" @click="zoom(1 / .85)"><el-icon><Plus /></el-icon></button>
        <button title="适应画布" @click="fit()"><el-icon><ScaleToOriginal /></el-icon>适应画布</button>
        <button title="恢复初始视图" @click="reset"><el-icon><RefreshLeft /></el-icon>复位</button>
        <button :title="expanded ? '退出全屏' : '扩大查看'" @click="emit('expand')">
          <el-icon><FullScreen /></el-icon>{{ expanded ? '退出全屏' : '全屏' }}
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.graph-stage { display: grid; grid-template-rows: auto minmax(0, 1fr) auto; height: 100%; container-type: inline-size }
.graph-canvas { position: relative; overflow: hidden; touch-action: none; cursor: grab; user-select: none;
  background-color: #fff; background-image: radial-gradient(#e4eaea .8px, transparent 1px); background-size: 22px 22px }
.plane, .plane > svg, .plane button, .course-root, .topic { position: absolute; top: 0; left: 0 }
.plane { transform-origin: 0 0 }
.plane > svg { overflow: visible; pointer-events: none }
.panning, .panning button { cursor: grabbing }
.CONTAINS { stroke: #9cabb4; stroke-width: 1.6 }
.PREREQUISITE { stroke: #088373; stroke-width: 1.8 }
.RELATED { stroke: #777fa8; stroke-width: 1.6; stroke-dasharray: 5 4 }
button { cursor: pointer; color: inherit; border: 0; padding: 0; background: transparent }
.plane button, .course-root { border-radius: 9px; text-align: left; overflow: hidden }
.plane button { background: white; border: 1.4px solid #b8d1cf; transition: border-color .15s, background-color .15s }
.plane button:hover, .plane button:focus-visible { background: #edf9f6; border-color: var(--el-color-primary) }
.course-root, .plane button.current { color: white; background: #08796e; border-color: #08796e }
.course-root { transform: translateY(-50%); padding: 18px 12px; font-size: 16px; line-height: 1.5; text-align: center }
.course-root span { display: block; margin-top: 5px; font-size: 13px; color: #e2f8f4 }
.chapter { display: flex; align-items: center; padding: 0 10px 0 14px; gap: 11px }
.plane .chapter:not(.shaded) { border-color: color-mix(in srgb, var(--branch) 40%, white) }
.plane .chapter:not(.shaded):hover { border-color: var(--branch); background: color-mix(in srgb, var(--branch) 7%, white) }
.chapter .ordinal { font-size: 20px; font-weight: 600; color: color-mix(in srgb, var(--branch) 78%, black) }
.chapter .label { flex: 1; min-width: 0 }
.chapter .el-icon { color: #627d80; font-size: 13px }
.plane strong { font-size: 15px; line-height: 19px; font-weight: 600; overflow-wrap: anywhere;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden }
.plane .chapter strong { font-size: 14px }
.plane small { display: block; color: #5a7276; font-size: 12px; line-height: 16px; margin-top: 3px }
.graph-node { padding: 3px 11px; display: flex; flex-direction: column; align-items: center; justify-content: center }
.graph-node.secondary:not(.current) { background: #f4f6f6; border-style: dashed }
.graph-node.current small { color: #dcfaf3 }
.plane .graph-node { text-align: center }
.plane .chapter-root { padding: 19px 12px; background: #196f65; border-radius: 12px }
.chapter-root strong { font-size: 19px; line-height: 1.45; text-wrap: balance }
.plane .map-node { width: 100%; height: 100%; padding: 0 9px; border: 0; color: #1d343d }
.map-node:not(.shaded) {
  color: color-mix(in srgb, var(--branch) 55%, #0c1624);
  background: color-mix(in srgb, var(--branch) 13%, white);
}
.plane .leaf:not(.shaded) { color: #203940; background: transparent; padding: 0 4px }
.map-node strong { font-size: 16px; line-height: 20px; text-wrap: balance }
.plane .leaf strong { font-weight: 500 }
.map-node:is(.shaded, .secondary) strong { font-size: 14px; line-height: 16px }
.map-node:is(.shaded, .secondary) small { margin: 0; line-height: 14px }
.map-node.leaf.shaded { border-radius: 7px; padding: 0 4px 4px }
.plane .map-node.secondary { border: 1px dashed var(--branch) }
.plane .map-node:not(.shaded):hover { background: color-mix(in srgb, var(--branch) 20%, white) }
.plane .map-node:focus-visible { outline: 2px solid var(--branch); outline-offset: 2px }
.plane .fold-branch {
  top: 50%; left: 100%; transform: translate(-50%, -50%); width: 24px; height: 24px;
  display: grid; place-items: center; font-size: 14px; color: color-mix(in srgb, var(--branch) 78%, black);
  border-radius: 50%; border: 1.5px solid var(--branch);
}
.plane .fold-branch.left { left: 0 }
.plane .fold-branch:focus-visible { outline: 2px solid #203940; outline-offset: 2px }
@media (pointer: coarse) {
  .plane .fold-branch { overflow: visible }
  .plane .fold-branch::after { content: ""; position: absolute; inset: -9px }
}
.plane .fold-branch:hover, .plane .fold-branch[aria-expanded="false"] { background: color-mix(in srgb, var(--branch) 80%, black); color: white }
.scene-bar, nav, .zoom, .legend, .scene-bar button { display: flex; align-items: center }
.scene-bar { padding: 6px 14px; min-height: 46px; gap: 8px; flex-wrap: wrap; justify-content: space-between;
  color: #536c73; font-size: 13px; border-bottom: 1px solid var(--kg-line) }
.scene-bar strong { color: #213c42; font-size: 14px; font-weight: 600 }
.scene-bar button { gap: 6px; padding: 0 8px; min-height: 32px; border-radius: 5px; white-space: nowrap }
.scene-bar button:hover { color: #046859; background: #eaf7f4 }
nav { gap: 6px; min-width: 0 }
nav button { color: #08776c; padding: 0 2px !important }
nav strong, nav button { max-width: 24ch; overflow: hidden; white-space: nowrap; text-overflow: ellipsis }
.legend i { display: inline-block; width: 21px; border-top: 2px solid #9cabb4 }
.legend [data-relation="PREREQUISITE"] i { position: relative; border-color: #088373 }
.legend [data-relation="PREREQUISITE"] i::after { content: ""; position: absolute; right: -1px; top: -5px; border-block: 4px solid transparent; border-left: 6px solid #088373 }
.legend [data-relation="RELATED"] i { border-top: 2px dashed #777fa8 }
.legend button[aria-pressed="false"] { opacity: .55; text-decoration: line-through }
.map-switch { display: flex; gap: 2px; background: #f0f4f4; border-radius: 6px; padding: 2px }
.map-switch button { min-height: 28px; padding: 0 12px }
.map-switch button[aria-pressed="true"] { color: #126b5e; background: white; box-shadow: 0 1px 3px #1937341a; font-weight: 600 }
.bottom { border: 0; border-top: 1px solid var(--kg-line) }
.zoom { margin-left: auto; flex-wrap: wrap }
.zoom .el-icon { font-size: 15px }
output { width: 46px; text-align: center }
.zoom button:nth-last-child(-n+3) { margin-left: 6px }
@container (max-width: 565px) { .bottom { padding: 4px } }
@media (prefers-reduced-motion: reduce) { .plane button { transition: none } }
.plane .shaded small, .plane .shaded .ordinal, .plane .shaded .el-icon { color:inherit }
.plane .shaded:hover, .plane .shaded.current { outline:2px solid #154e53; outline-offset:2px }
.chapter-list{display:none}
@media(max-width:640px){
 .graph-canvas:has(.chapter-list){overflow:auto;touch-action:pan-y}
 .plane.overview,.graph-stage:has(.chapter-list) .zoom button:not(:last-child),.graph-stage:has(.chapter-list) output{display:none}
 .chapter-list{display:grid;padding:8px;gap:6px}
 .chapter-list button{display:grid;text-align:left;gap:5px;background:white;border:1px solid #dce8e6;border-radius:8px;padding:12px;color:#193d42}
 .chapter-list span{font-size:12px;color:#08796e}
}
</style>

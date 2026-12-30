<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import type { KnowledgeEdgeRecord as Edge, KnowledgeNodeRecord as Node } from '../../../api/knowledge'
import { relationNames, type Relation } from './graph'
import { distribute } from './sphere'
import { drawGlobe } from './globeInk'
const props=defineProps<{nodes:Node[];edges:Edge[];selected?:number;wide:boolean}>()
const emit=defineEmits<{choose:[number];enter:[number];expand:[];flat:[]}>()
const layer=ref<HTMLCanvasElement>(), zoom=ref(1)
const stars=computed(()=>{
  const groups=new Map<number,Node[]>()
  for(const node of props.nodes){
    const key=node.catalogNodeId??0
    const group=groups.get(key)??[]
    group.push(node)
    groups.set(key,group)
  }
  return distribute(Array.from(groups.values(),members=>({members})),props.nodes)
})
const current=computed(()=>stars.value.find(p=>p.node.id===props.selected))
const links=computed(()=>{
  const ids=new Map(stars.value.map((s,i)=>[s.node.id,i]))
  return props.edges.flatMap(e=>{
    const a=ids.get(e.sourceNodeId),b=ids.get(e.targetNodeId)
    return a===undefined||b===undefined?[]:[{a,b,prior:e.relationType==='PREREQUISITE'}]
  })
})
const reading=ref(false)
const previewId=ref<number>()
const related=computed(()=>{
  const id=props.selected
  const lookup=new Map(props.nodes.map(n=>[n.id,n]))
  return props.edges.flatMap(e=>{
    if(e.sourceNodeId!==id&&e.targetNodeId!==id)return []
    const next=lookup.get(e.sourceNodeId===id?e.targetNodeId:e.sourceNodeId)
    if(!next)return []
    const label=e.relationType==='PREREQUISITE'?(e.sourceNodeId===id?'后续':'先修'):relationNames[e.relationType as Relation]||e.relationType
    return [{edge:e.id,next,label}]
  })
})
const peek=computed(()=>related.value.find(r=>r.next.id===previewId.value)?.next)
const origin=ref<{id:number;name:string;x:number;y:number;zoom:number;preview?:number}>()
function preview(id?:number){
  if(id!=null&&!related.value.some(r=>r.next.id===id))return false
  reading.value=true
  speed=0
  previewId.value=id
  request()
  return true
}
function visit(){
  if(!current.value||!peek.value)return
  origin.value={id:current.value.node.id,name:current.value.node.nodeName,x:lon,y:lat,zoom:zoom.value,preview:peek.value.id}
  emit('choose',peek.value.id)
  reading.value=false
  hover=undefined
}
let restore:number|undefined
function back(){
  if(!origin.value)return
  const original=origin.value
  origin.value=undefined
  restore=original.id
  goal={lon:original.x,lat:original.y}
  hover=undefined;speed=0
  zoom.value=original.zoom
  previewId.value=original.preview
  reading.value=true
  emit('choose',original.id)
  request()
}
function direct(id:number){
  reading.value=false
  origin.value=undefined
  emit('choose',id)
}
let width=0,height=0,frame=0,lon=0,lat=.2,speed=0
let hits:{id:number;x:number;y:number;w:number}[]=[]
let drag:{x:number;y:number;distance:number;id:number}|undefined
let goal:{lon:number;lat:number}|undefined,hover:number|undefined
let observer:ResizeObserver|undefined
const reduced=()=>window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
function request(){ if(!frame) frame=requestAnimationFrame(render) }
let accentAt=0
function center(){
  accentAt=performance.now()
  goal=current.value||stars.value[0]
  speed=0
  request()
}
function reset(){zoom.value=1;center()}
defineExpose({reset,center,preview})
function render(time:number){
  frame=0
  const ctx=layer.value?.getContext('2d')
  if(!ctx || !width || !height)return
  if(goal){
    const delta=goal.lon-lon
    const dx=Math.atan2(Math.sin(delta),Math.cos(delta)),dy=goal.lat-lat
    const step=reduced()||Math.abs(dx)+Math.abs(dy)<.003?1:.155
    lon+=dx*step;lat+=dy*step
    if(step===1)goal=undefined
    else request()
  }else if(!drag && !reduced() && Math.abs(speed)>.0008){
    lon+=speed;speed*=.91;request()
  }
  const pulse=reduced()||drag ? 1 : Math.min(1,Math.max(0,(time-accentAt)/1550))
  hits=drawGlobe(ctx,{width,height,scale:zoom.value,lon,lat,stars:stars.value,links:links.value,
    selected:props.selected,hover:reading.value?previewId.value:hover,pulse})
  if(pulse<1)request()
}
watch([reading,previewId],request)
function hit(e:PointerEvent){
  const rect=layer.value!.getBoundingClientRect()
  const x=e.clientX-rect.left,y=e.clientY-rect.top
  let min=14,id:number|undefined
  for(const p of hits){
    const d=Math.hypot(Math.max(0,Math.abs(p.x-x)-p.w/2),p.y-y)
    if(d<min){min=d;id=p.id}
  }
  return id
}
function start(e:PointerEvent){
  if(!e.isPrimary||e.button!==0)return
  layer.value?.setPointerCapture(e.pointerId)
  goal=undefined;speed=0
  drag={x:e.clientX,y:e.clientY,distance:0,id:e.pointerId}
}
function move(e:PointerEvent){
  if(!drag){
    const next=hit(e)
    if(hover!==next){hover=next;request()}
    if(layer.value)layer.value.style.cursor=next==null?'grab':'pointer'
    return
  }
  if(drag.id!==e.pointerId)return
  hover=undefined
  const dx=e.clientX-drag.x,dy=e.clientY-drag.y
  drag.x=e.clientX;drag.y=e.clientY;drag.distance+=Math.hypot(dx,dy)
  speed=-dx*.006;lon+=speed;lat=Math.max(-1.55,Math.min(1.55,lat+dy*.006))
  request()
}
function release(e:PointerEvent){
  if(!drag||drag.id!==e.pointerId)return
  const id=drag.distance<6?hit(e):undefined
  drag=undefined
  if(id!==undefined){
    if(id===props.selected){center();preview()}
    else direct(id)
  }
  request()
}
function adjust(value:number){zoom.value=Number(Math.max(.65,Math.min(2,zoom.value+value)).toFixed(2));request()}
function step(n:number){
  const rows=stars.value
  hover=undefined
  const start=rows.findIndex(p=>p.node.id===props.selected)
  const target=rows[start<0?(n>0?0:rows.length-1):(start+n+rows.length)%rows.length]
  if(target)direct(target.node.id)
}
watch([stars,current,links],()=>{
  if(restore!=null&&props.selected===restore){restore=undefined;return}
  if(origin.value&&props.selected!==origin.value.preview)origin.value=undefined
  reading.value=false
  previewId.value=undefined
  hover=undefined
  center()
})
onMounted(()=>{
  const el=layer.value!
  if(typeof ResizeObserver==='undefined'||typeof CanvasRenderingContext2D==='undefined')return emit('flat')
  if(!el.getContext('2d'))return emit('flat')
  observer=new ResizeObserver(([entry])=>{
    if(!entry)return
    width=entry.contentRect.width;height=entry.contentRect.height
    const dpr=Math.min(2,Math.max(width<970?2:1,window.devicePixelRatio||1))
    el.width=width*dpr;el.height=height*dpr
    el.getContext('2d')!.setTransform(dpr,0,0,dpr,0,0);request()
  })
  observer.observe(el);center()
})
onUnmounted(()=>{observer?.disconnect();cancelAnimationFrame(frame)})
</script>
<template>
  <section class="world" @keydown.esc="if(reading){$event.stopPropagation();reading=false}">
    <canvas ref="layer" tabindex="0" aria-label="立体知识图谱，左右键选择知识点，回车查看关联"
      @pointerdown="start" @pointermove="move" @pointerup="release" @pointercancel="drag=undefined"
      @pointerleave="hover=undefined; request()" @keydown.left.prevent="step(-1)" @keydown.right.prevent="step(1)"
      @keydown.enter.prevent="preview()"
      @wheel.ctrl.prevent="adjust($event.deltaY>0?-.12:.12)" />
    <header>
      <b>课堂展示 · {{nodes.length}} 个知识点</b><button v-if="wide" @click="emit('flat')">切至平面</button>
      <div class="zoom" role="group" aria-label="球面缩放">
        <button :disabled="zoom<=.65" aria-label="缩小球面" @click="adjust(-.2)">−</button><button aria-label="复位球面" title="复位球面" @click="reset">{{Math.round(zoom*100)}}%</button><button :disabled="zoom>=2" aria-label="放大球面" @click="adjust(.2)">＋</button>
      </div>
      <button @click="emit('expand')">{{wide?'退出大图':'放大视图'}}</button>
    </header>
    <aside v-if="reading&&current" class="relation" aria-label="预览关联知识点">
      <div class="tools"><strong>{{current.node.nodeName}}</strong><button @click="reading=false">收起</button></div>
      <div class="rail">
        <button v-for="r in related" :key="r.edge" :aria-pressed="r.next.id===previewId" @click="preview(r.next.id)">
          <small>{{r.label}}</small> {{r.next.nodeName}}
        </button>
        <p v-if="!related.length">暂无直接关联</p>
      </div>
      <article v-if="peek" aria-live="polite">
        <strong>{{peek.nodeName}}</strong>
        <p>{{peek.description||'暂无知识点说明'}}</p>
        <button class="turn" @click="visit">转到{{peek.nodeName}} →</button>
      </article>
      <button @click="emit('enter',current.node.id)">展开平面关联图</button>
    </aside>
    <footer v-else>
      <span v-if="!current" class="gesture">拖动旋转 · 点击知识点查看关联</span>
      <button v-if="origin" @click="back">← 返回{{origin.name}}</button>
      <button v-if="current" @click="preview()">查看「{{current.node.nodeName}}」关联　→</button>
      <span v-if="current&&!origin" class="key"><i/>先修方向　<em/>其他关系</span>
    </footer>
  </section>
</template>
<style scoped>
.world{position:absolute;inset:0;background:radial-gradient(ellipse at 49% 45%,#153956 0%,#0b2037 52%,#071729 88%);isolation:isolate;container-type:inline-size;color:#163f36;overflow:hidden}
canvas{display:block;position:absolute;inset:0;width:100%;height:100%;cursor:grab;touch-action:none}
canvas:active{cursor:grabbing!important}
header,footer{position:absolute;display:flex;align-items:center;gap:5px;left:14px;right:14px;pointer-events:none}
header{top:12px}header b{color:#d9eaf7;font-size:14px;letter-spacing:.1em;margin-right:auto}
footer{bottom:13px;justify-content:space-between;font-size:13px}
.world button,.world select{pointer-events:auto;cursor:pointer;font:500 13px/1.4 var(--ws-type,system-ui);padding:7px 10px;color:#214d43;background:#ffffffe8;border:1px solid #bdcec4;max-width:62%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;border-radius:4px}
.world button:hover,.world button[aria-pressed="true"]{background:#dcebe2;color:#112d2b}
.world button:disabled{opacity:.44;cursor:default}
.world :is(button,select):focus-visible{outline:2px solid #905229;outline-offset:2px}
.world :is(header,footer) :is(button,select) {
  background:#102a40de;
  color:#e2edf6;
  border:1px solid #8fc5e240;
  border-radius:10px;
  min-height:34px;
}
.world header select{color-scheme:dark}
.world header option{background:#11283d;color:#edf8ff}
.world :is(header,footer) :is(button,select):enabled:hover{background:#1e425c;border-color:#81ccbda6;color:white}
.world :is(header,footer) :is(button,select):focus-visible,.world canvas:focus-visible{outline:2px solid #ffda93;outline-offset:2px}
.zoom{display:flex;background:#102a40de;border:1px solid #8fc5e240;border-radius:10px}
 .world header .zoom button{font:500 15px var(--ws-mono,monospace);min-height:32px;min-width:31px;flex:1;max-width:none;background:none;border:none;padding:0}
 .world header .zoom button:nth-child(2){font-size:12px;min-width:42px;color:#cbe3f9}
.world footer button{background:#163947;border-color:#7ec3c577;color:#dafffb}
.world header select{max-width:min(37%,235px);min-width:0;margin-right:auto;font-weight:600}
.world .relation{position:absolute;bottom:14px;left:14px;width:min(322px,100% - 28px);max-height:calc(100% - 68px);overflow:auto;box-sizing:border-box;padding:17px 19px;background:rgba(16,42,64,.93);color:#f1f9ff;border:0;border-radius:18px;backdrop-filter:blur(16px);box-shadow:0 10px 30px #02102042;overscroll-behavior:contain}
.world .relation button{max-width:100%;white-space:normal;text-align:left;border:0;border-radius:10px;background:transparent;color:#9ce8df}
.world .relation .rail button{display:flex;align-items:center;gap:8px;flex:1 1 100%;color:#edf7ff;padding:7px 10px;background:#ffffff0c}
.world .relation .rail small{color:#96dbd5;flex-shrink:0}
.world .relation button:hover,.world .relation button[aria-pressed=true]{background:#2b5368;color:white}
.world .relation>button{padding:4px 0 1px}
.world .relation>button::after{content:' ↗'}
.world .relation button:focus-visible{outline-color:#ffda93}
.tools,.rail{display:flex;flex-wrap:wrap;align-items:center;gap:6px}
.tools{justify-content:space-between;margin-bottom:10px}
.tools strong{font-size:17px}.tools button{border:0;padding:5px}
.rail{margin-bottom:12px}
.relation p{font-size:14px;color:#d6e7ef;line-height:1.65;margin:5px 0 10px}
.relation article{padding-bottom:10px}
.relation small{opacity:.84}
.world .turn{color:#fffcf1;background:#1e5246;border-color:#1e5246}
.world .turn:hover{background:#123f34;color:white}
.gesture{color:#d5e9f8;margin:auto;font-size:13px}.key{font-size:12px;color:#b8d6ea;display:flex;align-items:center;gap:5px}
.key i,.key em{width:18px;border-top:1.5px solid #8bf0e6;position:relative}
.key i:after{content:"";position:absolute;right:0;top:-4px;width:6px;height:6px;border-top:1px solid;border-right:1px solid;transform:rotate(45deg)}
.key em{border-top-style:dashed}
@container(max-width:510px){.world header b,.world footer .key{display:none}.world button{max-width:100%}footer{justify-content:center}
 .world header{gap:4px;left:7px;right:7px}
 .world header select{flex:1;max-width:100%;padding-inline:4px;font-size:12px}
 .world header button{padding:7px 5px;font-size:12px;flex-shrink:0}
 .world header .zoom button{min-width:26px;font-size:13px}
 .world header{flex-wrap:wrap;justify-content:center}
 .world header select{flex-basis:134px}
 .world footer button{max-width:90%}
}
@container(max-width:365px){
 .world header select{flex-basis:100%;min-height:34px}
 .world header button{flex:1}
 .world header>button,.world header>.zoom{flex:1}
 .world header>.zoom{min-width:100px}
}
</style>

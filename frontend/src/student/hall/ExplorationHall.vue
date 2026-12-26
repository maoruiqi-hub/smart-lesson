<template>
  <section ref="viewport" class="exploration" aria-label="星火营地探索" :data-theme="theme">
    <div ref="stage" class="world">
      <canvas ref="canvas" :width="world.width" :height="world.height" tabindex="0"
        aria-label="方向键或 WASD 移动，靠近后按 F。也可以拖动或点按场景物件。"
        @pointerdown="startDrag" @pointermove="drag" @pointerup="release" @click="tapObject" @pointercancel="stopDrag" @lostpointercapture="stopDrag" />
      <button v-if="active" class="sign near" :style="labelPosition(active)" :aria-label="active.prompt"
        @click="interact(active)"><kbd>F</kbd>{{ active.target.action==='map' && gateLabel || active.name }}</button>
    </div>
    <span v-if="!active && !started" class="hint">WASD / 方向键或拖动移动 · 靠近按 F 或点按物件</span>
  </section>
</template>

<script setup>
import { ref, shallowRef, onMounted, onBeforeUnmount, watch } from 'vue'
import { quiet } from '../camp/display'
import { loadImages } from './assets'
import { cameraFor, sceneFor, move, nearby, themeAt } from './engine'
import { paint } from './render'

const props = defineProps({ gateLabel:String, manifest:Object, paused:Boolean, student:String, courseId:String })
const emit = defineEmits(['action','unavailable'])

const { manifest } = props
const { world } = manifest
const canvas = ref(null)
const viewport = ref(null), stage = ref(null), started = ref(false)
let observer, width, height
function followPlayer() {
  if (!width || !height) return
  const camera = cameraFor(world,player,width,height)
  stage.value.style.transform = 'translate3d(' + -camera.x + 'px,' + -camera.y + 'px,0)'
  stage.value.style.setProperty('--pan-y',camera.y+'px')
}
function resize() {
  // The shared ResizeObserver debounce can fire once after navigation.
  if (disposed || !viewport.value || !stage.value) return
  width = viewport.value.clientWidth
  height = viewport.value.clientHeight
  const camera = cameraFor(world,player,width,height)
  stage.value.style.width = camera.width+'px'
  stage.value.style.height = camera.height+'px'
  followPlayer()
}
const active = shallowRef(null)
const theme = ref(themeAt(manifest.timeOfDay, new Date().getHours()))
const player = { ...world.spawn }
const storageKey = 'hall:'+JSON.stringify([props.student,props.courseId,manifest.schemaVersion])
let scene, images, frame, disposed = false
let lastPaint = 0, previous = 0, elapsed = 0, walking = false, rendered = false
let origin = null, stick = null, tapped = false
const keys = new Set()
const directions = {
  KeyW:'up', ArrowUp:'up', KeyS:'down', ArrowDown:'down',
  KeyA:'left', ArrowLeft:'left', KeyD:'right', ArrowRight:'right'
}
function labelPosition(item) {
  const { x,y } = item.labelPoint
  // Keep labels clear of the HUD and of each other on short landscape screens.
  const row = item.layer === 'wall' ? '0px' : 'var(--row-gap)'
  return {
    left:x/world.width*100+'%',
    top:'max('+y/world.height*100+'%, var(--label-top) + var(--pan-y) + '+row+')'
  }
}
function interact(item) {
  if (props.paused || !item) return
  reset()
  emit('action', item.target.action)
}
function keydown(event) {
  if (props.paused || event.isComposing || event.ctrlKey || event.metaKey || event.altKey ||
      event.target.closest?.('input,select,textarea,[contenteditable=true],dialog')) return
  if (event.code === 'KeyF' && active.value) {
    event.preventDefault()
    if (!event.repeat) interact(active.value)
  } else if (directions[event.code]) {
    event.preventDefault()
    keys.add(event.code)
  }
}
function keyup(event) { keys.delete(event.code) }
function startDrag(event) {
  if (props.paused || !event.isPrimary || event.button !== 0) return
  tapped = false
  canvas.value.setPointerCapture(event.pointerId)
  origin = { x:event.clientX, y:event.clientY, id:event.pointerId }
}
function drag(event) {
  if (event.pointerId !== origin?.id) return
  const x = event.clientX-origin.x, y = event.clientY-origin.y
  stick = Math.hypot(x,y)>6 ? {x,y} : null
  if (stick) origin.dragged = true
}
function release(event) {
  if (event.pointerId !== origin?.id) return
  tapped = !origin.dragged && Math.hypot(event.clientX-origin.x,event.clientY-origin.y)<=6
  stopDrag()
}
// Wait for click so the same touch cannot dismiss a newly opened dialog.
function tapObject(event) {
  if (!tapped || !rendered) return
  tapped = false
  // Use the transformed canvas bounds so a tap follows the camera on every aspect ratio.
  const rect = canvas.value.getBoundingClientRect()
  const x = (event.clientX-rect.left)*world.width/rect.width
  const y = (event.clientY-rect.top)*world.height/rect.height
  const item = manifest.entities.find(o => {
    const left = o.x-o.renderWidth*o.anchor.x, top = o.y-o.renderHeight*o.anchor.y
    return x>=left && x<=left+o.renderWidth && y>=top && y<=top+o.renderHeight
  })
  interact(item)
}
function stopDrag() { origin = stick = null }
function reset() { keys.clear(); stopDrag(); previous = 0 }
function remember() {
  if (!scene) return
  try { sessionStorage.setItem(storageKey, JSON.stringify(player)) } catch { /* storage disabled */ }
}
watch(() => props.paused, reset)
function updateTheme() {
  theme.value = themeAt(manifest.timeOfDay, new Date().getHours())
  scene = sceneFor(manifest,theme.value)
  if (!scene.canStand(player)) Object.assign(player,world.spawn)
}
function tick(now) {
  if (disposed) return
  const dt = previous ? Math.min((now-previous)/1000,.06) : 0
  previous = now
  const pressed = new Set(Array.from(keys, code => directions[code]))
  const x = stick?.x ?? (Number(pressed.has('right')) - Number(pressed.has('left')))
  const y = stick?.y ?? (Number(pressed.has('down')) - Number(pressed.has('up')))
  const step = world.width * .19 * dt / (Math.hypot(x,y) || 1)
  const dir = player.dir
  const moving = !props.paused && move(player,x*step,y*step,scene.canStand)
  if (moving) { started.value = true; followPlayer() }
  const changed = walking !== moving || player.dir !== dir
  elapsed = changed ? 0 : elapsed+dt
  walking = moving
  active.value = nearby(player,manifest.entities)
  if (!rendered || !props.paused && (changed || moving || (!quiet.value && now-lastPaint >= 50))) {
    lastPaint = now
    const ok = paint(canvas.value.getContext('2d'),manifest,images,scene,player,active.value,
      quiet.value ? 0 : now/1000, quiet.value ? 0 : elapsed, walking && !quiet.value)
    if (!ok) return emit('unavailable')
    rendered = true
  }
  frame = requestAnimationFrame(tick)
}
let clock, hintTimer
onMounted(async () => {
  resize()
  if (typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(resize)
    observer.observe(viewport.value)
  }
  images = await loadImages(manifest)
  if (disposed) return
  if (!canvas.value.getContext("2d") || !images.has(manifest.hero.spriteSheet) || manifest.entities.some(e => e.sprite.idle && !images.has(e.sprite.idle))) return emit('unavailable')
  updateTheme()
  try {
    const saved = JSON.parse(sessionStorage.getItem(storageKey))
    if (Number.isFinite(saved?.x) && Number.isFinite(saved?.y) && Object.hasOwn(manifest.hero.directions,saved.dir) && scene.canStand(saved)) Object.assign(player,saved)
  } catch { /* The spawn point is valid without session storage. */ }
  active.value = nearby(player,manifest.entities)
  followPlayer()
  hintTimer = setTimeout(() => { started.value = true }, 5000)
  clock = setInterval(() => {
    if (themeAt(manifest.timeOfDay,new Date().getHours()) !== theme.value) {
      updateTheme()
      rendered = false
    }
  }, 1000)
  window.addEventListener('keydown',keydown)
  window.addEventListener('keyup',keyup)
  window.addEventListener('blur',reset)
  window.addEventListener('pagehide',remember)
  document.addEventListener('visibilitychange',reset)
  frame = requestAnimationFrame(tick)
})
onBeforeUnmount(() => {
  disposed = true
  remember()
  observer?.disconnect()
  clearTimeout(hintTimer)
  clearInterval(clock)
  cancelAnimationFrame(frame)
  window.removeEventListener('keydown',keydown)
  window.removeEventListener('keyup',keyup)
  window.removeEventListener('blur',reset)
  window.removeEventListener('pagehide',remember)
  document.removeEventListener('visibilitychange',reset)
})
</script>

<style scoped>
.exploration {position:absolute;inset:0;overflow:clip;background:#16212b;--label-top:82px;--row-gap:40px}
.world {position:absolute;left:0;top:0;will-change:transform}
canvas {width:100%;height:100%;display:block;touch-action:none;user-select:none}
.world .sign {border:1px solid #fff1bc;border-radius:20px;padding:4px 12px;min-height:32px;font-weight:bold}
.world .sign {position:absolute;transform:translate(-50%,-50%);font-size:clamp(12px,1vw,16px);white-space:nowrap}
.world .sign.near {background:#ffdea0;color:#33200f;box-shadow:0 2px 5px #43240566,0 0 14px #ffd47288}
kbd {border:1px solid;border-radius:5px;padding:1px 4px;margin-right:4px}
.hint {position:absolute;bottom:2%;left:50%;transform:translateX(-50%);pointer-events:none;
  background:#14242bd9;color:#fff4db;border-radius:22px;padding:6px 16px;font-size:14px;white-space:nowrap}
@media(max-height:540px),(max-width:760px) {
  .exploration {--label-top:59px;--row-gap:34px}
  .world .sign {padding:1px 7px;min-height:28px}
  .hint {font-size:12px;padding:4px 8px}
}
</style>

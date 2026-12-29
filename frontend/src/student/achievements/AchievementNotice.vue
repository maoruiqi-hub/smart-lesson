<template>
  <Teleport to="body">
    <Transition name="award" mode="out-in">
      <aside v-if="current" :key="current.id" class="achievement-notice" role="status" aria-live="polite"
        @pointerenter="pause" @pointerleave="resume" @focusin="pause" @focusout="resume">
        <span class="shine" aria-hidden="true" />
        <button class="reveal" :aria-label="`获得成就 ${current.name}，查看勋章墙`" @click="open">
          <Insignia :item="current" />
          <span class="copy"><small>成就达成</small><strong>{{ current.name }}</strong><span>{{ current.description }}</span></span>
        </button>
        <button class="dismiss" aria-label="关闭成就提示" @click="next">×</button>
      </aside>
    </Transition>
  </Teleport>
</template>
<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import api from '../../api'
import { destination } from '../tower/navigation'
import { changesProgress, unlockReport } from './badges'
import { newAwards, readCollection } from './collection'
import Insignia from './Insignia.vue'
const props = defineProps({ studentNo: String, courseCode: String })
const router = useRouter(), current = ref(null), collect = newAwards(), pending = []
let timer, retry, disposed = false
function pause() { clearTimeout(timer) }
function resume() {
  pause()
  if (current.value && !document.hidden && !disposed) timer = setTimeout(next, 4800)
}
function next() {
  current.value = pending.shift() || null
  resume()
}
function open() {
  const context = current.value.context
  pending.length = 0
  next()
  router.push(destination('achievements', { courseId: props.courseCode, ...context }))
}
// Preserve the silent baseline across in-course navigation. Stale responses cannot cross students or courses.
async function refresh(context = {}, again = false) {
  if (disposed) return
  const { groups, incomplete } = await readCollection(props.studentNo, props.courseCode)
  if (disposed) return
  for (const item of collect(groups)) pending.push({ ...item, context })
  if (!current.value) next()
  if (incomplete && !again) schedule(context)
}
function schedule(context) {
  clearTimeout(retry)
  retry = setTimeout(() => { queue = queue.then(() => refresh(context, true)).catch(() => {}) }, 1500)
}
let queue = refresh().catch(() => {})
const listener = api.interceptors.response.use(response => {
  if (changesProgress(response)) {
    const context = unlockReport(response)
    queue = queue.then(() => refresh(context)).catch(() => {})
    // Profile medals may be committed after the learning transaction.
    schedule(context)
  }
  return response
})
document.addEventListener('visibilitychange', resume)
onBeforeUnmount(() => {
  disposed = true
  api.interceptors.response.eject(listener)
  document.removeEventListener('visibilitychange', resume)
  clearTimeout(retry)
  pause()
})
</script>
<style scoped>
.achievement-notice {position:fixed;z-index:4100;top:max(18px,env(safe-area-inset-top));left:50%;transform:translateX(-50%);width:min(422px,calc(100vw - 28px));box-sizing:border-box;display:flex;align-items:center;color:#fff1cd;border:1px solid #e6b45f;border-radius:7px;background:radial-gradient(ellipse at 22% 100%,#88501db5,transparent 62%),linear-gradient(112deg,#382414fa,#211913fa 70%,#46301bf7);box-shadow:0 10px 32px #13090578,inset 0 0 0 3px #2f1c0e,inset 0 0 0 4px #ffc66877,0 0 26px #efaa413d}
.achievement-notice:before,.achievement-notice:after {content:'';position:absolute;top:50%;width:11px;height:11px;transform:translateY(-50%) rotate(45deg);border:2px solid #f7d889;background:#a36c27;box-shadow:0 0 10px #ffdb7c}
.achievement-notice:before{left:-8px}.achievement-notice:after{right:-8px}
.achievement-notice button {background:none;border:none;color:inherit;cursor:pointer}
.reveal {display:flex;align-items:center;flex:1;min-width:0;gap:12px;padding:10px 0 10px 20px;text-align:left}
.reveal .insignia {width:72px;filter:drop-shadow(0 0 12px #edbe5c77)}
.copy {min-width:0;display:grid;gap:3px;flex:1;text-align:center}
.copy small {color:#ffce73;font:600 13px/1.4 'Microsoft YaHei',sans-serif;letter-spacing:.28em;display:flex;align-items:center;gap:9px;justify-content:center}
.copy small:before,.copy small:after {content:'';height:1px;width:24%;background:linear-gradient(90deg,transparent,#ddad5a)}
.copy small:after {transform:rotate(180deg)}
.copy strong {font:700 22px/1.3 'STSong','SimSun',serif;letter-spacing:.08em;overflow-wrap:anywhere}
.copy span {font:13px/1.5 'Microsoft YaHei',sans-serif;color:#f1d5ae;overflow-wrap:anywhere}
.dismiss {font:20px Georgia;align-self:stretch;width:42px}
.shine {pointer-events:none;position:absolute;inset:0;overflow:hidden}
.shine:before {content:'';display:block;width:32%;height:100%;background:linear-gradient(105deg,transparent,#fff4ba42,transparent);transform:translateX(-100%);animation:glint 1.05s .18s ease-out both}
@keyframes glint {to{transform:translateX(340%)}}
.award-enter-active {transition:opacity .28s,transform .52s cubic-bezier(.17,.88,.3,1.18)}
.award-leave-active {transition:opacity .24s,transform .24s}
.award-enter-from,.award-leave-to {opacity:0;transform:translate(-50%,-20px) scale(.84)}
@media(max-width:540px),(max-height:500px){.reveal .insignia{width:50px}.copy strong{font-size:18px}.reveal{padding:7px 0 7px 14px;gap:6px}.copy span{font-size:12px}.achievement-notice{top:8px}}
@media(prefers-reduced-motion:reduce){.achievement-notice,.shine:before{animation:none;transition:none}}
:global(.camp-quiet .achievement-notice),:global(.camp-quiet .achievement-notice .shine:before){animation:none;transition:none}
</style>

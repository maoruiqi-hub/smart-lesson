<template>
  <aside v-if="unlocked.length" class="achievement-notice" role="status" aria-live="polite">
    <button class="reveal" @click="open">
      <Stamp :id="stamps[unlocked[0].id]"/>
      <span><small>获得成就　·　查看成长档案 ›</small><b>{{ unlocked.map(item=>item.name).join('、') }}</b></span>
    </button>
    <button class="dismiss" aria-label="关闭成就提示" @click="clear">×</button>
  </aside>
</template>
<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import api from '../../api'
import Stamp from '../camp/Stamp.vue'
import { destination } from '../tower/navigation'
import { changesProgress, loadBadges, stamps, unlockReport } from './badges'
const props = defineProps({ studentNo: String, courseCode: String })
const router = useRouter()
const unlocked = ref([])
let seen, timer, disposed = false, origin = {}
function clear() {
  clearTimeout(timer)
  unlocked.value = []
}
function open() {
  clear()
  router.push(destination('achievements', { courseId: props.courseCode, ...origin }))
}
// The layout keys this component by student and course. Establish a silent historical
// baseline once and serialize updates so late responses cannot announce old rewards.
async function refresh(context = {}) {
  if (disposed) return
  const all = await loadBadges(props.studentNo, props.courseCode)
  if (disposed) return
  const earned = all.filter(item => item.earnedAt)
  const fresh = seen ? earned.filter(item => !seen.has(item.id)) : []
  seen = new Set(earned.map(item => item.id))
  if (!fresh.length) return
  clearTimeout(timer)
  origin = context
  unlocked.value = fresh
  timer = setTimeout(clear, 5200)
}
let queue = refresh().catch(() => {})
const listener = api.interceptors.response.use(response => {
  if (changesProgress(response)) {
    const context = unlockReport(response)
    queue = queue.then(() => refresh(context)).catch(() => {})
  }
  return response
})
onBeforeUnmount(() => {
  disposed = true
  api.interceptors.response.eject(listener)
  clear()
})
</script>
<style scoped>
.achievement-notice{position:fixed;z-index:2030;top:clamp(70px,12vh,105px);right:clamp(10px,3vw,38px);display:flex;max-width:calc(100vw - 20px);color:#ffdb93;border:1px solid #bd995f;background:#172322fa;box-shadow:0 6px 24px #0007;border-radius:6px}
.achievement-notice button{background:none;color:inherit;cursor:pointer;border:0;text-align:left}
.reveal{display:flex;gap:14px;align-items:center;padding:14px 10px 14px 19px}
.reveal small{display:block;color:#ded5be;margin-bottom:4px;font-size:12px}.reveal b{font:600 18px 'STSong','SimSun',serif}
.reveal .stamp{width:36px;height:36px;flex:none;background:currentColor;mask:url('../../assets/game/camp-stamps.png') var(--u) var(--v)/400% 400% no-repeat}
.dismiss{padding:0 14px;font-size:20px}
/* Keep the title and the answer buttons clear when the results screen opens. */
@media(max-width:960px), (max-height:600px) {
  .achievement-notice:has(~ .report) {top:6px;left:50%;right:auto;transform:translateX(-50%);width:max-content;max-width:42vw}
  .achievement-notice:has(~ .report) .reveal {padding:9px 0 9px 10px;min-width:0;gap:6px}
  .achievement-notice:has(~ .report) .reveal small {display:none}
  .achievement-notice:has(~ .report) .reveal span {min-width:0}
  .achievement-notice:has(~ .report) .reveal b {display:block;font-size:14px;white-space:nowrap;text-overflow:ellipsis;overflow:hidden}
  .achievement-notice:has(~ .report) .stamp {width:23px;height:23px}
  .achievement-notice:has(~ .report) .dismiss {padding:0 9px}
}
@media(orientation:landscape) and (max-height:540px) {
  .achievement-notice:has(~ .report) {top:auto;bottom:10px;left:8px;max-width:19vw;transform:none}
}
</style>

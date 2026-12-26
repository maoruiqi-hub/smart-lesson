<template>
  <section class="report-scene" :class="{boss:report?.roomType==='boss', lost:report?.outcome==='failed' && !report.review}" aria-label="关卡结算">
    <div class="scene-art" aria-hidden="true">
      <div class="hero-sprite"><WitchActor :pose="report?.outcome==='failed' ? 'hurt' : report ? 'cheer' : 'idle'"/></div>
      <div class="foe-sprite" :class="[report?.roomType, {defeated:report?.outcome==='defeated'}]"/>
    </div>
    <nav class="report-tools" aria-label="其他去向">
      <button v-if="currentRun?.status==='active' && currentRun.journey && !report?.review" @click="emit('home')"><ArrowLeft aria-hidden="true"/>返回营地</button>
      <button @click="emit('history')"><Clock aria-hidden="true"/>历次战报</button>
    </nav>
    <div v-if="report" class="settlement">
      <div class="outcome" aria-live="polite">
        <div class="room-name">
          <span v-if="currentRun">第 {{ battleNumber(currentRun) }} 关　·　</span>{{ report.title }}
        </div>
        <h1>{{ summary.title }}</h1>
        <p v-if="summary.note">{{ summary.note }}</p>
      </div>
      <dl class="results">
        <div>
          <dt>{{ report.practiceTurns?.length ? '挑战答对' : '答对题数' }}</dt>
          <dd v-if="report.answeredCount">{{ report.correctCount }} <small>/ {{ report.answeredCount }}</small></dd>
          <dd v-else><small>未作答</small></dd>
        </div>
        <div v-if="mastery.length===1">
          <dt :title="mastery[0][0]">掌握度变化</dt>
          <dd :class="tone(mastery[0][1])">{{ signed(mastery[0][1]) }}</dd>
        </div>
        <div v-else-if="questions.length">
          <dt>最高连击</dt><dd>{{ bestCombo }} <small>次</small></dd>
        </div>
        <div v-if="!report.review">
          <dt>获得金币</dt>
          <dd class="reward"><Stamp :id="9"/>{{ signed(report.coinsEarned) }}</dd>
        </div>
        <div v-if="currentRun && !report.review">
          <dt>剩余生命</dt>
          <dd>{{ currentRun.battle.life }}<small v-if="report.lifeDelta" class="change" :class="tone(report.lifeDelta)">({{ signed(report.lifeDelta) }})</small></dd>
        </div>
        <div v-else-if="!report.review">
          <dt>生命变化</dt><dd :class="tone(report.lifeDelta)">{{ signed(report.lifeDelta) }}</dd>
        </div>
        <div v-else><dt>待复习</dt><dd>{{ misses.length }} <small>题</small></dd></div>
      </dl>
      <div class="recap">
        <div v-for="group in groups" :key="group.key" class="turn-line">
          <span>{{ groups.length===1 ? '本场作答' : group.label }}</span>
          <div class="turns">
            <button v-for="{turn,key} in group.questions" :key="key" :class="turn.correct?'right':'wrong'"
              :aria-label="`${group.label}第 ${turn.turnIndex} 题，${turn.correct?'答对':'答错'}，查看答案`" aria-haspopup="dialog"
              @click="openReview(key)">{{ turn.turnIndex }} <span aria-hidden="true">{{ turn.correct?'✓':'×' }}</span></button>
          </div>
          <button v-if="group===groups[0]" class="more" aria-haspopup="dialog" @click="openReview()">答题回顾 <ArrowRight aria-hidden="true"/></button>
        </div>
        <button v-if="!groups.length" class="more" @click="openReview()">查看战斗明细 <ArrowRight aria-hidden="true"/></button>
        <p v-if="misses.length" class="focus-note">
          <span>{{ pointNote || `有 ${misses.length} 道错题，点题号查看答案。` }}</span>
          <button class="more" @click="emit('mistakes',report)">查看错题 <ArrowRight aria-hidden="true"/></button>
        </p>
        <p v-else-if="questions.length" class="focus-note"><span>{{ report.outcome==='failed' ? '已答的题目全部正确。' : '本场全部答对' }}</span>
          <button class="more" @click="emit('achievements')">查看成就 <ArrowRight aria-hidden="true"/></button>
        </p>
      </div>
    </div>
    <div v-else class="settlement" role="status">
      <p v-if="loading">正在读取战报…</p>
      <template v-else><p>暂时无法读取战报，已结算的奖励会保留。</p><button class="link" @click="retry">重新读取</button></template>
    </div>
    <slot/>
    <ReportReview v-if="report && reviewing" :report="report" :initial="initial" :misses="misses.length" :paused="paused" :loading="loading"
      @retry="retry" @close="reviewing=false" @learn="id=>emit('learn',id,report)" @mistakes="emit('mistakes',report)"/>
  </section>
</template>
<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { ArrowLeft, ArrowRight, Clock } from '@element-plus/icons-vue'
import { getStudentId } from '../../utils/authContext'
import { getKnowledgePointDetail } from '../../api'
import Stamp from '../camp/Stamp.vue'
import ReportReview from './ReportReview.vue'
import WitchActor from './WitchActor.vue'
import { battleReport } from './api'
import { battleNumber, reportSummary, reportQuestions, settledReport } from './model'

const emit = defineEmits(['mistakes', 'learn', 'history', 'achievements', 'home'])
const props = defineProps({ run: Object, evaluationId: String, currentRun: Object })
const report = ref(settledReport(props.currentRun))
const summary = computed(() => reportSummary(report.value, props.currentRun))
const groups = computed(() => report.value ? reportQuestions(report.value) : [])
const questions = computed(() => groups.value.flatMap(g => g.questions))
const misses = computed(() => questions.value.filter(q => !q.turn.correct))
const mastery = computed(() => Object.entries(report.value.masteryChanges || {}))
const bestCombo = computed(() => {
  let best = 0, combo = 0
  for (const turn of report.value.turns || []) {
    combo = turn.correct ? combo + 1 : 0
    best = Math.max(best,combo)
  }
  return best
})
const signed = n => n > 0 ? `+${n}` : n || 0
const tone = n => n > 0 ? 'right' : n < 0 ? 'wrong' : ''
const reviewing = ref(false), initial = ref('')
function openReview(key) {
  initial.value = key || ''
  reviewing.value = true
}
const pointNote = ref('')
const student = getStudentId()
const loading = ref(true)
const controller = new AbortController()
// One short course-authored reminder for the most frequently missed topic.
const focusPoint = computed(() => {
  const counts = new Map()
  for (const {turn} of misses.value) {
    if (turn.kpId) counts.set(turn.kpId, (counts.get(turn.kpId) || 0) + 1)
  }
  return [...counts].sort((a,b) => b[1] - a[1])[0]?.[0]
})
watch(focusPoint, async id => {
  pointNote.value = ''
  if (!id) return
  try {
    const {data} = await getKnowledgePointDetail(encodeURIComponent(id))
    const point = data.data
    if (controller.signal.aborted || id !== focusPoint.value || getStudentId() !== student ||
        data.code !== 200 || String(point?.courseCode) !== String(props.run.courseCode)) return
    const note = point.description?.trim().split(/[。！？\n]/)[0]
    pointNote.value = note && note.length <= 46 ? `${note}。` : point.name ? `建议复习「${point.name}」` : ''
  } catch { /* The question review stays available without course notes. */ }
}, {immediate:true})
let timer, attempts = 0
const paused = ref(false)
function retry() {
  attempts = 0
  load()
}
async function load() {
  loading.value = true
  paused.value = false
  try {
    const {data} = await battleReport(student, props.run, props.evaluationId, controller.signal)
    if (data.code === 200 && data.data?.evaluationId === props.evaluationId && getStudentId() === student) {
      report.value = data.data
      if (data.data.ai?.status === 'pending' && !controller.signal.aborted) {
        if (++attempts < 12) timer = setTimeout(load, 2500)
        else paused.value = true
      }
    } else paused.value = true
  } catch {
    paused.value = true
  } finally { loading.value = false }
}
onMounted(load)
onBeforeUnmount(() => {
  clearTimeout(timer)
  controller.abort()
})
</script>
<style scoped>
.report-scene {
  --body: min(55vw, 790px);
  --gold-rule: linear-gradient(90deg, transparent, #b98d534d 12%, #edce91b8 50%, #b98d534d 88%, transparent);
  --space: clamp(16px, 4.5svh, 56px);
  --ink: #fff2d5;
  position:relative;isolation:isolate;flex:1;min-height:100svh;
  display:flex;flex-direction:column;align-items:center;justify-content:center;
  padding:clamp(72px,10svh,116px) 0 clamp(44px,8svh,100px);
  color:var(--ink);background:#0c1214;font-variant-numeric:tabular-nums;
}
.scene-art,.scene-art::after,.scene-art::before {position:absolute;inset:0;pointer-events:none}
.scene-art {z-index:-1;overflow:hidden;background:var(--arena) center/cover no-repeat}
.boss .scene-art {background-image:var(--boss)}
.scene-art::before {content:'';background:linear-gradient(180deg,#05080db5,transparent 24%,#050a0b45 65%,#050807c7 96%)}
.scene-art::after {
  content:'';background:radial-gradient(ellipse 45% 90% at 50% 51%,#081011fa 5%,#081011de 52%,#080d0f33 93%),linear-gradient(0deg,#04080991,transparent 40%);
}
.hero-sprite,.foe-sprite {position:absolute;filter:drop-shadow(0 12px 7px #07050491);transform:translateX(-50%)}
.hero-sprite {left:15%;width:min(23vw,43svh);aspect-ratio:1;bottom:24%}
.foe-sprite {left:85%;width:min(24vw,41svh);aspect-ratio:1;bottom:28%;background:var(--foes) left center/300% 100% no-repeat}
.foe-sprite.elite,.foe-sprite.event {background-position:center;bottom:23%;width:min(21vw,35svh)}
.foe-sprite.boss {background-position:right;bottom:20%}
.foe-sprite.defeated {opacity:.58;filter:grayscale(.65)}
.report-tools {position:absolute;left:3.3vw;right:3.3vw;top:clamp(10px,3svh,32px);display:flex;align-items:center;gap:25px}
.report-tools button {color:#eee1c7;font-size:15px;gap:7px;text-shadow:0 2px 4px #000}
.report-tools button:last-child {margin-left:auto}
.report-tools svg,.recap svg {width:1.14em;height:1.14em;stroke:currentColor;stroke-width:26}
.settlement {display:flex;flex-direction:column;align-items:center;width:100%;text-align:center}
.outcome {width:var(--body);text-shadow:0 2px 8px #0006}
.room-name {font:600 clamp(17px,1.5vw,24px)/1.6 var(--serif);letter-spacing:.08em;color:#f2e4c8;overflow-wrap:anywhere}
.outcome h1 {
  display:flex;align-items:center;justify-content:center;gap:.48em;
  font:750 clamp(40px,min(5vw,8svh),80px)/1.4 var(--serif);color:#ffe0a3;letter-spacing:.16em;
  margin:4px 0 6px;text-shadow:0 0 23px #f3af4c26,0 1px 5px #271c0b;
}
.outcome h1::before,.outcome h1::after {content:'';width:min(10vw,160px);height:1px;background:linear-gradient(90deg,transparent,#e2bf77)}
.outcome h1::before {margin-right:.16em}
.outcome h1::after {transform:rotate(180deg)}
.lost h1 {color:#ffc3ae}
.outcome p {font:400 clamp(15px,1.24vw,20px)/1.65 'Microsoft YaHei UI',sans-serif;letter-spacing:.035em;color:#e2ddce;text-wrap:balance;overflow-wrap:anywhere}
.results {
  width:var(--body);display:flex;justify-content:center;align-items:stretch;
  background:var(--gold-rule) top/100% 1px no-repeat,var(--gold-rule) bottom/100% 1px no-repeat,
             linear-gradient(90deg,transparent,#ebc68709 22%,#ebc68709 78%,transparent);
  margin:calc(var(--space) * .95) 0 calc(var(--space) * .78);padding:clamp(16px,3.05svh,38px) 0;
}
.results > div {position:relative;flex:1}
.results > div + div::before {content:'';position:absolute;left:0;top:15%;height:70%;width:1px;background:linear-gradient(transparent,#b3936287,transparent)}
.results dt {font-size:clamp(14px,1.16vw,19px);color:#d3c9b7;letter-spacing:.05em}
.results dd {font:600 clamp(30px,min(3.1vw,5.45svh),58px)/1.25 "Times New Roman",var(--serif);margin:6px 0 0;white-space:nowrap}
.results small {font:500 .64em "Times New Roman",var(--serif);color:#e5dccb}
.results .reward {color:#ffcf7b}
.results .stamp {width:.78em;height:.78em;margin-right:.18em;vertical-align:-.02em}
.results .change {margin-left:.24em;font-size:.53em}
.results .right {color:#a2dabb}.results .wrong {color:#f4ac92}
.recap {width:min(46vw,650px);display:grid;gap:10px;text-align:left;font-size:clamp(14px,1.15vw,18px)}
.turn-line,.recap .focus-note {display:flex;justify-content:space-between;align-items:center;gap:14px;color:#ece5d5}
.turn-line > span {white-space:nowrap}
.turns {flex:1;display:flex;gap:8px;flex-wrap:wrap}
.turns button {min-height:36px;min-width:clamp(44px,3.8vw,64px);gap:6px;border:1px solid;border-radius:4px;background:#0b111394;font:500 16px/1.25 Georgia,serif}
.turns button.wrong {color:#f3af98;border-color:#df967553;background:#723e2e36}
.turns button.right {color:#a0ddbf;border-color:#8cd6bc61;background:#28564842}
.turns button:hover {border-color:currentColor}
.turns button span {font:500 16px/1 'Segoe UI',sans-serif}
.recap .more {min-height:38px;gap:4px;color:var(--gold);white-space:nowrap;justify-self:center}
.recap .more:hover,.report-tools button:hover {text-decoration:underline;text-underline-offset:4px}
.recap .focus-note {color:#d2cebe;line-height:1.65;font-size:inherit;min-height:40px;margin:0}
.focus-note span {overflow-wrap:anywhere}
@media (max-width:1060px) {
  .report-scene {--body:min(65vw,650px)}
  .recap {width:57vw}.hero-sprite {left:12%}.foe-sprite {left:88%}
  .turns {gap:5px}.turns button {min-width:40px}
}
@media (max-width:740px), (max-aspect-ratio:4/5) {
  .report-scene {--body:min(92vw,570px);--space:clamp(14px,3.4svh,35px);padding:76px 0 max(30px,6svh)}
  .report-tools {left:5vw;right:5vw}.report-tools button {font-size:14px}
  .scene-art::after {background:linear-gradient(#080c0f33,#060e11a6 21%,#060e11ef 44%,#060f11e8 77%,#090e10a1)}
  .hero-sprite,.foe-sprite,.foe-sprite.elite,.foe-sprite.boss,.foe-sprite.event {bottom:auto;top:14%;width:min(23vw,20svh);height:auto}
  .hero-sprite {left:12%}
  .scene-art .foe-sprite {left:88%;height:auto;top:15%;width:22vw}
  .outcome {width:var(--body)}.outcome h1 {font-size:clamp(31px,8vw,50px);line-height:1.55}
  .outcome p {font-size:14px;letter-spacing:0}.room-name {font-size:16px}
  .results {padding-block:2.6svh}.results dt {font-size:clamp(13px,3.55vw,16px);letter-spacing:0}
  .results dd {font-size:clamp(22px,6.5vw,32px)}
  .results dd:has(.change) {font-size:clamp(20px,5.7vw,29px)}
  .recap {width:min(88vw,534px);gap:9px}.turn-line {display:grid;grid-template-columns:1fr auto;row-gap:3px}
  .turns {grid-row:2;grid-column:1 / -1;gap:7px}
  .turns button {flex:1;max-width:62px;min-height:38px}
  .recap .focus-note {font-size:14px;gap:8px;min-height:47px}
}
@media (orientation:landscape) and (max-height:540px) {
  .report-scene {--space:12px;--body:min(68vw,600px);padding:14px 0 16px}
  .report-tools {top:5px;left:2vw;right:2vw}.report-tools button {font-size:13px}
  .outcome h1 {font-size:31px;line-height:1.2;margin:3px 0}
  .outcome p,.room-name {font-size:14px}
  .results {padding:8px 0;margin:12px 0}.results dd {font-size:25px;margin:1px 0}
  .recap {gap:4px;width:var(--body)}.recap .focus-note,.recap .more,.turns button {min-height:30px}
  .turn-line {display:flex}.turns button {min-width:34px;font-size:14px;gap:3px}
}
@media(prefers-reduced-motion:no-preference) {
  .outcome,.results,.recap {animation:reveal .3s ease-out both}
  .results {animation-delay:.08s}.recap {animation-delay:.14s}
  @keyframes reveal {from {opacity:0;transform:translateY(6px)}}
}
</style>

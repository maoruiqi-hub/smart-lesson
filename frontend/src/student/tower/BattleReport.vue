<template>
  <section class="glass quest-panel ledger" aria-live="polite">
    <div class="spread"><span class="eyebrow">{{ report?.review ? '复习记录' : '本场战报' }}</span><button class="link" @click="emit('home')">回营地</button></div>
    <p v-if="loading&&!report">正在翻阅战报…</p>
    <template v-else-if="!report"><p>这份战报暂时无法读取，已结算的奖励会保留。</p><button class="btn" @click="retry">重新读取</button></template>
    <template v-if="report">
      <h1>{{report.title}}　<em>{{resultName(report)}}</em></h1>
      <div class="result-strip">
        <span v-if="report.answeredCount">答对 <strong>{{report.correctCount}} / {{report.answeredCount}}</strong></span>
        <span v-else>尚未作答</span>
        <span v-if="!report.review && report.coinsEarned">金币 <strong>+{{report.coinsEarned}}</strong></span>
        <span v-if="report.taken">消耗体力 <strong>{{report.taken}}</strong></span>
        <span v-if="report.absorbed">抵挡伤害 <strong>{{report.absorbed}}</strong></span>
        <span v-if="report.dealt">造成伤害 <strong>{{report.dealt}}</strong></span>
      </div>
      <p v-if="report.reason">{{report.review && report.reason==='abandoned'?'':reasons[report.reason]}}{{report.review?'复习不扣生命。':report.lifeDelta?`生命 ${report.lifeDelta}。`:'生命不变。'}}</p>
      <small v-if="!report.review && report.coinsEarned && (report.gold?.rush || report.gold?.kill)">
        过关 +{{report.gold.base}}<span v-if="report.gold.rush">　直攻 +{{report.gold.rush}}</span><span v-if="report.gold.kill">　击败 +{{report.gold.kill}}</span>
      </small>
      <span v-if="!report.reason && report.lifeDelta>0">生命 +{{report.lifeDelta}}</span>
      <div v-if="Object.keys(report.masteryChanges||{}).length" class="result-strip"><span v-for="(delta,kp) of report.masteryChanges" :key="kp">{{kp}}掌握度 <strong>{{delta===0?'不变':delta>0?'+'+delta:delta}}</strong></span></div>
      <p v-if="highlight" class="battle-recap">{{highlight}}</p>
      <div v-if="report.ai?.status==='success'" class="report-advice">
        <small>助教的复习建议</small>
        <p>{{report.ai.summary}} {{report.ai.action}}</p>
      </div>
      <p v-else-if="report.ai?.status==='pending' && !paused">正在整理复习建议，可先继续登塔。</p>
      <button v-else-if="paused" class="link" :disabled="loading" @click="retry">重新查看复习建议</button>
      <div v-else-if="reviewHint" class="report-advice">
        <small>复习提示</small>
        <p>{{ reviewHint }}</p>
      </div>
      <div v-if="misses" class="spread"><span>有 {{misses}} 道题值得再看看。</span><button class="link" @click="emit('mistakes', report)">查看本场错题 ›</button></div>
    </template>
    <slot/>
    <template v-if="report">
      <section v-for="block of groups" :key="block.label" class="turn-group">
        <div class="spread"><h3>{{block.label}}</h3><small>点题目查看答案</small></div>
        <details v-for="turn in block.turns" :key="turn.turnIndex" :open="!turn.correct">
          <summary><span :class="{red:!turn.correct}">{{turn.correct?'✓ 答对':'× 答错'}}</span>　{{turn.turnIndex}}. {{turn.stem}}</summary>
          <p v-for="(label,id) of turn.options" :key="id" :class="{'solution':turn.correctOptionIds.includes(id)}">{{id}}　{{label}}</p>
          <p>你的答案 {{ turn.answer.join('、') }}　正确答案 {{turn.correctOptionIds.join('、')}}</p>
          <button v-if="turn.kpId" class="link" @click="emit('learn',turn.kpId,report)">复习知识点 ›</button>
        </details>
      </section>
    </template>
  </section>
</template>
<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { getStudentId } from '../../utils/authContext'
import { battleReport } from './api'
import { resultName, battleReviewHint } from './model'
const emit=defineEmits(['mistakes','learn','home'])
const reasons={abandoned:'已撤退。',stamina_depleted:'体力已耗尽。',boss_alive:'还差一点就能击败守关骑士。'}
const groups=computed(()=>[
  {label:'备战三题',turns:report.value?.practiceTurns},
  {label:report.value?.outcome==='skipped'?'备战三题':'逐题回顾',turns:report.value?.turns},
].filter(g=>g.turns?.length))
const highlight=computed(()=>{
  const rows=report.value?.turns || []
  const block=rows.find(row=>row.shieldAbsorbed)
  if (block) return `第 ${block.turnIndex} 题，护盾挡下 ${block.shieldAbsorbed} 点伤害${block.damageTaken?'，只损失了 '+block.damageTaken+' 点体力。':'，体力没有减少。'}`
  const healed=rows.reduce((n,row)=>n+(row.lifeRecovered||0),0)
  if(healed) return `击败对手后，你又通过追击恢复了 ${healed} 点生命。`
  if(report.value?.outcome==='skipped') return '三题全对，守书鸮为你让开了路。'
  const hit=rows.find(row=>row.damageDealt===16)
  if(hit) return `第 ${hit.turnIndex} 题，你连续命中，一击打出 16 点伤害。`
  return ''
})
const misses=computed(()=>groups.value.flatMap(g=>g.turns).filter(t=>!t.correct).length)
const reviewHint = computed(() => battleReviewHint(report.value))
const props = defineProps({run:Object,evaluationId:String})
const student = getStudentId()
const report = ref(null)
const loading = ref(true)
const controller = new AbortController()
let timer, attempts=0
const paused=ref(false)
function retry() {
  attempts=0
  paused.value=false
  load()
}
async function load() {
  loading.value = true
  paused.value = false
  try {
    const {data} = await battleReport(student, props.run, props.evaluationId, controller.signal)
    if (data.code === 200 && data.data?.evaluationId === props.evaluationId && getStudentId() === student) {
      report.value = data.data
      if (data.data.ai?.status==='pending' && !controller.signal.aborted) {
        if (++attempts<12) timer=setTimeout(load,2500)
        else paused.value=true
      }
    } else paused.value=true
  } catch {
    paused.value = true
  } finally { loading.value = false }
}
onMounted(load)
onBeforeUnmount(()=>{
  clearTimeout(timer)
  controller.abort()
})
</script>

<template>
  <dialog ref="modal" class="review-book" aria-labelledby="review-title" @close="emit('close')" @click.self="modal.close()">
    <div class="review-head">
      <h2 id="review-title">答题回顾</h2>
      <button class="link" @click="modal.close()">返回结算 <span aria-hidden="true">×</span></button>
    </div>
    <article>
      <nav v-for="group in groups" :key="group.key" :aria-label="group.label">
        <b>{{ group.label }}</b>
        <button v-for="{key,turn} in group.questions" :key="key" class="index"
          :class="{missed:!turn.correct}" :aria-pressed="selected===key"
          :aria-label="`${group.label}第 ${turn.turnIndex} 题，${turn.correct?'答对':'答错'}`"
          @click="selected=key">
          {{ turn.turnIndex }} <span aria-hidden="true">{{ turn.correct ? '✓' : '×' }}</span>
        </button>
      </nav>
      <section v-if="current" class="question" aria-live="polite">
        <h3>{{ current.turnIndex }}. {{ current.stem }}</h3>
        <p v-for="(label,id) in current.options" :key="id" class="answer"
          :class="{right:current.correctOptionIds.includes(id),wrong:!current.correctOptionIds.includes(id) && current.answer.includes(id)}">
          <b>{{ id }}</b><span>{{ label }}</span>
          <span v-if="current.correctOptionIds.includes(id)">正确答案</span>
          <span v-else-if="current.answer.includes(id)">你的选择</span>
        </p>
        <div class="answer-key">
          <span>你的答案　{{ current.answer.join('、') }}</span>
          <span>正确答案　{{ current.correctOptionIds.join('、') }}</span>
        </div>
      </section>
      <p v-else>这场挑战没有已提交的答案。</p>
      <div v-if="misses || current?.kpId" class="review-actions">
        <button v-if="misses" class="link" @click="emit('mistakes')">查看本场错题 ›</button>
        <button v-if="current?.kpId" class="link" @click="emit('learn',current.kpId)">复习知识点 ›</button>
      </div>
      <section v-if="report.ai?.status==='success' || report.ai?.status==='pending' || hint || paused" class="review-advice">
        <h3>{{ report.ai?.status==='success' || (report.ai?.status==='pending' && !paused) ? '本场复习建议' : '本题提示' }}</h3>
        <p v-if="report.ai?.status==='success'">{{ report.ai.summary }} {{ report.ai.action }}</p>
        <p v-else-if="report.ai?.status==='pending' && !paused">正在整理复习建议，可先继续登塔。</p>
        <p v-else-if="hint">{{ hint }}</p>
        <button v-if="paused" class="link" :disabled="loading" @click="emit('retry')">重新查看复习建议</button>
      </section>
      <details>
        <summary>掌握度与战斗明细</summary>
        <p v-for="(delta,kp) in report.masteryChanges" :key="kp">{{ kp }}掌握度　<strong>{{ delta===0?'不变':signed(delta) }}</strong></p>
        <p v-if="report.review">复习不扣生命。</p>
        <template v-else>
          <p>生命{{ report.lifeDelta ? ' '+signed(report.lifeDelta) : '不变' }}</p>
          <p v-if="report.gold && report.coinsEarned">金币　过关 +{{ report.gold.base }}<span v-if="report.gold.rush">　直攻 +{{ report.gold.rush }}</span><span v-if="report.gold.kill">　击败 +{{ report.gold.kill }}</span></p>
        </template>
        <p v-if="report.taken || report.absorbed || report.dealt">消耗体力 {{ report.taken }}　抵挡伤害 {{ report.absorbed }}　造成伤害 {{ report.dealt }}</p>
        <p v-if="highlight">{{ highlight }}</p>
      </details>
    </article>
  </dialog>
</template>
<script setup>
import { computed, ref, onMounted } from 'vue'
import { battleReviewHint, reportQuestions } from './model'
const props = defineProps({ report: Object, initial: String, misses: Number, paused: Boolean, loading: Boolean })
const emit = defineEmits(['close', 'mistakes', 'learn', 'retry'])
const modal = ref(null)
onMounted(() => modal.value.showModal())
const signed = n => n > 0 ? '+' + n : String(n)
const groups = computed(() => reportQuestions(props.report))
const questions = computed(() => groups.value.flatMap(g => g.questions))
const selected = ref(props.initial || (questions.value.find(q => !q.turn.correct) || questions.value[0])?.key)
const current = computed(() => questions.value.find(q => q.key === selected.value)?.turn)
const hint = computed(() => battleReviewHint(props.report, selected.value))
const highlight=computed(()=>{
  const rows=props.report?.turns || []
  const block=rows.find(row=>row.shieldAbsorbed)
  if (block) return `第 ${block.turnIndex} 题，护盾挡下 ${block.shieldAbsorbed} 点伤害${block.damageTaken?'，只损失了 '+block.damageTaken+' 点体力。':'，体力没有减少。'}`
  const healed=rows.reduce((n,row)=>n+(row.lifeRecovered||0),0)
  if(healed) return `击败对手后，你又通过追击恢复了 ${healed} 点生命。`
  if(props.report?.outcome==='skipped') return '三题全对，守书鸮为你让开了路。'
  const hit=rows.find(row=>row.damageDealt===16)
  if(hit) return `第 ${hit.turnIndex} 题，你连续命中，一击打出 16 点伤害。`
  return ''
})
</script>
<style scoped>
.review-book {
  width:min(92vw,740px);max-height:90dvh;overflow:auto;overscroll-behavior:contain;
  margin:auto;padding:0;color:#f5e7cc;scrollbar-color:#947b53 transparent;
  background:linear-gradient(125deg,#18222c,#0d131f);border-radius:8px;
  border:1px solid #b8945e;box-shadow:0 18px 88px #0009;
}
.review-book::backdrop {background:#040914a8;backdrop-filter:blur(6px)}
.review-head,article {padding:18px clamp(16px,3vw,34px)}
.review-head {display:flex;justify-content:space-between;align-items:center;gap:8px;border-bottom:1px solid var(--line);position:sticky;top:0;background:#151d28;z-index:1}
.review-head h2 {font-size:clamp(20px,2.1vw,28px)}
.review-head .link span {font-size:22px}
.review-book nav,.answer-key,.review-actions {display:flex;gap:8px;flex-wrap:wrap;align-items:center}
.review-book nav {margin:4px 0 10px}
.review-book nav b {color:var(--gold);margin-right:6px}
.review-book button.index {min-width:50px;gap:5px;color:#a4dbca;min-height:38px;border-radius:4px;background:#79bba210;border:1px solid #72b4a05c}
.review-book button.missed {color:#ffb79b;background:#f1885710;border-color:#ffbb8a40}
.review-book button.index[aria-pressed=true] {color:#271807;background:#f4cf8b;border-color:#ffecbc;font-weight:700}
.review-book .question h3 {margin:22px 0 16px;font:600 18px/1.6 'Microsoft YaHei UI',sans-serif}
.question h3,.answer span {white-space:pre-wrap;overflow-wrap:anywhere}
.question .answer {display:grid;grid-template-columns:1.1em minmax(0,1fr) auto;gap:9px;align-items:center;margin:5px 0;color:#e0e2e5;background:#070a104d;padding:9px 15px;border-radius:4px;line-height:1.6}
.answer span:nth-child(3) {font-size:13px}
.question .right {color:#b1edd5;background:#40876d38}
.question .wrong {color:#ffbca4;background:#c6694f26}
.answer-key {margin:15px 0 5px;gap:8px 28px;font-size:15px}
.review-actions {justify-content:space-between}
.review-advice,details {border-top:1px solid #a38d6b55;padding-top:12px;margin-top:10px}
.review-advice h3,summary {color:var(--gold);font:600 17px var(--serif)}
summary {cursor:pointer;padding:5px 0 10px}
.review-book .review-advice p,.review-book details p {font-size:15px;overflow-wrap:anywhere;line-height:1.65;margin-top:6px}
@media(max-width:550px){
  .review-head {padding-block:8px}
  .review-book nav {gap:6px}
  .review-book button.index {min-width:40px;font-size:14px}
  .review-book .question h3 {margin:14px 0 10px;font-size:16px}
  .question .answer {font-size:14px;padding:8px 10px}
  .answer-key,.review-actions .link {font-size:14px}
}
</style>

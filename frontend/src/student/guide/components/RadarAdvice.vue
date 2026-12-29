<template>
  <aside class="dimension-detail coach" aria-label="能力分析">
    <div class="heading">
      <svg viewBox="0 0 32 32" width="30" height="30" fill="none" stroke="currentColor" aria-hidden="true">
        <path d="M16 1 28 8v16l-12 7L4 24V8Z"/><path d="M16 5q1 10 10 11-9 1-10 11Q15 17 6 16q9-1 10-11Z" fill="currentColor"/>
      </svg>
      <h3>{{ pending || advice?.source === 'ai' ? 'AI 能力分析' : '能力分析' }}</h3>
      <button v-if="!pending && focus" class="retry" @click="load">重新分析</button>
    </div>
    <div class="evidence">
      <strong>{{ dimension.name }}</strong>
      <span>{{ dimension.valueLabel }}<template v-if="dimension.coverageLabel">　·　已练 {{ dimension.coverageLabel }}</template></span>
    </div>
    <p>{{ diagnosis }}</p>
    <template v-if="focus">
      <h4>{{ pending ? '学习策略' : advice?.source === 'ai' ? 'AI 学习策略' : '基础练习建议' }}</h4>
      <p role="status">{{ pending ? '正在结合练习记录分析…' : advice?.strategy || `读完「${focus.name}」的示例后，先独立预测输出，再改变一个输入，检查结果是否符合预期。` }}</p>
      <p v-if="advice?.challenge" class="challenge"><b>随堂自测</b>{{ advice.challenge }}</p>
      <button class="locate" @click="locate">在知识图谱中查看「{{ focus.name }}」<span aria-hidden="true">→</span></button>
    </template>
    <p v-else>这项能力还没有关联知识点。</p>
  </aside>
</template>
<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { abilityAdvice } from '../../study/api'
const props = defineProps({ dimension: Object, rows: Array, courseCode: [String, Number] })
const router = useRouter()
const advice = ref(null), pending = ref(false), retry = ref(0)
const points = computed(() => props.dimension.knowledgePoints)
const focus = computed(() => points.value.find(p => p.id === advice.value?.kpId) ||
  [...points.value].sort((a,b) => (a.mastery ?? 85) - (b.mastery ?? 85))[0])
const diagnosis = computed(() => {
  const { value, name } = props.dimension
  if (value == null) return '这项能力还没有评估记录。先做一次专项练习，再根据结果安排复习。'
  const scores = props.rows.filter(d => d.value != null).map(d => d.value)
  const lowest = Math.min(...scores) === value && Math.max(...scores) > value
  const tied = props.rows.filter(d => d.value === value).map(d => d.name)
  const lead = value >= 85 ? `${name}是目前掌握较好的能力。` : lowest
    ? tied.length > 1 ? `${tied.join('、')}得分并列最低。` : `${name}在已练的能力中得分最低。`
    : `${name}还有提升空间。`
  if (!focus.value) return lead
  if (focus.value.mastery == null) return lead + `「${focus.value.name}」还没练过，可以从这里拓展。`
  if (focus.value.mastery < 85) return lead + `建议先巩固「${focus.value.name}」。`
  return lead + `可以尝试「${focus.value.name}」的变式题，检验能否灵活运用。`
})
function load() { retry.value++ }
watch([() => props.courseCode, () => props.dimension, retry], async ([course, dim], prev, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  advice.value = null
  pending.value = !!dim.knowledgePoints.length
  if (!pending.value) return
  try {
    const result = await abilityAdvice(course, dim.abilityPointId, controller.signal)
    if (!controller.signal.aborted && result?.abilityId === dim.abilityPointId &&
      dim.knowledgePoints.some(p => p.id === result.kpId) && result.strategy) advice.value = result
  } catch { /* Keep the local, evidence-based suggestion available offline. */ }
  finally { if (!controller.signal.aborted) pending.value = false }
}, { immediate: true })
function locate() {
  const courseId = String(props.courseCode)
  router.push({ name: 'KnowledgeGraph', params: { code: courseId }, query: {
    courseId, kpId: focus.value.id, radarKpId: focus.value.id, from: 'ability-radar', abilityId: props.dimension.abilityPointId,
  } })
}
</script>
<style scoped>
.coach {display:flex;flex-direction:column;min-width:0;gap:13px;color:#f8e9cc;overflow-wrap:anywhere}
.heading,.evidence {display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.heading {color:#efc77b;padding-bottom:16px;border-bottom:1px solid #916f464d}
.heading h3 {font:700 21px/1.4 'STSong','SimSun',serif;margin:0;color:#ffebbd}
.coach button {cursor:pointer;font:inherit}
.coach .retry {margin-left:auto;font-size:13px;border:0;color:#dbb782;background:transparent;padding:6px}
.retry:hover {text-decoration:underline}
.evidence {margin-top:7px;justify-content:space-between}
.evidence strong {font-size:19px;color:#ffe2a9}
.evidence span {color:#d7c19f;font-size:14px}
.coach p {margin:0;color:#ebdcc3;line-height:1.85;font-size:15px;white-space:pre-line}
.coach h4 {font-size:15px;margin:5px 0 -4px;color:#f5c67d;letter-spacing:.07em}
.coach .challenge {border-left:2px solid #a37f46;padding:4px 0 4px 12px;font-size:14px;color:#e6d3b6}
.challenge b {color:#e9bd75;margin-right:10px}
.coach .locate {display:flex;align-items:center;justify-content:space-between;gap:12px;margin-top:auto;padding:11px 17px;border-radius:6px;background:linear-gradient(#f8d895,#dba959);border:1px solid #fedc95;box-shadow:inset 0 0 0 2px #a3703555;color:#34210f;font-size:15px;font-weight:700;text-align:left}
.locate span {font-size:20px}
.locate:hover {filter:brightness(1.1)}
</style>

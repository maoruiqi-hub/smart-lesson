<template>
  <section class="report" aria-live="polite">
    <p v-if="loading && !report">正在读取战报…</p>
    <p v-else-if="!report">战报暂不可用，结算已保存。 <button @click="load">重试战报</button></p>
    <details v-else>
      <summary>回合战报 · 造成伤害 {{ report.dealt }}　护盾抵消 {{ report.absorbed }}　体力消耗 {{ report.taken }}</summary>
      <ol>
        <li v-for="turn in report.turns" :key="turn.turnIndex">
          {{ turn.stem }} · {{ turn.correct ? '正确' : '错误' }}
          <div>你的答案 {{ turn.answer.join('、') }}　正确答案 {{ turn.correctOptionIds.join('、') }}</div>
        </li>
      </ol>
    </details>
    <template v-if="report">
      <p v-if="report.ai?.status==='success'">AI 复盘 · {{ report.ai.summary }} {{ report.ai.action }}</p>
      <p v-else-if="report.ai?.status==='pending' && !paused">AI 复盘生成中，可随时返回地图。</p>
      <p v-else-if="paused || report.ai?.status==='failed'">AI 复盘暂不可用。
        <button :disabled="loading" @click="retry">重新查询</button>
      </p>
    </template>
  </section>
</template>

<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'
import { battleReport } from './api'
import { getStudentId } from '../../utils/authContext'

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

<style scoped>
.report {margin:10px 0;padding:10px 14px;background:#edf7fc;border-radius:12px}
p {margin:0}
summary {cursor:pointer;color:var(--blue)}
li {margin-top:10px}
</style>

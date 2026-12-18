<template>
  <section class="st-line st-stack" aria-label="三题专项">
    <div class="st-row spread">
      <h3>三题专项</h3>
      <small>计入掌握记录，不计入正式成绩</small>
    </div>
    <p v-if="error" class="st-alert" role="alert">{{ error }}</p>
    <template v-if="receipt">
      <h3>答对 {{ receipt.correctCount }} / {{ receipt.total }} 题</h3>
      <p>掌握度 {{ receipt.masteryBefore }}% → {{ receipt.masteryAfter }}%</p>
      <div class="st-row">
        <span
          v-for="(r, i) in receipt.results"
          :key="r.questionId"
          :class="['st-tag', r.correct ? 'mastered' : 'weak']"
          >第 {{ i + 1 }} 题 · {{ r.correct ? '正确' : '再练习' }}</span
        >
      </div>
      <small>回执 {{ receipt.attemptId }}</small>
      <p v-if="receipt.runId">
        {{ receipt.correctCount >= 2 ? '已达标，回塔后由本局校验护盾。' : '本次未达标，仍可回塔直接挑战。' }}
      </p>
      <div class="st-actions">
        <router-link v-if="receipt.runId" class="primary" :to="backToRun(route, receipt)">{{
          receipt.correctCount >= 2 ? '带凭证回到原关' : '回去重试'
        }}</router-link>
        <button @click="reset">再练一组</button>
      </div>
    </template>
    <form v-else-if="packet" @submit.prevent="submit">
      <fieldset v-for="(q, i) in packet.questions" :key="q.questionId" :disabled="busy">
        <legend>{{ i + 1 }}. {{ q.stem }} {{ q.type === 'multi' ? '（多选）' : '' }}</legend>
        <input
          v-if="q.type === 'fill'"
          class="st-input"
          v-model="answers[q.questionId]"
          placeholder="填写答案"
        />
        <label
          v-for="o in q.type === 'fill' ? [] : parseQuestionOptions(q.options)"
          :key="o"
          class="st-choice"
        >
          <input v-if="q.type === 'multi'" type="checkbox" :value="o" v-model="answers[q.questionId]" />
          <input v-else type="radio" :name="q.questionId" :value="o" v-model="answers[q.questionId]" />{{ o }}
        </label>
      </fieldset>
      <button class="primary" :disabled="busy">提交三题</button>
    </form>
    <button v-else class="primary" :disabled="busy" @click="begin">开始三题专项</button>
    <button v-if="error" @click="reset">重新开始</button>
    <router-link v-if="last && !receipt" :to="backToRun(route, last)"
      >使用此节点最近一次达标记录回塔</router-link
    >
  </section>
</template>
<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { parseQuestionOptions } from '../../utils/answerMatcher'
import { startDrill, submitDrill, context, backToRun, draftKey, stored, uid, recent } from './api'
const props = defineProps({ point: Object, course: String }),
  emit = defineEmits(['finished'])
const route = useRoute(),
  { runId, nodeId, recId } = context(route)
const base = { courseCode: props.course, kpId: props.point.kpId, runId, nodeId, recId }
const key = draftKey(JSON.stringify(base), 'drill')
const packet = ref(),
  answers = ref({}),
  receipt = ref(),
  busy = ref(false),
  error = ref(''),
  last = ref()
let action = stored(key)?.action || uid(),
  submitId = stored(key)?.submitId || uid()
function save() {
  sessionStorage.setItem(key, JSON.stringify({ action, submitId, answers: answers.value }))
}
watch(
  answers,
  () => {
    if (packet.value && !receipt.value) save()
  },
  { deep: true }
)
function reset() {
  sessionStorage.removeItem(key)
  packet.value = null
  receipt.value = null
  answers.value = {}
  error.value = ''
  action = uid()
  submitId = uid()
}
async function begin() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  const draft = stored(key)
  try {
    const data = await startDrill({ ...base, actionId: action })
    if (data.attemptId) {
      receipt.value = data
      return
    }
    packet.value = data
    answers.value = Object.fromEntries(
      data.questions.map((q) => [
        q.questionId,
        draft?.answers?.[q.questionId] ?? (q.type === 'multi' ? [] : ''),
      ])
    )
    save()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
async function submit() {
  if (busy.value) return
  const list = packet.value.questions.map((q) => ({
    questionId: q.questionId,
    studentAnswer: answers.value[q.questionId],
  }))
  if (list.some((a) => !String(a.studentAnswer).trim())) {
    error.value = '请完成三题再提交'
    return
  }
  busy.value = true
  error.value = ''
  try {
    receipt.value = await submitDrill(packet.value.drillId, { actionId: submitId, answers: list })
    sessionStorage.setItem(key, JSON.stringify({ action, submitId }))
    emit('finished')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
onMounted(async () => {
  if (stored(key)) await begin()
  if (runId)
    last.value = (await recent({ courseCode: props.course, runId, nodeId }).catch(() => [])).find(
      (r) => r.kpId === props.point.kpId && r.correctCount >= 2
    )
})
</script>
<style scoped>
fieldset {
  border: 0;
  padding: 10px 0;
  min-width: 0;
}
legend {
  font-weight: 600;
  white-space: pre-wrap;
}
</style>

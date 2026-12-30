<template>
  <section ref="panel" class="st-stack drill-session" aria-label="三题专项">
    <p v-if="bountyId && !packet && !receipt" role="status">{{ busy ? '正在读取悬赏…' : '' }}</p>
    <div v-else-if="!packet && !receipt" class="st-stack">
      <div class="field-banner">
        <h2>{{ point.name }} · 三题专项</h2>
        <p>约 2 分钟。遇到难点，随时可以打开 AI 答疑。</p>
      </div>
      <div class="st-panel st-stack">
        <h3><Icon name="sword" />训练目标</h3>
        <div class="conditions">
          <div>
            <small>当前状态</small
            ><strong>{{ point.state === 'mastered' ? '已掌握' : '未掌握' }}</strong>
          </div>
          <div><small>题目数量</small><strong>3 题</strong></div>
          <div><small>有效时长</small><strong>30 分钟</strong></div>
        </div>
        <p>训练结果会更新学习记录，不占用正式作业次数，也不计入课程成绩。</p>
        <div v-if="point.canDrill === false && !stored(key)" class="st-alert">
          当前可用题目不足或专项服务暂不可用，可先复习材料或回到塔图。
        </div>
        <button v-else class="primary" :disabled="busy" @click="begin">
          {{ busy ? '正在准备…' : '开始三题专项' }} <Icon name="arrow" />
        </button>
      </div>
    </div>
    <template v-if="receipt">
      <div class="field-banner" role="status">
        <h2>{{ receipt.correctCount >= 2 ? '训练达标' : '继续巩固' }} · {{ point.name }}</h2>
        <p>本次答对 {{ receipt.correctCount }} / {{ receipt.total }} 题。训练结果已记录，正式成绩不变。</p>
      </div>
      <div v-if="receipt.bounty" class="st-panel st-row">
        <BountyMedal v-if="receipt.bounty.medal" :kind="receipt.bounty.medal"/>
        <div>
          <h2>{{ receipt.bounty.medal ? '满分勋章 · '+medals[receipt.bounty.medal].title : receipt.bounty.bonus ? '悬赏成功' : '本次未达标' }}</h2>
          <p>{{ receipt.bounty.bonus ? '通关奖励 +'+receipt.bounty.bonus+' 星火' : '接取奖励已保留' }}，本次共获得 {{ receipt.bounty.points }} 星火。</p>
        </div>
      </div>
      <div class="st-panel st-stack">
        <div class="conditions">
          <div>
            <small>正确率</small
            ><strong>{{ Math.round((receipt.correctCount * 100) / receipt.total) }}%</strong>
          </div>
          <div>
            <small>训练前掌握度</small
            ><strong>{{ receipt.masteryBefore == null ? '未评估' : receipt.masteryBefore + '%' }}</strong>
          </div>
          <div>
            <small>训练后掌握度</small
            ><strong>{{ receipt.masteryAfter == null ? '未评估' : receipt.masteryAfter + '%' }}</strong>
          </div>
        </div>
        <h3><Icon name="list" />逐题回顾</h3>
        <div v-for="(r, i) in receipt.results" :key="r.questionId" class="st-line">
          <div class="st-row">
            <span class="st-tag" :class="r.correct ? 'mastered' : 'weak'"
              >第 {{ i + 1 }} 题 · {{ r.correct ? '正确' : '再练习' }}</span
            >{{ r.stem || questionFor(r)?.stem }}
          </div>
          <small v-if="r.studentAnswer != null || answered(r.questionId)">我的作答　{{ answerText(r.studentAnswer ?? answers[r.questionId]) }}</small>
          <p v-if="!r.correct && r.solution" class="solution">参考答案　{{ solutionText(r) }}</p>
        </div>
        <router-link
          v-if="receipt.correctCount < receipt.total"
          :to="{
            name: 'TaskList',
            params: { courseCode: course },
            query: { ...context(route), tab: 'mistakes', reviewPoint: point.kpId },
          }"
          >去错题本复习「{{ point.name }}」 →</router-link
        >
        <div class="st-actions">
          <router-link v-if="route.query.runId" class="primary" :to="{name:'TowerMap',query:context(route)}">回到塔图</router-link>
          <router-link v-else class="primary" :to="{name:'TowerMap',query:context(route,{kpId:point.kpId})}">去塔图挑战</router-link>
          <button v-if="!bountyId" class="secondary" @click="reset">再练一组</button>
        </div>
        <div class="st-row">
          <router-link v-if="relatedCount" :to="pointLink(route,point.kpId)">查看相关任务（{{relatedCount}}）›</router-link>
          <router-link :to="{name:'DataCenter',query:{courseId:course}}">回营地看新建议 ›</router-link>
        </div>
        <details v-if="recId" @toggle="readOriginal">
          <summary>回看本次建议</summary>
          <p v-if="original">{{ original.reason }}</p>
          <p v-if="original?.check">{{ original.check }}</p>
          <small v-if="!original">{{ originalError || '正在读取练习前的建议…' }}</small>
        </details>
        <details>
          <summary>练习详情</summary>
          <small>{{ dateLabel(receipt.finishedAt) }}　练习编号 {{ receipt.attemptId }}</small>
        </details>
      </div>
    </template>
    <form v-else-if="packet" class="st-stack" @submit.prevent="submit">
      <div class="st-panel st-stack">
        <div class="st-row spread">
          <h2>{{ point.name }} · 三题专项</h2>
          <div class="st-stat">
            已答 <strong>{{ count }} / {{ packet.questions.length }}</strong>
          </div>
        </div>
        <div class="meter"><i :style="{ width: (count * 100) / packet.questions.length + '%' }" /></div>
        <div class="st-row spread">
          <small>仅更新掌握记录，不计入正式成绩</small
          ><small v-if="packet.expiresAt">请在 {{ dateLabel(packet.expiresAt) }} 前提交</small>
        </div>
      </div>
      <fieldset
        v-for="(q, i) in packet.questions"
        :data-empty="!answered(q.questionId)"
        :key="q.questionId"
        :disabled="busy || expired"
        class="st-panel"
      >
        <legend>
          <span class="st-tag" :class="answered(q.questionId) ? 'mastered' : 'learning'"
            >第 {{ i + 1 }} 题 · {{ q.type === 'fill' ? '填空' : q.type === 'multi' ? '多选' : '单选' }}</span
          >
          {{ q.stem }}
        </legend>
        <input
          v-if="q.type === 'fill'"
          class="st-input"
          v-model="answers[q.questionId]"
          placeholder="填写答案"
          :aria-label="'第 ' + (i + 1) + ' 题答案'"
        />
        <template v-else>
          <label v-for="(o, j) in parseQuestionOptions(q.options)" :key="j" class="st-choice">
            <input v-if="q.type === 'multi'" type="checkbox" :value="o" v-model="answers[q.questionId]" />
            <input v-else type="radio" :name="q.questionId" :value="o" v-model="answers[q.questionId]" />
            <b>{{ String.fromCharCode(65 + j) }}</b
            >{{ o }}
          </label>
        </template>
      </fieldset>
      <button class="primary" :disabled="busy || expired">{{ expired ? '悬赏已到期' : busy ? '正在判题…' : '提交三题' }}</button>
    </form>
    <div v-if="error" class="st-alert" role="alert">{{ error }} <button v-if="!bountyId" @click="reset">重新开始</button><button v-else-if="!packet" @click="begin">重新读取</button></div>
  </section>
</template>
<script setup>
import Icon from './TrailIcon.vue'
import { dateLabel } from './presentation'
import { onMounted, ref, watch, computed, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { parseQuestionOptions } from '../../utils/answerMatcher'
import BountyMedal, {medals} from './BountyMedal.vue'
import { resumeBounty, startDrill, submitDrill, context, draftKey, stored, uid, pointLink, unwrap } from './api'
import { getGuideRecommendation } from '../guide/api'
import { getStudentId } from '../../utils/authContext'
const props = defineProps({ point: Object, bountyId: String, expired: Boolean, course: String, relatedCount: Number }),
  emit = defineEmits(['finished'])
const route = useRoute(),
  { recId } = context(route)
const original = ref(null), originalError = ref(''), loadingOriginal = ref(false)
const student = getStudentId()
async function readOriginal(event) {
  if (!event.target.open || original.value || loadingOriginal.value) return
  loadingOriginal.value = true
  originalError.value = ''
  try {
    const data = await unwrap(getGuideRecommendation(recId))
    if (student !== getStudentId() || data?.recId !== recId || String(data.courseCode) !== props.course ||
        data.rec?.kpId !== props.point.kpId) throw new Error()
    original.value = data.rec
  } catch { originalError.value = '这条建议暂时无法查看，练习记录已保存。' }
  finally { loadingOriginal.value = false }
}
const answerText = value => Array.isArray(value) ? value.join('、') : String(value)
function solutionText(row) {
  if (row.type === 'fill') return String(row.solution)
  const options = parseQuestionOptions(row.options)
  return String(row.solution).split(/[,，]/).map(id => {
    const key=id.trim().toUpperCase()
    const option = /^[A-Z]$/.test(key) && options[key.charCodeAt(0)-65]
    return option ? `${key}　${option}` : id
  }).join('、')
}
const base = { courseCode: props.course, kpId: props.point.kpId, recId }
const key = draftKey(JSON.stringify({...base,bountyId:props.bountyId}), 'drill')
const packet = ref(),
  answers = ref({}),
  receipt = ref(),
  busy = ref(false),
  error = ref('')
let action = stored(key)?.action || uid(),
  submitId = stored(key)?.submitId || uid()
const panel = ref()
const answered = (id) => String(answers.value[id] ?? '').trim().length > 0
const count = computed(() => packet.value?.questions.filter((q) => answered(q.questionId)).length || 0)
const questionFor = (r) => packet.value?.questions.find((q) => q.questionId === r.questionId)
function reveal() {
  nextTick(() => {
    if (panel.value?.getBoundingClientRect().top < 0) panel.value.scrollIntoView({ block: 'start' })
  })
}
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
    const data = props.bountyId ? await resumeBounty(props.course, props.bountyId) : await startDrill({ ...base, actionId: action })
    if (data?.attemptId) {
      receipt.value = data
      if (props.bountyId && props.point.status === 'active') emit('finished')
      return
    }
    if (
      !Array.isArray(data?.questions) ||
      data.questions.length !== 3 ||
      data.questions.some((q) => !q?.questionId)
    )
      throw new Error('专项题目不完整，请重新获取题目。')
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
  if (busy.value || props.expired) return
  const list = packet.value.questions.map((q) => ({
    questionId: q.questionId,
    studentAnswer: answers.value[q.questionId],
  }))
  if (list.some((a) => !String(a.studentAnswer).trim())) {
    error.value = '请完成三题再提交'
    panel.value?.querySelector('fieldset[data-empty="true"] input')?.focus()
    return
  }
  busy.value = true
  error.value = ''
  try {
    receipt.value = await submitDrill(packet.value.drillId, { actionId: submitId, answers: list })
    sessionStorage.setItem(key, JSON.stringify({ action, submitId }))
    reveal()
    emit('finished')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
onMounted(async () => {
  if (props.bountyId || stored(key)) await begin()
})
</script>

<style scoped>
.drill-session details summary {cursor:pointer;color:#16574c}
.drill-session .solution {color:#105d4d;font-weight:600;overflow-wrap:anywhere;margin:4px 0 0}
.drill-session {
  scroll-margin-top: 18px;
}
.conditions {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  border: 1px solid #dedfce;
  border-radius: 12px;
  background: #f5f6ef;
}
.conditions > div {
  text-align: center;
  padding: 18px 4px;
}
.conditions > div + div {
  border-left: 1px solid #dedfce;
}
.conditions strong {
  display: block;
  font-size: 22px;
  color: #13594a;
}
.outcome {
  background: #f9efd8;
  border-radius: 8px;
  padding: 13px;
  color: #82501e;
}
details {
  color: var(--muted);
  font-size: 13px;
}
summary {
  cursor: pointer;
}
fieldset {
  margin: 0;
  min-width: 0;
}
legend {
  float: left;
  width: 100%;
  font-weight: 600;
  white-space: pre-wrap;
  margin-bottom: 10px;
}
legend span {
  margin-right: 8px;
}
fieldset > *:nth-child(2) {
  clear: both;
}
.st-choice {
  margin-top: 8px;
}
.st-choice b {
  color: var(--accent);
}
.st-input {
  width: 100%;
}
@media (max-width: 620px) {
  .conditions strong {
    font-size: 18px;
  }
  .conditions small {
    font-size: 12px;
  }
}
</style>

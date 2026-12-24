<template>
  <LegacyMap v-if="legacy" :initial-node="run.selected?.nodeId" />
  <div v-else class="ember" :class="scene">
    <div class="backdrop" :style="{ '--art': `var(--${art})` }" />
    <div class="ember-screen">
      <CampHeader v-if="!immersive" :game="game" :course-name="courseName" @show="panel = $event" />
      <div v-if="loading || error || !game" class="glass quest-panel">
        <small>{{ courseName }}　·　知识之塔</small>
        <h1>{{ loading ? '读取进度…' : error ? '读取失败' : run ? '旧版试炼' : '开启新的试炼' }}</h1>
        <template v-if="error"
          ><p role="alert">{{ error }}</p>
          <button class="btn" @click="load">重试</button></template
        >
        <template v-else-if="!loading">
          <p v-if="run">
            已完成 {{ run.nodes.filter((n) => n.status === 'cleared').length }} /
            {{ run.nodes.length }} 个节点。旧版保留关卡进度，未保存的作答无法恢复。
          </p>
          <p v-else>
            每局 100 生命。根据先修关系和学习进度生成路线，途中可随时回营地。确认开局后才会创建存档。
          </p>
          <p v-if="preview?.battles">
            预计从「{{ preview.first }}」出发，本章有 {{ preview.battles }} 场挑战，包含首领战。
          </p>
          <p v-else-if="preview">
            {{
              preview.warnings.length
                ? '当前课程暂缺可挑战的练习题，请先查看资料。'
                : '已掌握当前知识点。可从知识地图选择目标重新挑战。'
            }}
          </p>
          <button v-if="run && active" class="primary" @click="legacy = true">打开旧局地图</button>
          <button v-for="r of run?.pendingRewards" :key="r.nodeId" class="btn" @click="openReward(r.nodeId)">
            查看待领奖励
          </button>
          <button
            v-for="opt of reward?.options"
            :key="opt.optionId"
            class="btn"
            :disabled="busy"
            @click="claim(opt)"
          >
            {{ opt.title }} · {{ opt.description }}
          </button>
          <button
            v-if="!run?.pendingRewards?.length && preview?.battles !== 0"
            :disabled="busy"
            class="primary"
            @click="active ? (panel = 'legacy') : start()"
          >
            {{ active ? '归档旧局并开启新版' : '确认开启试炼' }}
          </button>
          <p v-if="notice" role="alert">{{ notice }}</p>
          <button class="link" @click="home">回营地</button
          ><button class="link" @click="go('graph')">知识地图</button>
        </template>
      </div>
      <Encounter
        v-else-if="immersive"
        :node="node"
        :game="game"
        :busy="busy"
        :modal="panel"
        @back="page = 'tower'"
        @pause="panel = 'pause'"
        @help="panel = 'help'"
        @path="path"
        @act="act"
      />
      <form v-else-if="game.training && !reading" class="glass quest-panel" @submit.prevent="submit">
        <div class="spread">
          <h2>{{ node.kpName }} · 备战专项</h2>
          <button type="button" class="link" @click="home">回营地</button>
        </div>
        <small
          >全对通过，答对两题获得专项盾。有效至
          {{ new Date(game.training.expiresAt).toLocaleTimeString() }}。</small
        >
        <div v-for="(q, i) of game.training.questions" :key="q.questionId" class="tray">
          <h3>{{ i + 1 }}. {{ q.stem }}</h3>
          <input
            v-if="q.type === 'fill'"
            v-model.trim="answers[q.questionId]"
            required
            maxlength="500"
            placeholder="填写答案"
          />
          <label v-for="(opt, j) of parseQuestionOptions(q.options)" :key="j"
            ><input
              v-if="q.type === 'multi'"
              type="checkbox"
              v-model="answers[q.questionId]"
              :value="letter(j)"
            /><input
              v-else
              type="radio"
              :name="q.questionId"
              v-model="answers[q.questionId]"
              :value="letter(j)"
              required
            />
            {{ letter(j) }}　{{ opt }}</label
          >
        </div>
        <button class="primary" :disabled="busy">提交三题</button
        ><button type="button" class="link" @click="panel = 'forfeit'">放弃专项</button>
      </form>
      <BattleReport v-else-if="page === 'report' && report" :report="report" @learn="learn">
        <p v-if="!active && report.id === game.reports[0]?.id">
          {{ run.status === 'failed' ? '生命已耗尽' : '已登顶' }}。本局共完成
          {{
            game.reports.filter((r) => r.won && !r.review).length
          }}
          场挑战。新局会重置金币与道具，保留学习进度和战报。
        </p>
        <button v-if="game.fight || game.training" class="primary" @click="backMap">继续当前挑战</button>
        <button v-else-if="active" class="primary" @click="backMap">
          {{ game.nextSection ? '查看下一章' : '返回塔图' }}</button
        ><button v-else class="primary" @click="panel = 'restart'">开启新局</button>
        <div class="spread">
          <button class="link" @click="reviewMistakes">查看错题本</button
          ><button class="link" @click="history">历次战报</button
          ><button class="link" @click="home">回营地</button>
        </div>
      </BattleReport>
      <div v-else-if="page === 'history'" class="glass quest-panel">
        <div class="spread">
          <h2>历次战报</h2>
          <button class="link" @click="route.query.from === 'progress' ? go('progress') : backMap()">
            {{ route.query.from === 'progress' ? '返回成长档案' : '返回' }}
          </button>
        </div>
        <p v-if="!reports.length">还没有战报。完成一场挑战后，可在这里逐题回顾。</p>
        <button
          v-for="r in reports"
          :key="r.id"
          class="entry"
          @click="showReport(r)"
        >
          {{ r.title }} · {{ r.result }}<small>{{ new Date(r.time).toLocaleString() }}</small>
        </button>
      </div>
      <div v-else-if="page === 'shop' || page === 'rest'" class="glass quest-panel">
        <div class="spread">
          <h1>{{ page === 'shop' ? '旅人书店' : '林间篝火' }}</h1>
          <button class="link" @click="backMap">返回塔图</button>
        </div>
        <template v-if="page === 'shop'"
          ><p>点击商品确认购买，护盾在出招时使用，恢复药从背包使用。</p>
          <button
            v-for="[id, desc, price] of goods"
            :key="id"
            class="entry"
            :disabled="busy || game.gold < price"
            @click="selectItem(id)"
          >
            <span>{{ items[id] }} · {{ desc }}</span
            ><strong>{{ price }} 金</strong>
          </button>
        </template>
        <template v-else
          ><p>恢复最多 20 点生命。本处只能休息一次。</p>
          <button class="primary" :disabled="busy || game.hp === 100" @click="act('rest')">
            {{ game.hp === 100 ? '生命已满' : '坐下休息' }}
          </button></template
        >
      </div>
      <RouteMap
        v-else-if="node"
        :run="run"
        :node="node"
        :busy="busy"
        @open="open"
        @select="selectNode"
        @act="act"
        @home="home"
        @history="history"
        @learn="learn()"
      />
      <CampDock v-if="!immersive && !game?.training" />
    </div>
    <CampDialog
      v-if="panel"
      :key="panel"
      :kind="panel"
      :title="titles[panel]"
      :game="game"
      :ended="!active"
      :busy="busy"
      @close="panel = ''"
      @potion="act('potion')"
    >
      <template v-if="panel === 'pause'"
        ><p>进度已保存。回营地查看资料或完成任务后，可以继续这一题。</p>
        <button class="primary" @click="panel = ''">继续战斗</button
        ><button class="btn" @click="home">回营地</button
        ><button v-if="!game.fight.feedback" class="link" @click="panel = 'abandon'">认输</button></template
      >
      <template v-else-if="confirmText"
        ><p>{{ confirmText }}</p>
        <p v-if="notice" role="alert">{{ notice }}</p>
        <button class="primary" :disabled="busy" @click="confirm">{{ busy ? '正在确认…' : '确认' }}</button
        ><button class="link" :disabled="busy" @click="panel = ''">取消</button></template
      >
    </CampDialog>
  </div>
</template>
<script setup>
import { computed, onMounted, ref, defineAsyncComponent, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCourseId, getStudentId } from '../../utils/authContext'
import { parseQuestionOptions } from '../../utils/answerMatcher'
import { destination } from './navigation'
import { uid, unwrap, stored } from '../study/api'
import CampHeader from '../camp/CampHeader.vue'
import CampDialog from '../camp/CampDialog.vue'
import CampDock from '../camp/CampDock.vue'
import Encounter from './Encounter.vue'
import BattleReport from './BattleReport.vue'
import RouteMap from './RouteMap.vue'
import {
  latestRun,
  startRoute,
  getTowerNodeOptions,
  chooseTowerNodeOption,
  sendAction,
  reportList,
  previewRoute,
} from './api'
import { items, letter } from './rooms'
import { readRun } from './model'
const LegacyMap = defineAsyncComponent(() => import('../../views/TowerMap.vue'))
const route = useRoute(),
  router = useRouter(),
  student = getStudentId(),
  course = getCourseId(route)
const courseName =
  (localStorage.getItem('courseId') === course && localStorage.getItem('courseName')) || `课程 ${course}`
const preview = ref(null)
const loading = ref(true),
  busy = ref(false),
  error = ref(''),
  notice = ref(''),
  run = ref(),
  legacy = ref(false),
  reward = ref(),
  panel = ref(''),
  page = ref('tower'),
  selected = ref(''),
  report = ref(),
  reports = ref([]),
  item = ref(''),
  answers = ref({})
const goods = [
  ['light', '抵挡 8 点伤害', 10],
  ['strong', '抵挡 12 点伤害', 20],
  ['potion', '恢复 20 生命', 20],
]
const active = computed(() => run.value?.status === 'active'),
  game = computed(() => run.value?.game)
const node = computed(
  () =>
    run.value?.nodes.find(
      (n) => n.nodeId === (game.value?.fight?.nodeId || game.value?.eventId || selected.value)
    ) || run.value?.selected
)
const reading = computed(() => ['report', 'history'].includes(page.value))
const immersive = computed(() => (!!game.value?.fight && !reading.value) || page.value === 'event')
const scene = computed(() => (game.value?.fight && !reading.value ? 'battle' : page.value))
const art = computed(() =>
  immersive.value
    ? node.value?.roomType === 'boss'
      ? 'boss'
      : 'arena'
    : page.value === 'shop'
    ? 'shop'
    : 'room'
)
const titles = {
  legacy: '归档旧版试炼',
  restart: '开启新局',
  bag: '角色与背包',
  help: '玩法手册',
  pause: '已暂停',
  direct: '直接迎战',
  prepare: '领取备战专项',
  forfeit: '放弃专项',
  abandon: '确认认输',
  buy: '确认购买',
  enter: '准备挑战',
  review: '复习本关',
}
const confirmText = computed(
  () =>
    ({
      legacy: '旧局将归档，不能再继续。学习记录保留。若无法生成新版路线，旧局保持原样。',
      restart: '重置本局物品与生命，保留学习记录和历史战报。',
      direct: '直攻后不再领取专项。首次通过精英战额外获得 10 金，失败可重试。',
      prepare: '领取后锁定专项路线。全对通过并获得 15 金，答对两题获得本关专项盾。',
      forfeit: '放弃后进入精英战，不能再领专项或获得直攻奖励。',
      abandon: game.value?.fight?.review ? '结束本次复习，不扣生命。' : '认输扣除 25 生命并中断连胜。',
      buy: `购买一份${items[item.value]}，消耗 ${item.value === 'light' ? 10 : 20} 金。`,
      enter: `${node.value?.kpName} · ${node.value?.total} 题。初始体力 30，${
        node.value?.roomType === 'boss' ? '必须击败首领。' : '答完且存活即可过关。'
      }`,
      review: '复习只更新学习记录，不改变生命和金币。',
    }[panel.value])
)
const go = (key) => router.push(destination(key, { courseId: course, from: 'map' })),
  home = () => go('home')
function learn(kpId = node.value.kpId) {
  const source =
    page.value === 'report'
      ? { from: 'report', reportId: report.value.id }
      : { from: 'map', runId: run.value.runId, nodeId: node.value.nodeId }
  router.push({
    name: 'KnowledgePointDetail',
    params: { knowledgePointId: kpId },
    query: { courseId: course, kpId, ...source },
  })
}
function reviewMistakes() {
  const target = destination('mistakes', { courseId: course, from: 'report' })
  target.query.attempt = target.query.reportId = report.value.id
  router.push(target)
}
function showReport(entry) {
  report.value = entry
  page.value = 'report'
}
function selectItem(id) {
  item.value = id
  panel.value = 'buy'
}
function selectNode(id) {
  selected.value = id
}
function backMap() {
  if (route.query.reportId || route.query.view === 'history')
    return router.replace(destination('map', { courseId: course }))
  selected.value = run.value.currentNodeId
  report.value = game.value.reports[0]
  page.value = active.value ? 'tower' : report.value ? 'report' : 'history'
}
function open() {
  const n = node.value
  notice.value = ''
  if (n.optional || n.roomType === 'event') page.value = n.roomType
  else panel.value = n.status === 'cleared' ? 'review' : 'enter'
}
function path(key) {
  if (key === 'learn') learn()
  else {
    notice.value = ''
    panel.value = key
  }
}
function confirm() {
  if (panel.value === 'restart') return start()
  act(
    panel.value === 'legacy' ? 'archiveLegacy' : panel.value,
    panel.value === 'buy' ? { item: item.value } : {}
  )
}
const draftKey = computed(() => `t62:tower:${student}:${course}:${game.value?.training?.drillId}`)
watch(
  answers,
  (data) => {
    if (game.value?.training) sessionStorage.setItem(draftKey.value, JSON.stringify(data))
  },
  { deep: true }
)
watch(scene, () => nextTick(() => window.scrollTo(0, 0)))
function accept(data, target = {}) {
  run.value = readRun(data, course, target)
  selected.value = run.value?.selected?.nodeId
  page.value = 'tower'
  panel.value = ''
  notice.value = ''
  if (game.value?.training)
    answers.value =
      stored(draftKey.value) ||
      Object.fromEntries(
        game.value.training.questions.map((q) => [q.questionId, q.type === 'multi' ? [] : ''])
      )
  if (game.value && !active.value && !target.reportId && target.view !== 'history') backMap()
}
async function load() {
  loading.value = true
  error.value = ''
  try {
    accept(await unwrap(latestRun(student, course)), route.query)
    if (game.value && (route.query.view === 'history' || route.query.reportId)) {
      reports.value = await unwrap(reportList(student, course))
      report.value = reports.value.find((entry) => entry.id === route.query.reportId)
      page.value = report.value ? 'report' : 'history'
      if (route.query.reportId && !report.value) ElMessage.warning('未找到这场战报，已打开本课历史记录')
    }
    if (!game.value)
      preview.value = await unwrap(previewRoute(student, course, route.query.kpId)).catch(() => null)
  } catch (e) {
    error.value = e.message
    if (e.code === 401 || e.response?.status === 401)
      router.replace({ name: 'Login', query: { redirect: route.fullPath } })
  } finally {
    loading.value = false
  }
}
async function perform(fn) {
  if (busy.value || student !== getStudentId()) return
  busy.value = true
  notice.value = ''
  try {
    await fn()
  } catch (e) {
    notice.value = e.message
    ElMessage.warning(e.message)
    if (!e.code || typeof e.code !== 'number' || /进度已变化/.test(e.message)) await load()
  } finally {
    busy.value = false
  }
}
function start() {
  if (route.query.reportId || route.query.view === 'history')
    return perform(async () => {
      await unwrap(startRoute(student, course))
      await router.replace(destination('map', { courseId: course }))
    })
  return perform(async () => accept(await unwrap(startRoute(student, course, route.query.kpId))))
}
function act(type, extra = {}) {
  return perform(async () => {
    const previous = game.value?.reports[0]?.id,
      oldPage = page.value,
      key = draftKey.value
    const command = {
      actionId: uid(),
      revision: game.value?.revision,
      nodeId: node.value?.nodeId,
      evaluationId: game.value?.fight?.id,
      type,
      ...extra,
    }
    const data = await unwrap(sendAction(student, course, run.value.runId, command))
    accept(data, ['buy', 'potion'].includes(type) ? { nodeId: command.nodeId } : {})
    if (['submit', 'forfeit'].includes(type)) sessionStorage.removeItem(key)
    if (['buy', 'potion'].includes(type)) {
      page.value = oldPage
      ElMessage.success(type === 'buy' ? '已收入背包' : '已恢复生命')
    }
    if (type === 'rest') ElMessage.success('休息完成，生命已恢复')
    if (game.value?.reports[0]?.id !== previous) {
      report.value = game.value.reports[0]
      page.value = 'report'
    }
  })
}
function submit() {
  const answer = game.value.training.questions.map((q) => ({
    questionId: q.questionId,
    studentAnswer: answers.value[q.questionId],
  }))
  if (answer.some((a) => !a.studentAnswer?.length)) return ElMessage.warning('请答完三题')
  act('submit', { answer })
}
function history() {
  return perform(async () => {
    reports.value = await unwrap(reportList(student, course))
    page.value = 'history'
  })
}
function openReward(id) {
  return perform(async () => {
    reward.value = await unwrap(getTowerNodeOptions(student, run.value.runId, id))
  })
}
function claim(opt) {
  return perform(async () => {
    await unwrap(
      chooseTowerNodeOption(
        student,
        run.value.runId,
        reward.value.nodeId,
        opt.optionId,
        'legacy-' + opt.optionId
      )
    )
    reward.value = null
    await load()
  })
}
onMounted(load)
</script>

<template>
  <div class="ember home" data-testid="camp">
    <div class="backdrop" />
    <div class="ember-screen">
      <CampHeader :game="game" :course-name="courseName" @show="panel = $event" />
      <div class="stage">
        <div class="place">
          <div class="eyebrow">第 {{ game?.section || 1 }} 章　·　{{ courseName }}</div>
          <h1>星火营地</h1>
          <button class="link" @click="panel = 'help'">新手指引　›</button>
        </div>
        <div class="ground" />
        <div class="hero" />
        <button class="actorHot" aria-label="查看角色与背包" @click="panel = 'bag'" /><button
          class="gateHot"
          aria-label="进入塔门"
          @click="go('map')"
        />
        <div class="compass">
          <section class="glass intel">
            <div class="spread">
              <span class="headline"><Stamp :id="15" />学习建议</span
              ><button v-if="focus" class="link" @click="panel = 'why'">为什么推荐</button>
            </div>
            <h2>{{ focus?.kpName || (loading ? '读取学习进度…' : '从知识地图出发') }}</h2>
            <p>{{ homeError || focus?.reason || '选择想了解的知识点，查看课程资料和练习。' }}</p>
            <div class="spread">
              <button class="link" @click="follow(first)">
                <Stamp :id="first?.type === 'resource' ? 3 : 1" />{{ label(first) }}
              </button>
              <button v-if="focus?.recId" class="link" :disabled="loading" @click="respond('skip')">
                换一个</button
              ><button v-else class="link" @click="loadHome">刷新</button>
            </div>
            <div class="metrics">
              <button class="metric" @click="go('progress')">
                <small>已掌握</small
                ><b>{{ home?.progress ? `${home.progress.mastered} / ${home.progress.total}` : '—' }}</b>
              </button>
              <button class="metric" @click="go('grades')">
                <small>成绩趋势</small><b>{{ trend || '暂无成绩' }}</b>
              </button>
              <button class="metric" @click="go('tasks')">
                <small>任务完成</small><b>{{ counts ? `${counts.done} / ${counts.total}` : '—' }}</b>
              </button>
            </div>
            <button class="todo" @click="go(todo ? 'task' : 'tasks', { taskNo: todo?.taskNo })">
              <span><Stamp :id="2" />{{ todo?.taskName || '课程任务' }}</span
              ><small>{{ todo?.deadlineLabel || (home ? '暂无临近到期任务' : '查看任务') }} ›</small>
            </button>
          </section>
          <section class="door">
            <div class="spread">
              <h3>
                {{ latestRunError || (ended ? '本局已结束' : node?.kpName || '知识之塔')
                }}{{ node && !ended ? '　·　' + (roomTitle[node.roomType] || '旧版关卡') : '' }}
              </h3>
              <button class="link" @click="panel = 'bag'"><Stamp :id="10" />备战</button>
            </div>
            <button class="primary big" :disabled="loading" @click="continueRun">
              <Stamp :id="7" />{{ cta }}
            </button>
          </section>
        </div>
      </div>
      <CampDock />
    </div>
    <CampDialog
      v-if="panel"
      :kind="panel"
      :title="{ bag: '角色与背包', help: '玩法手册', why: '学习建议' }[panel]"
      :game="game"
      :ended="ended"
      :busy="busy"
      @close="panel = ''"
      @potion="potion"
    >
      <template v-if="panel === 'why' && focus"
        ><h3>{{ focus.kpName }}</h3>
        <p>{{ focus.reason }}</p>
        <p>{{ focus.check || focus.checkText }}</p>
        <button v-for="step in focus.steps" :key="step.stepId" class="btn" @click="follow(step)">
          {{ label(step) }}　{{ step.title }}
        </button>
        <div class="spread">
          <button class="link" @click="respond('helpful')">有用</button
          ><button class="link" @click="respond('unhelpful')">不太有用</button
          ><button class="link" @click="go('progress')">查看成长档案</button>
        </div></template
      >
    </CampDialog>
  </div>
</template>
<script setup>
import { computed, onMounted, onBeforeUnmount, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCourseByCode } from '../../api'
import { getCourseId, getStudentId } from '../../utils/authContext'
import { useGuideData } from '../guide/useGuideData'
import { sortUrgentTasks, normalizeTrend, buildTaskCountsView } from '../guide/model'
import { resolveStepLocation } from '../guide/destinations'
import { destination } from '../tower/navigation'
import { battleAction, newActionId, previewRoute } from '../tower/api'
import { unwrap } from '../study/api'
import { roomTitle } from '../tower/rooms'
import CampHeader from './CampHeader.vue'
import CampDialog from './CampDialog.vue'
import Stamp from './Stamp.vue'
import CampDock from './CampDock.vue'
const courseId = getCourseId(useRoute()),
  student = getStudentId(),
  router = useRouter()
const courseName = ref(
  (localStorage.getItem('courseId') === courseId && localStorage.getItem('courseName')) || `课程 ${courseId}`
)
const {
  home,
  latestRun: run,
  loading,
  homeError,
  latestRunError,
  loadHome,
  sendFeedback,
  dispose,
} = useGuideData(student, courseId)
const preview = ref(null)
const panel = ref(''),
  busy = ref(false),
  game = computed(() => {
    const b = run.value?.battle
    if (!b) return null
    const powers = Object.values(b.shields || {})
    const activeFight = ['answering', 'bonus'].includes(b.phase)
    return {
      hp: b.life,
      gold: b.coins,
      streak: b.winStreak || 0,
      revision: b.revision,
      section: run.value?.version || 1,
      inventory: {
        light: powers.filter((v) => v <= 8).length,
        strong: powers.filter((v) => v > 8).length,
        potion: b.potions || 0,
      },
      shields: [],
      fight: activeFight
        ? { nodeId: b.nodeId, index: Math.max(0, (b.turnIndex || 1) - 1), total: b.total || 0 }
        : null,
      training: b.phase === 'drill',
      nextSection: false,
    }
  }),
  ended = computed(() => !!run.value && run.value.status !== 'active')
const node = computed(() =>
  run.value?.nodes?.find((n) => n.nodeId === (game.value?.fight?.nodeId || run.value.currentNodeId))
)
const focus = computed(() => home.value?.focus),
  first = computed(() => focus.value?.steps?.[0]),
  todo = computed(() => sortUrgentTasks(home.value?.urgentTasks)[0])
const counts = computed(() => home.value?.taskCounts && buildTaskCountsView(home.value.taskCounts))
const trend = computed(() =>
  normalizeTrend(home.value?.trend || [])
    .filter((p) => p.scorePct != null)
    .slice(-2)
    .map((p) => p.scorePct + '%')
    .join(' → ')
)
const cta = computed(() => {
  const f = game.value?.fight
  if (loading.value) return '正在读取进度…'
  if (latestRunError.value) return '重新读取进度'
  if (run.value?.pendingRewards?.length) return '查看待领奖励'
  if (run.value && !game.value && !ended.value) return '继续旧局'
  if (!run.value && preview.value?.battles === 0) return '查看课程材料'
  if (f) return f.feedback ? `查看第 ${f.index + 1} 题反馈` : `继续第 ${f.index + 1} / ${f.total} 题`
  if (game.value?.training) return '继续备战专项'
  if (game.value?.nextSection) return '前往下一章'
  return ended.value ? '查看本局战报' : run.value ? '继续登塔' : '开始登塔'
})
function go(key, extra = {}) {
  router.push(destination(key, { courseId, from: 'home', ...extra }))
}
function label(step) {
  return (
    {
      resource: step?.startSec != null ? '观看推荐片段' : '查看课程资料',
      task: '查看任务',
      drill: '练习三题',
      map: game.value ? '查看塔图' : '查看知识地图',
    }[step?.type] || '查看知识地图'
  )
}
function continueRun() {
  if (latestRunError.value) return loadHome()
  if (!run.value && preview.value?.battles === 0) return go('resources')
  go('map', { runId: run.value?.runId, nodeId: node.value?.nodeId })
}
function follow(step) {
  const target = resolveStepLocation(
    step?.type === 'map' && !game.value ? { ...step, type: 'graph' } : step,
    { courseId, from: 'home', recId: focus.value?.recId }
  )
  if (!target) return go('graph')
  if (focus.value?.recId) sendFeedback(focus.value.recId, step.stepId, 'open', step.stepId)
  router.push(target)
}
async function respond(event) {
  const id = first.value?.stepId || 'focus'
  await sendFeedback(focus.value.recId, id, event, id)
  panel.value = ''
  if (event === 'skip') await loadHome()
}
async function potion() {
  if (busy.value || !run.value?.battle) return
  busy.value = true
  try {
    const targetNode = run.value.currentNodeId || run.value.nodes?.[0]?.nodeId
    await unwrap(
      battleAction(student, run.value, 'actions', {
        nodeId: targetNode,
        choice: 'use',
        actionId: newActionId(),
        revision: run.value.battle.revision,
      })
    )
    await loadHome()
  } catch (e) {
    ElMessage.warning(e.message)
    await loadHome()
  } finally {
    busy.value = false
  }
}
onMounted(() => {
  loadHome().then(async () => {
    if (!run.value && !latestRunError.value)
      preview.value = await unwrap(previewRoute(student, courseId)).catch(() => null)
  })
  unwrap(getCourseByCode(courseId))
    .then((c) => {
      if (c?.courseName) courseName.value = c.courseName
    })
    .catch(() => {})
})
onBeforeUnmount(dispose)
</script>

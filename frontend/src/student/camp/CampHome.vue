<template>
  <div class="ember home" :class="{ exploring }" data-testid="camp">
    <div v-if="!exploring" class="backdrop" />
    <div class="ember-screen">
      <HallStatus v-if="exploring" :bounty-route="bountyRoute" :game="game" :course-name="courseName" @show="panel=$event" />
      <CampHeader v-else :game="game" :course-name="courseName" @show="panel = $event">
        <button class="link records" @click="panel='study'">个人资料</button>
      </CampHeader>
      <div :class="exploring ? 'hall-stage' : 'stage'">
        <ExplorationHall v-if="exploring" :manifest="hall" :student="student" :course-id="courseId"
          :paused="!!panel" :gate-label="cta" @unavailable="exploring=false"
          @action="openHallTarget" />
        <template v-else>
          <div class="place">
            <div class="eyebrow">第 {{ game?.section || 1 }} 章　·　{{ courseName }}</div>
            <h1>星火营地</h1>
            <button class="link" @click="panel = 'tour'">新手指引　›</button>
            <router-link class="bounty-gate" :to="bountyRoute">
              <BountyMedal kind="cup"/><span>限时悬赏<small>竞赛报名 · 每日挑战 ›</small></span>
            </router-link>
          </div>
          <div class="ground" />
          <div class="hero" />
          <button class="actorHot" aria-label="查看角色与背包" @click="panel = 'bag'" /><button
            class="gateHot"
            :aria-label="cta"
            :disabled="loading"
            @click="continueRun"
          />
        </template>
      </div>
      <CampDock v-if="!exploring" />
      <CourseweaveEntry class="courseweave-slot" />
    </div>
    <CampDialog
      v-if="panel"
      :key="panel"
      :kind="panel"
      :class="{ 'profile-dialog': panel==='study', 'honor-dialog': panel==='achievements' }"
      :title="{ study:'个人资料', achievements:'成就勋章墙', bag: '角色与背包', tour:'新手指引', help: '玩法手册' }[panel]"
      :game="game"
      :ended="ended"
      :busy="busy"
      @close="closePanel"
      @potion="potion"
    >
      <StudentProfilePanel v-if="panel==='study'" mode="modal" :guide="guide" />
      <AchievementWall v-if="panel==='achievements'" :student="student" :course-id="courseId"
        :course-name="courseName" :report="report" />
    </CampDialog>
  </div>
</template>
<script setup>
import StudentProfilePanel from '../guide/components/StudentProfilePanel.vue'
import BountyMedal from '../study/BountyMedal.vue'
import { computed, onMounted, onBeforeUnmount, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCourseByCode } from '../../api'
import { getCourseId, getStudentId } from '../../utils/authContext'
import { useGuideData } from '../guide/useGuideData'
import { destination } from '../tower/navigation'
import { battleAction, newActionId, previewRoute } from '../tower/api'
import { unwrap } from '../study/api'
import { campGame, settlementActions } from '../tower/model'
import { feedbackFor } from '../tower/turnDraft'
import { hall, asset } from '../hall/assets'
import HallStatus from '../hall/HallStatus.vue'
import ExplorationHall from '../hall/ExplorationHall.vue'
import AchievementWall from '../hall/AchievementWall.vue'
import CampHeader from './CampHeader.vue'
import CampDialog from './CampDialog.vue'
import CampDock from './CampDock.vue'
import CourseweaveEntry from './CourseweaveEntry.vue'
const exploring = ref(!!hall)
const portrait = hall ? 'url('+asset(hall.hero.spriteSheet)+')' : 'none'
const portraitSize = hall ? Object.keys(hall.hero.directions).length*145+'%' : 'cover'
const courseId = getCourseId(useRoute()),
  student = getStudentId(),
  router = useRouter()
const bountyRoute = { name:'Bounties', params:{code:courseId}, query:{courseId,from:'home'} }
const courseName = ref(
  (localStorage.getItem('courseId') === courseId && localStorage.getItem('courseName')) || `课程 ${courseId}`
)
const guide = useGuideData(student, courseId)
const { home, latestRun: run, loading, homeError, latestRunError, loadHome, dispose } = guide
const route = useRoute()
const { from, reportId, runId } = route.query
const report = from === 'report' && reportId && runId ? { courseId, reportId, runId } : undefined
function closePanel() {
  if (route.query.panel === 'achievements' && report) {
    return router.replace({ name: 'TowerMap', query: report })
  }
  panel.value = ''
  if (route.query.panel) router.replace({ name: 'DataCenter', query: { courseId } })
}
const preview = ref(null)
const panel = ref(['bag', 'achievements'].includes(route.query.panel) ? route.query.panel : ''),
  busy = ref(false),
  game = computed(() => campGame(run.value)),
  ended = computed(() => !!run.value && run.value.status !== 'active')
const emptyMap = computed(() => !homeError.value && home.value?.sourceStatus?.find(item => item.source === 'study')?.status !== 'unavailable' &&
  home.value?.progress?.total === 0 && !home.value?.focus)
const pendingFeedback = computed(() => run.value?.battle && feedbackFor(student,run.value).read(run.value.battle))
const awaitingDifficulty = computed(() => !pendingFeedback.value && settlementActions(run.value)?.action === 'difficulty')
const cta = computed(() => {
  const f = game.value?.fight
  if (loading.value) return '正在读取进度…'
  if (latestRunError.value) return '重新读取进度'
  if (run.value?.pendingRewards?.length) return '查看待领奖励'
  if (run.value && !game.value && !ended.value) return '继续旧局'
  if (!run.value && emptyMap.value) return '切换课程'
  if (!run.value && preview.value?.battles === 0) return preview.value.warnings?.length ? '查看课程资料' : '选择复习目标'
  if (pendingFeedback.value) return `查看第 ${pendingFeedback.value.turnIndex} 题结果`
  if (f) return `继续第 ${f.index + 1} / ${f.total} 题`
  if (game.value?.training) return '继续备战专项'
  if (awaitingDifficulty.value) return '选择登塔难度'
  if (game.value?.settled) return ended.value ? '查看结局与战报' : game.value.nextSection ? '查看章末战报' : '查看本场战报'
  return ended.value ? '再来一局' : run.value ? '继续登塔' : '开始登塔'
})
function openHallTarget(action) {
  if (action === 'achievements') panel.value = 'achievements'
  else if (action === 'map') {
    if (loading.value) return ElMessage.info('正在读取登塔进度，请稍候')
    continueRun()
  } else go(action)
}
function go(key, extra = {}) {
  router.push(destination(key, { courseId, from: 'home', ...extra }))
}
function continueRun() {
  if (latestRunError.value) return loadHome()
  if (!run.value && emptyMap.value) return router.push({ name: 'CourseList' })
  if (!run.value && preview.value?.battles === 0) return go(preview.value.warnings?.length ? 'resources' : 'graph')
  if (awaitingDifficulty.value) {
    return router.push({name:'TowerMap',query:{courseId,from:'home',view:'difficulty'}})
  }
  go('map')
}
async function potion(choice) {
  if (busy.value || !run.value?.battle) return
  busy.value = true
  try {
    const targetNode = run.value.currentNodeId || run.value.nodes?.[0]?.nodeId
    await unwrap(
      battleAction(student, run.value, 'actions', {
        nodeId: targetNode,
        choice,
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

<style scoped>
.ember.home .camp-dialog.profile-dialog {width:min(96vw,1150px);max-height:94dvh;overflow:auto;background:#191512}

.ember.home .camp-dialog.honor-dialog {width:min(95vw,1120px);max-height:93dvh;background:radial-gradient(ellipse at top,#49332177,transparent 62%),#191410;border:1px solid #a77d46;box-shadow:inset 0 0 0 4px #211912,inset 0 0 0 5px #86603688,0 20px 80px #000a;scrollbar-color:#966f43 #211912}
.ember.home.exploring :deep(.avatar) {background-image:v-bind(portrait);background-size:auto v-bind(portraitSize);background-position:4.6% 3%}
.ember.home.exploring, .exploring .ember-screen {height:100dvh;min-height:0;overflow:clip}
.ember.home .ember-screen {position:relative}
.ember.home .courseweave-slot {position:absolute;left:clamp(10px,2.5vw,24px);bottom:calc(14px + env(safe-area-inset-bottom,0px));z-index:4}
.ember.home:not(.exploring) .courseweave-slot {bottom:calc(118px + env(safe-area-inset-bottom,0px))}
.hall-stage {position:absolute;inset:0}
@media(max-width:1000px){.ember.home.exploring .courseweave-slot{bottom:calc(46px + env(safe-area-inset-bottom,0px))}}
@media(max-width:760px){
  .ember.home .courseweave-slot{left:8px;right:8px;max-width:none;justify-content:center}
  .ember.home:not(.exploring) .courseweave-slot{bottom:calc(92px + env(safe-area-inset-bottom,0px))}
}
.ember .place .bounty-gate{display:flex;width:fit-content;align-items:center;gap:8px;margin-top:16px;padding:6px 20px 6px 9px;background:linear-gradient(100deg,#301814f2,#672f17db);border:1px solid #d9a253;box-shadow:0 5px 28px #0007,inset 0 0 10px #f39d5026;color:#ffe0a2;border-radius:9px;font-size:17px;text-decoration:none;font-weight:bold;position:relative;z-index:3;pointer-events:auto}
.ember .bounty-gate svg{width:46px}.ember .bounty-gate small{display:block;color:#fce2bf;font-size:12px;font-weight:400}
.ember .place .bounty-gate:hover{border-color:#fff6b0;background:#6c371d}
@media(max-width:700px){.ember .place .bounty-gate{margin-top:6px;font-size:14px;padding:3px 8px}.ember .bounty-gate svg{width:30px}.ember .bounty-gate small{display:none}}
</style>

<template>
  <div class="ember home" :class="{ exploring }" data-testid="camp">
    <div v-if="!exploring" class="backdrop" />
    <div class="ember-screen">
      <HallStatus v-if="exploring" :bounty-route="bountyRoute" :game="game" :course-name="courseName" @show="panel=$event" />
      <CampHeader v-else :game="game" :course-name="courseName" @show="panel = $event">
        <button class="link records" @click="panel='study'">角色资料</button>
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
    </div>
    <CampDialog
      v-if="panel"
      :key="panel"
      :kind="panel"
      :class="{ 'honor-dialog': panel==='achievements' }"
      :title="{ study:'角色资料', achievements:'成就勋章墙', bag: '角色与背包', tour:'新手指引', help: '玩法手册', why: '学习建议' }[panel]"
      :game="game"
      :ended="ended"
      :busy="busy"
      @close="panel = ''"
      @potion="potion"
    >
      <section v-if="panel==='study'" class="intel">
        <div class="profile-links">
          <button @click="go('profile')"><Stamp :id="1" />成长档案　›</button>
          <button @click="go('achievements')"><Stamp :id="14" />成就勋章墙　›</button>
        </div>
        <div class="spread">
          <span class="headline"><Stamp :id="15" />学习建议</span
          ><button v-if="focus" class="link" @click="panel = 'why'">为什么推荐</button>
        </div>
        <h2>{{ focus?.kpName || (loading ? '读取学习进度…' : studyIssue ? '学习建议暂不可用' : emptyMap ? '课程准备中' : '从知识图谱出发') }}</h2>
        <p role="status">{{ studyIssue || suggestion || (emptyMap ? '老师还没有发布知识点。你可以先看看课程内容和已有资料。' : '选择想了解的知识点，查看课程资料和练习。') }}</p>
        <div class="spread">
          <button v-if="studyIssue" class="link" @click="go('tasks')">查看课程任务</button>
          <button v-else-if="emptyMap" class="link" @click="openOverview">查看课程内容</button>
          <button v-else class="link" @click="follow(first)">
            <Stamp :id="first?.type === 'resource' ? 3 : 1" />{{ label(first) }}
          </button>
          <button v-if="focus?.recId" class="link" :disabled="loading" @click="respond('skip')">
            换一个</button
          ><button v-else class="link" :disabled="loading" @click="loadHome">{{ studyIssue ? '重新加载' : '刷新' }}</button>
        </div>
        <div class="metrics">
          <button class="metric" @click="go('progress')">
            <small title="查看学习进度">已掌握知识点</small
            ><b>{{ emptyMap ? '尚未发布' : home?.progress ? `${home.progress.mastered} / ${home.progress.total}` : '—' }}</b>
            <span class="mini-track" v-if="home?.progress?.total"><i :style="{width:ratio(home.progress.mastered,home.progress.total)}"/></span>
          </button>
          <button class="metric" @click="go('grades')">
            <small>{{ trendTitle }}</small><b>{{ trend || (gradeStatus === 'unavailable' || homeError ? '暂未同步' : loading ? '—' : '暂无成绩') }}</b>
            <svg v-if="trendPoints.length>1" class="mini-chart" viewBox="0 0 100 24" role="img" :aria-label="'最近成绩 '+trendPoints.map(p=>p.scorePct+'%').join('、')">
              <polyline :points="trendPath" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/>
              <circle v-for="(p,i) of trendPoints" :key="p.key" :cx="trendX(i)" :cy="trendY(p.scorePct)" r="2.4" fill="currentColor"/>
            </svg>
          </button>
          <button class="metric" @click="go('tasks')">
            <small>任务完成</small><b>{{ counts?.total === 0 ? '暂无任务' : counts ? `${counts.done} / ${counts.total}` : '—' }}</b>
            <span class="mini-track" v-if="counts?.total"><i :style="{width:ratio(counts.done,counts.total)}"/></span>
          </button>
        </div>
        <button class="todo" @click="go(todo ? 'task' : 'tasks', { taskNo: todo?.taskNo })">
          <span><Stamp :id="2" />{{ todo?.taskName || (counts?.total && counts.done===counts.total ? '本课任务已全部完成' : '课程任务') }}</span
          ><small>{{ todo ? todo.deadline ? todo.deadlineLabel : '去完成' : home ? '查看全部任务' : '查看任务' }} ›</small>
        </button>
      </section>
      <AchievementWall v-if="panel==='achievements'" :student="student" :course-id="courseId" :course-name="courseName" />
      <template v-if="panel === 'why' && focus"
        ><div class="advice-head"><h3>{{ focus.kpName }}</h3>
        <small>{{ focus.source==='llm' ? 'AI 助教' : focus.modelStatus==='pending' ? '助教正在看你的学习记录' : '根据近期学习记录推荐' }}</small></div>
        <p>{{ focus.reason }}</p>
        <RecommendationEvidence :key="focus.kpId" :focus="focus" :trend="home?.trend || []" :course-id="courseId" />
        <div v-if="focus.hypothesis || focus.check || focus.checkText" class="self-check">
          <p v-if="focus.source==='llm' && focus.hypothesis">{{ focus.hypothesis }}</p>
          <p v-if="focus.check || focus.checkText"><b v-if="focus.source==='llm'">想一想　</b>{{ focus.check || focus.checkText }}</p>
        </div>
        <button v-if="focus.modelStatus==='failed' || refreshTimedOut" class="link" :disabled="refreshing" @click="refresh(first?.stepId || 'focus')">{{refreshing?'正在重新连接…':'再问助教'}}</button>
        <button v-for="(step,index) in focus.steps" :key="step.stepId" :class="index===0 ? 'primary' : 'btn'" @click="follow(step)">
          {{ step.type==='resource' && step.title ? '查看'+step.title : step.type==='task' && step.title ? step.title.replace(/^完成任务[：:]/,'去做') : label(step) }}{{ step.type==='resource' && step.startSec!=null && step.endSec!=null?'　'+minute(step.startSec)+'–'+minute(step.endSec):'' }}
        </button>
        <button class="link" v-if="focus.alternative" @click="follow({...focus.alternative,stepId:'alt'})">{{ alternativeLabel }}</button>
        <div class="spread">
          <button class="link" :aria-pressed="lastFeedback==='helpful'" :disabled="busy" @click="respond('helpful')">有用</button
          ><button class="link" :aria-pressed="lastFeedback==='unhelpful'" :disabled="busy" @click="respond('unhelpful')">不太有用</button
          ><button class="link" @click="go('profile')">查看成长档案</button>
        </div></template
      >
    </CampDialog>
  </div>
</template>
<script setup>
import BountyMedal from '../study/BountyMedal.vue'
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
import { campGame, resumeRoom, settlementActions } from '../tower/model'
import { feedbackFor } from '../tower/turnDraft'
import { hall, asset } from '../hall/assets'
import HallStatus from '../hall/HallStatus.vue'
import ExplorationHall from '../hall/ExplorationHall.vue'
import AchievementWall from '../hall/AchievementWall.vue'
import CampHeader from './CampHeader.vue'
import CampDialog from './CampDialog.vue'
import RecommendationEvidence from './RecommendationEvidence.vue'
import Stamp from './Stamp.vue'
import CampDock from './CampDock.vue'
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
const {
  home,
  latestRun: run,
  loading,
  homeError,
  latestRunError,
  loadHome,
  sendFeedback,
  refresh, refreshing, refreshTimedOut,
  feedbackState,
  dispose,
} = useGuideData(student, courseId)
const preview = ref(null)
const panel = ref(useRoute().query.panel === 'bag' ? 'bag' : ''),
  busy = ref(false),
  game = computed(() => campGame(run.value)),
  ended = computed(() => !!run.value && run.value.status !== 'active')
const focus = computed(() => home.value?.focus),
  first = computed(() => focus.value?.steps?.[0]),
  todo = computed(() => sortUrgentTasks(home.value?.urgentTasks)[0])
const lastFeedback = computed(() => feedbackState.value?.[`${focus.value?.recId}:${first.value?.stepId || 'focus'}`])
const alternativeLabel = computed(() => ({task:'也可以先做相关任务',resource:'也可以先看课程资料',drill:'也可以先做三题练习',map:'在地图中查看'})[focus.value?.alternative?.type] || '其他学习方式')
const counts = computed(() => home.value?.taskCounts && buildTaskCountsView(home.value.taskCounts))
const studyIssue = computed(() => {
  if (homeError.value) return homeError.value
  const study = home.value?.sourceStatus?.find(item => item.source === 'study')
  return study?.status === 'unavailable' ? study.message || '暂时读不到学习记录，请稍后重试。' : ''
})
const gradeStatus = computed(() => home.value?.sourceStatus?.find(item => !['study', 'model'].includes(item.source))?.status)
const trendTitle = computed(() => ({ stale: '上次同步成绩', fallback: '平台成绩（暂）' }[gradeStatus.value] || '成绩趋势'))
const emptyMap = computed(() => !studyIssue.value && home.value?.progress?.total === 0 && !focus.value)
function openOverview() {
  router.push({name:'CourseDetail',params:{code:courseId}})
}
const ratio=(part,total)=>`${Math.min(100,Math.max(0,100*part/total))}%`
const trendPoints=computed(()=>normalizeTrend(home.value?.trend||[]).filter(p=>p.scorePct!=null).slice(-7))
const trendX=i=>4+92*i/Math.max(1,trendPoints.value.length-1)
const trendY=n=>21-18*Math.min(100,Math.max(0,n))/100
const trendPath=computed(()=>trendPoints.value.map((p,i)=>`${trendX(i)},${trendY(p.scorePct)}`).join(' '))
const minute=sec=>`${String(Math.floor(sec/60)).padStart(2,'0')}:${String(sec%60).padStart(2,'0')}`
const suggestion=computed(()=>{
  const step=first.value
  if(!step)return focus.value?.reason
  if(!home.value?.trend?.length && !home.value?.recentChange && home.value?.progress?.evidenced===0 && step.type==='drill') return '先试三道入门题，看看哪些内容需要复习。练习不计入课程成绩。'
  if(step.type==='resource' && step.startSec!=null && step.endSec!=null){
    const title=step.title?.replace(/\s*\d{1,2}:\d{2}.*$/,'')
    return `先看${title ? '「'+title+'」' : '视频'} ${minute(step.startSec)}–${minute(step.endSec)}${focus.value.steps.some(s=>s.type==='drill')?'，再练三题。':'。'}`
  }
  if(step.type==='task' && step.title)return `先完成「${step.title.replace(/^完成任务[：:]/,'')}」。`
  return focus.value?.reason
})
const trend = computed(() =>
  normalizeTrend(home.value?.trend || [])
    .filter((p) => p.scorePct != null)
    .slice(-2)
    .map((p) => p.scorePct + '%')
    .join(' → ')
)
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
function label(step) {
  return (
    {
      resource: step?.startSec != null ? '观看推荐片段' : '查看课程资料',
      task: '查看任务',
      drill: '练习三题',
      map: game.value && !ended.value ? '查看塔图' : '查看知识图谱',
    }[step?.type] || '查看知识图谱'
  )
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
function follow(step) {
  const target = resolveStepLocation(
    step?.type === 'map' && (!game.value || ended.value) ? { ...step, type: 'graph' } : step,
    { courseId, from: 'home', recId: focus.value?.recId }
  )
  if (!target) return go('graph')
  if (focus.value?.recId) sendFeedback(focus.value.recId, step.stepId, 'open', step.stepId)
  router.push(target)
}
async function respond(event) {
  const id = first.value?.stepId || 'focus'
  if (busy.value) return
  const recId=focus.value.recId
  busy.value=true
  try {
    const result = await sendFeedback(recId, id, event, id)
    if (!result && feedbackState.value?.[`${recId}:${id}`]!==event) {
      ElMessage.warning('这次没有保存成功，请再试一次。')
      return
    }
    if (event!=='skip') panel.value=''
    if (event==='skip') {
      await loadHome()
      if (!focus.value || focus.value.recId===recId) ElMessage.info('暂时没有其他建议，可以去知识图谱看看。')
    } else ElMessage.success(event==='helpful'?'已记下这条建议对你有用。':'已记下你的反馈。')
  } finally {busy.value=false}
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

<style scoped>
.ember.home .camp-dialog.honor-dialog {width:min(94vw,920px)}
.ember.home.exploring :deep(.avatar) {background-image:v-bind(portrait);background-size:auto v-bind(portraitSize);background-position:4.6% 3%}
.ember.home .camp-dialog .intel {background:none;padding:0}
.profile-links {display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;margin-bottom:18px}
.ember .profile-links button {display:flex;align-items:center;justify-content:center;gap:8px;border:1px solid #ccaf754d;background:#edc17b0d;color:#f5d599;border-radius:5px;min-height:48px;font-size:15px}
.profile-links .stamp {width:22px;height:22px}
.ember .profile-links button:hover {background:#edc17b21}
@media(max-width:440px){.ember .profile-links button{font-size:13px;gap:3px}.profile-links{gap:6px}.profile-links .stamp{display:none}}
.ember.home.exploring, .exploring .ember-screen {height:100dvh;min-height:0;overflow:clip}
.hall-stage {position:absolute;inset:0}
.ember .place .bounty-gate{display:flex;width:fit-content;align-items:center;gap:8px;margin-top:16px;padding:6px 20px 6px 9px;background:linear-gradient(100deg,#301814f2,#672f17db);border:1px solid #d9a253;box-shadow:0 5px 28px #0007,inset 0 0 10px #f39d5026;color:#ffe0a2;border-radius:9px;font-size:17px;text-decoration:none;font-weight:bold;position:relative;z-index:3;pointer-events:auto}
.ember .bounty-gate svg{width:46px}.ember .bounty-gate small{display:block;color:#fce2bf;font-size:12px;font-weight:400}
.ember .place .bounty-gate:hover{border-color:#fff6b0;background:#6c371d}
@media(max-width:700px){.ember .place .bounty-gate{margin-top:6px;font-size:14px;padding:3px 8px}.ember .bounty-gate svg{width:30px}.ember .bounty-gate small{display:none}}
</style>

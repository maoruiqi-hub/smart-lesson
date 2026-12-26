<template>
  <div class="data-center" :style="pageStyle" v-loading="loading" data-testid="data-center">
    <el-alert
      v-if="!studentNo || !courseId"
      title="请先选择课程"
      description="请先登录并选择课程后再进入成长档案。"
      type="warning"
      show-icon
      :closable="false"
    />
    <div v-else class="data-shell">
      <header class="data-header">
        <div class="header-main">
          <el-button class="back-button" @click="$router.push(archiveBack)">{{ archiveBack.name === 'TowerMap' ? '‹ 返回战报' : '‹ 返回营地' }}</el-button>
          <p class="kicker">星火营地</p>
          <h1>角色资料</h1>
          <p class="header-sub">{{ user.name || user.username }}　·　{{ courseName }}</p>
        </div>
        <div class="header-side">
          <div class="course-bar">
            <span class="course-label">当前课程</span>
            <el-select
              :model-value="String(courseId)"
              class="course-select"
              size="small"
              placeholder="选择课程"
              @change="handleCourseChange"
            >
              <el-option
                v-for="course in courseOptions"
                :key="course.courseCode"
                :label="course.courseName"
                :value="course.courseCode"
              />
            </el-select>
            <el-button type="warning" class="expedition-button" @click="continueExpedition">
              {{ continueButtonText }}
            </el-button>
            <small v-if="latestRunError" class="run-error">闯关进度：{{ latestRunError }}</small>
          </div>
          <div v-if="game" class="expedition-hud" data-testid="run-status">
            <b v-if="latestRun.journey">{{modeNames[latestRun.journey.difficulty] || '首关试炼'}}</b>
            <b v-else>第 {{ game.section }} 章</b>
            <span>生命 <strong>{{ game.hp }} / 100</strong></span>
            <span>金币 <strong>{{ game.gold }}</strong></span>
            <span>连胜 <strong>{{ game.streak }}</strong></span>
          </div>
          <div v-else-if="profile && (latestRun || activeTab === 'home')" class="role-card" data-testid="role-card">
            <div class="role-head">
              <span>历史角色</span>
              <b>{{ levelLabel }}</b>
            </div>
            <div class="role-attrs">
              <div v-for="item in attributes" :key="item.key">
                <span>{{ item.label }}</span>
                <i><em :style="{ width: `${item.value}%`, background: item.color }"></em></i>
                <b>{{ item.raw === null ? '—' : item.raw }}</b>
              </div>
            </div>
            <p class="role-note">旧角色属性不参与课程能力评分，也不影响本局。</p>
          </div>
        </div>
      </header>

      <el-alert
        v-if="homeError"
        class="block-alert"
        :title="homeError"
        type="warning"
        show-icon
        :closable="false"
      />

      <el-tabs v-model="activeTab" class="guide-tabs" @tab-change="syncTabToRoute">
        <el-tab-pane label="成长档案" name="profile">
          <div v-if="activeTab === 'profile'" class="tab-content">
            <GuideProfileSummary :student-no="studentNo" :course-code="courseId" @achievements="syncTabToRoute('achievements')"
              :progress="home?.progress" :task-counts="home?.taskCounts" :latest-run="latestRun" />
            <div class="record-actions">
              <button v-if="game" @click="navigate({ name:'TowerMap', query:{ courseId, from:'profile', view:'history' } })">翻阅历次战报 ›</button>
              <button @click="navigate({name:'DataCenter',query:{courseId, panel:'bag'}})">打开背包 ›</button>
            </div>
          </div>
        </el-tab-pane>
        <el-tab-pane label="学习概览" name="home">
          <div v-if="activeTab === 'home'" class="tab-content">
            <div v-if="home" class="home-grid">
              <div class="area-focus">
                <GuideFocusCard
                  :focus="home.focus"
                  :context="navigationContext"
                  :refreshing="refreshing"
                  :refresh-timed-out="refreshTimedOut"
                  @navigate="navigate"
                  @feedback="handleFeedback"
                  @refresh="handleRefresh"
                />
              </div>
              <div class="area-urgent">
                <UrgentTasks :tasks="home.urgentTasks" :context="navigationContext" @navigate="navigate" />
              </div>
              <div class="area-metrics">
                <HomeMetrics
                  :progress="home.progress"
                  :task-counts="home.taskCounts"
                  :trend="home.trend"
                  :recent-change="home.recentChange"
                />
              </div>
              <div class="area-trend">
                <ScoreTrend :trend="home.trend" @select="openGradesForTask" />
              </div>
            </div>
            <div v-else-if="!loading" class="empty-state">
              <p>{{ homeError || '成长档案数据暂未获取' }}</p>
              <el-button size="small" @click="loadHome">重新加载</el-button>
            </div>

            <section v-if="activeTab === 'home' && home" class="home-ability">
              <div class="section-heading">
                <h2>课程能力雷达</h2>
                <span>选择想加强的能力，查看对应练习。</span>
              </div>
              <StudentAbilityMapPanel :student-no="studentNo" :course-code="courseId" />
              <el-collapse v-if="feedbackPoints.length" class="home-feedback">
                <el-collapse-item title="展开最近成绩反馈" name="home-feedback">
                  <article v-for="point in feedbackPoints" :key="`home-fb-${point.taskNo}`" class="feedback-row">
                    <div>
                      <strong>{{ point.taskName || `任务 ${point.taskNo}` }}</strong>
                      <p>{{ point.feedback }}</p>
                    </div>
                    <el-button size="small" plain @click="openGradesForTask(point.taskNo)">查看成绩详情</el-button>
                  </article>
                </el-collapse-item>
              </el-collapse>
            </section>

            <footer v-if="home" class="source-footer">
              <span>数据时间：{{ home.asOf || '未知' }}</span>
              <el-tag
                v-for="item in sourceTags"
                :key="item.source"
                size="small"
                :type="item.status === 'ok' ? 'success' : item.status === 'mock' ? 'info' : 'warning'"
                effect="plain"
              >
                {{ item.label }} · {{ item.statusText }}
              </el-tag>

            </footer>
          </div>
        </el-tab-pane>

        <el-tab-pane label="成绩反馈" name="grades">
          <div v-if="activeTab === 'grades'" class="grade-spread" :class="{ 'has-trend': home?.trend?.length }">
            <ScoreTrend v-if="home?.trend?.length" :trend="home.trend" @select="openGradesForTask" />
            <GuideGrades :student-no="studentNo" :course-code="courseId" :task-no="taskNo" @clear="openGradesForTask('')" />
          </div>
        </el-tab-pane>

        <el-tab-pane label="能力雷达" name="ability">
          <div v-if="activeTab === 'ability'" class="tab-content ability-tab">
            <StudentAbilityMapPanel :student-no="studentNo" :course-code="courseId" />

          </div>
        </el-tab-pane>

        <el-tab-pane label="学习进度" name="progress">
          <div v-if="activeTab === 'progress'" class="tab-content">
            <GuideProgress
              :progress="home?.progress"
              :task-counts="home?.taskCounts"
              :latest-run="latestRun"
              :latest-run-error="latestRunError"
              :course-id="courseId"
              @navigate="navigate"
            />
          </div>
        </el-tab-pane>
        <el-tab-pane label="成就勋章" name="achievements">
          <AchievementWall v-if="activeTab==='achievements'" :student="studentNo" :course-id="courseId" :course-name="courseName"
            :report="archiveBack.name === 'TowerMap' ? archiveBack.query : undefined" />
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup>
import { battleNumber, campGame, resumeRoom, modeNames } from '../student/tower/model'
import { ElCollapse, ElCollapseItem } from 'element-plus'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchCourse } from '../api'
import { getProfileSummary } from '../api/profile'
import { getCurrentUser, getCourseId, getStudentId } from '../utils/authContext'
import '../student/guide/archive.css'
import { ElMessage } from 'element-plus'
import { gameBackgrounds } from '../data/gameAssetManifest'
import StudentAbilityMapPanel from '../components/StudentAbilityMapPanel.vue'
import { useGuideData } from '../student/guide/useGuideData'
import { formatSourceStatus, normalizeTrend } from '../student/guide/model'
import GuideFocusCard from '../student/guide/components/GuideFocusCard.vue'
import UrgentTasks from '../student/guide/components/UrgentTasks.vue'
import HomeMetrics from '../student/guide/components/HomeMetrics.vue'
import ScoreTrend from '../student/guide/components/ScoreTrend.vue'
import GuideGrades from '../student/guide/components/GuideGrades.vue'
import GuideProgress from '../student/guide/components/GuideProgress.vue'
import AchievementWall from '../student/hall/AchievementWall.vue'
import GuideProfileSummary from '../student/guide/components/GuideProfileSummary.vue'

const VALID_TABS = ['home', 'grades', 'ability', 'progress', 'profile', 'achievements']
const route = useRoute()
const router = useRouter()
const user = getCurrentUser()
const studentNo = computed(() => getStudentId(user))
const courseId = computed(() => getCourseId(route))
const courseName = computed(() => {
  const found = courseOptions.value.find(c => c.courseCode === String(courseId.value))
  return found?.courseName || route.query.courseName || localStorage.getItem('courseName') || ''
})
const archiveBack = computed(() => {
  const { from, runId, reportId } = route.query
  if (from === 'report' && typeof reportId === 'string' && typeof runId === 'string') {
    return { name:'TowerMap', query:{ courseId:courseId.value, runId, reportId } }
  }
  return { name:'DataCenter', query:{ courseId:courseId.value } }
})
const taskNo = computed(() => route.query.taskNo ? String(route.query.taskNo) : '')
const activeTab = ref(VALID_TABS.includes(String(route.query.tab || '')) ? String(route.query.tab) : 'home')

const {
  loading,
  home,
  homeError,
  latestRun,
  latestRunError,
  refreshing,
  refreshTimedOut,
  loadHome,
  refresh,
  sendFeedback,
  dispose
} = useGuideData(studentNo, courseId)

const courseOptions = ref([])
const profile = ref(null)
const profileError = ref('')

const pageStyle = computed(() => ({
  backgroundImage: `linear-gradient(180deg, rgba(6, 11, 12, .69), rgba(6, 11, 12, .91)), url(${gameBackgrounds.treasure})`
}))

const game = computed(() => campGame(latestRun.value))
const runActive = computed(() =>
  Boolean(latestRun.value?.runId && latestRun.value?.currentNodeId && latestRun.value?.status === 'active'))
const runNodeNumber = computed(() => battleNumber(latestRun.value))
const continueButtonText = computed(() => {
  if (latestRun.value?.battle?.phase === 'settled') return '查看本场战报'
  return runActive.value ? `继续第 ${runNodeNumber.value} 关` : '进入知识之塔'
})

const levelLabel = computed(() => `Lv.${profile.value?.level || 1}`)
const attributes = computed(() => {
  const rawValue = value => {
    if (value === null || value === undefined || Number.isNaN(Number(value))) return null
    return Math.max(0, Math.min(100, Math.round(Number(value))))
  }
  const items = [
    { key: 'atk', label: '攻击', value: rawValue(profile.value?.atk), color: '#e9bd6d' },
    { key: 'def', label: '防御', value: rawValue(profile.value?.def), color: '#b98c55' },
    { key: 'hp', label: '精力', value: rawValue(profile.value?.hp), color: '#d36b4f' }
  ]
  return items.map(item => ({ ...item, raw: item.value, value: item.value ?? 0 }))
})

const navigationContext = computed(() => ({
  courseId: courseId.value,
  studentNo: studentNo.value,
  from: 'home',
  recId: home.value?.focus?.recId || ''
}))
const sourceTags = computed(() => formatSourceStatus(home.value?.sourceStatus || []))
const feedbackPoints = computed(() =>
  normalizeTrend(home.value?.trend || []).filter(point => point.feedback).slice(-3))

const loadCourses = async () => {
  try {
    const res = await searchCourse('')
    if (res?.data?.code === 200) {
      const list = Array.isArray(res.data.data) ? res.data.data : (res.data.data?.courses || res.data.data?.records || [])
      const mapped = list.map(item => {
        const code = item?.courseCode ?? item?.course_code ?? item?.code ?? item?.id
        const name = item?.courseName ?? item?.course_name ?? item?.name ?? `课程 ${code}`
        return code === undefined || code === null ? null : { courseCode: String(code), courseName: String(name) }
      }).filter(Boolean)
      courseOptions.value = mapped
    }
  } catch {
    // 课程列表失败不影响驾驶舱渲染；至少保留当前课程选项
  }
  if (courseId.value && !courseOptions.value.some(c => c.courseCode === String(courseId.value))) {
    courseOptions.value = [
      ...courseOptions.value,
      { courseCode: String(courseId.value), courseName: courseName.value || `课程 ${courseId.value}` }
    ]
  }
}

let profileSeq = 0

const loadProfile = async () => {
  const currentStudentNo = studentNo.value
  const currentCourseId = courseId.value
  if (!currentStudentNo || !currentCourseId) {
    profileSeq++
    profile.value = null
    return
  }
  const token = ++profileSeq
  profileError.value = ''
  try {
    const res = await getProfileSummary(currentStudentNo, currentCourseId)
    if (token !== profileSeq) return
    if (res?.data?.code === 200) {
      const data = res.data.data || {}
      profile.value = data.profile || data || null
    } else {
      profile.value = null
    }
  } catch {
    if (token !== profileSeq) return
    profile.value = null
    profileError.value = '角色属性暂未获取'
  }
}

const handleCourseChange = value => {
  const next = String(value || '')
  if (!next || next === String(courseId.value)) return
  // The route guard validates membership and asks before changing the saved course.
  const query = { courseId: next, tab: activeTab.value }
  router.replace({ path: route.path, query })
}

const continueExpedition = () => {
  const query = { courseId: String(courseId.value), from: 'home' }
  if (runActive.value) {
    query.runId = String(latestRun.value.runId)
    const node = resumeRoom(latestRun.value)
    query.nodeId = String(node?.nodeId || latestRun.value.currentNodeId)
    if (node?.kpId) query.kpId = String(node.kpId)
  }
  router.push({ name: 'TowerMap', query })
}

const navigate = (location, step) => {
  if (!location) return
  router.push(location)
}

const handleFeedback = async ({ recId, actionId, event, stepId }) => {
  const saved=await sendFeedback(recId,actionId,event,stepId)
  if (event==='open') return
  if(!saved) {ElMessage.warning('反馈未保存，请再试一次。'); return}
  if (event === 'skip') await loadHome()
  else ElMessage.success('已记下你的反馈。')
}

const handleRefresh = async actionId => {
  await refresh(actionId)
}

const openGradesForTask = taskNoValue => {
  router.replace({ path: route.path, query: { courseId:courseId.value, tab:'grades', taskNo:taskNoValue ? String(taskNoValue) : undefined } })
}

const syncTabToRoute = name => {
  const tab = typeof name === 'string' ? name : activeTab.value
  if (!VALID_TABS.includes(tab)) return
  activeTab.value = tab
  if (String(route.query.tab || 'home') !== tab) {
    const query = { ...route.query, tab }
    if (tab !== 'grades') delete query.taskNo
    if (tab !== 'ability') delete query.abilityId
    router.replace({ path: route.path, query })
  }
}

watch(() => route.query.tab, value => {
  const next = VALID_TABS.includes(String(value || '')) ? String(value) : 'home'
  if (next !== activeTab.value) activeTab.value = next
})

watch(courseId, () => {
  if (!studentNo.value || !courseId.value) return
  loadHome()
  loadProfile()
  if (!courseOptions.value.some(c => c.courseCode === String(courseId.value))) loadCourses()
})

onMounted(() => {
  if (window.scrollY>0) window.scrollTo(0,0)
  if (!studentNo.value || !courseId.value) return
  loadCourses()
  loadHome()
  loadProfile()
})

onBeforeUnmount(() => {
  dispose()
})
</script>

<style scoped>
.grade-spread {display:grid;align-items:start;gap:16px;margin-top:14px}
.grade-spread > * {min-width:0}
@media(min-width:930px){.grade-spread.has-trend{grid-template-columns:minmax(0,1fr) minmax(0,1.16fr)}}
@media(max-width:929px){.grade-spread:has(.result-card.highlighted) .guide-grades{grid-row:1}}
.data-center { min-height: 100vh; margin: 0; padding: 24px 28px; color: #f8edcf; background-position: center; background-size: cover; background-attachment: fixed; }
.data-shell { width: min(1180px, 100%); margin: 0 auto; }
.data-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 24px; padding: 8px 22px 22px; border-bottom: 1px solid rgba(232, 184, 91, .28); }
.header-main { min-width: 0; }
.back-button { margin-bottom: 18px; border-color: rgba(238, 181, 91, .36); color: #f8ebcb; background: rgba(255, 255, 255, .08); }
.kicker { margin: 0 0 7px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h1 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: clamp(32px, 5vw, 50px); letter-spacing: .08em; }
.header-sub { margin: 10px 0 0; color: #d6c19d; }
.header-side { display: grid; gap: 12px; justify-items: end; min-width: 280px; }
.course-bar { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 8px; }
.course-label { color: #cdb58e; font-size: 12px; }
.course-select { width: 150px; }
.run-error { flex-basis: 100%; text-align: right; color: #e6b28a; font-size: 12px; }
.expedition-button { font-weight: 700; }
.role-card { width: 100%; padding: 11px 13px; border: 1px solid rgba(232, 184, 91, .3); border-radius: 8px; background: rgba(41, 24, 17, .82); }
.role-head { display: flex; justify-content: space-between; align-items: center; color: #f5dfb8; font-size: 12px; }
.role-head b { color: #ffda85; font-family: Georgia, serif; font-size: 17px; }
.role-attrs { display: grid; gap: 6px; margin-top: 8px; }
.role-attrs > div { display: grid; grid-template-columns: 42px 1fr 28px; align-items: center; gap: 7px; color: #d6c19d; font-size: 12px; }
.role-attrs i { height: 6px; overflow: hidden; border-radius: 999px; background: rgba(255, 255, 255, .1); }
.role-attrs em { display: block; height: 100%; border-radius: inherit; }
.role-attrs b { color: #ffda85; text-align: right; }
.role-note { margin: 8px 0 0; color: #bda883; font-size: 11px; line-height: 1.5; }
.block-alert { margin-top: 14px; }
.guide-tabs { margin-top: 12px; }
.tab-content { padding-top: 4px; }
.home-grid { display: grid; grid-template-columns: minmax(0, 1.08fr) minmax(0, .92fr); grid-template-areas: "focus urgent" "metrics urgent" "trend urgent"; gap: 16px; align-items: start; }
.area-focus { grid-area: focus; }
.area-urgent { grid-area: urgent; }
.area-metrics { grid-area: metrics; }
.area-trend { grid-area: trend; }
.empty-state { display: grid; justify-items: center; gap: 10px; padding: 36px 16px; color: #d6c19d; }
.home-ability { margin-top: 22px; padding: 18px 20px; border: 1px solid rgba(232, 184, 91, .26); border-radius: 10px; background: rgba(18, 13, 13, .72); }
.section-heading { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; margin-bottom: 14px; }
.section-heading h2 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 24px; }
.section-heading span { color: #cdb58e; font-size: 12px; }
.home-feedback { margin-top: 14px; }
.feedback-row { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 8px 0; color: #f5dfb8; }
.feedback-row p { margin: 4px 0 0; color: #d6c19d; line-height: 1.6; font-size: 13px; }
.source-footer { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; margin-top: 16px; color: #bda883; font-size: 12px; }
.version-note { margin-left: auto; word-break: break-all; }
.ability-tab { display: grid; gap: 16px; }
:deep(.el-tabs__item) { color: #d6c19d; }
:deep(.el-tabs__item.is-active) { color: #ffda85; }
:deep(.el-tabs__active-bar) { background-color: #e8b85b; }
:deep(.el-tabs__nav-wrap::after) { background-color: rgba(232, 184, 91, .2); }
:deep(.el-collapse) { border: none; background: transparent; }
:deep(.el-collapse-item__header), :deep(.el-collapse-item__wrap) { background: transparent; color: #f5dfb8; border-color: rgba(232, 184, 91, .2); }
@media (max-width: 820px) {
  .data-center { margin: 0; padding: 20px 16px; }
  .data-header { flex-direction: column; padding-inline: 6px; }
  .header-side { justify-items: stretch; width: 100%; }
  .course-bar { justify-content: flex-start; }
  .run-error { text-align: left; }
  /* 手机阅读顺序：下一步建议 → 最近到期 → 指标 → 曲线 → 能力 */
  .home-grid { display: flex; flex-direction: column; }
  .area-focus { order: 1; }
  .area-urgent { order: 2; }
  .area-metrics { order: 3; }
  .area-trend { order: 4; }
  .feedback-row { flex-direction: column; align-items: flex-start; }
}
</style>

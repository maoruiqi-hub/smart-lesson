<template>
  <div class="data-center" :style="pageStyle" v-loading="loading" data-testid="data-center">
    <el-alert
      v-if="!studentNo || !courseId"
      title="缺少学习上下文"
      description="请先登录并选择课程后再进入学习驾驶舱。"
      type="warning"
      show-icon
      :closable="false"
    />
    <div v-else class="data-shell">
      <header class="data-header">
        <div class="header-main">
          <el-button class="back-button" @click="$router.back()">← 返回登塔</el-button>
          <p class="kicker">STUDENT CAMP · 学习驾驶舱</p>
          <h1>学习驾驶舱</h1>
          <p class="header-sub">从证据出发，决定下一步怎么学。</p>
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
          <div v-if="profile" class="role-card" data-testid="role-card">
            <div class="role-head">
              <span>角色游戏属性</span>
              <b>{{ levelLabel }}</b>
            </div>
            <div class="role-attrs">
              <div v-for="item in attributes" :key="item.key">
                <span>{{ item.label }}</span>
                <i><em :style="{ width: `${item.value}%`, background: item.color }"></em></i>
                <b>{{ item.raw === null ? '—' : item.raw }}</b>
              </div>
            </div>
            <p class="role-note">仅用于角色养成，不参与课程能力雷达计算。</p>
            <el-button
              class="role-profile-entry"
              size="small"
              plain
              data-testid="profile-entry"
              @click="openProfileTab"
            >查看角色资料 →</el-button>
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
        <el-tab-pane label="学习首页" name="home">
          <div v-if="activeTab === 'home'" class="tab-content">
            <div v-if="home" class="home-board">
              <div class="home-grid">
                <div class="area-metrics">
                  <HomeMetrics
                    :progress="home.progress"
                    :task-counts="home.taskCounts"
                    :trend="home.trend"
                    :recent-change="home.recentChange"
                    @navigate="handleMetricNavigate"
                  />
                </div>
                <div class="area-trend">
                  <ScoreTrend :trend="home.trend" @select-task="openGradesForTask" />
                </div>
                <div class="area-focus">
                  <GuideFocusCard
                    :focus="home.focus"
                    :trend="home.trend"
                    :urgent-tasks="home.urgentTasks"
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
              </div>
            </div>
            <div v-else-if="!loading" class="empty-state">
              <p>{{ homeError || '学习驾驶舱数据暂未获取' }}</p>
              <el-button size="small" @click="loadHome">重新加载</el-button>
            </div>

            <section v-if="activeTab === 'home'" class="home-ability">
              <div class="section-heading">
                <div>
                  <p class="kicker">ABILITY MAP</p>
                  <h2>课程能力雷达</h2>
                </div>
                <span class="panel-caption">当前课程 · {{ courseName }} · 次屏：课程能力、支撑知识点与成绩反馈</span>
              </div>
              <StudentAbilityMapPanel :student-no="studentNo" :course-code="courseId" theme="game" />
              <ElCollapse v-if="feedbackPoints.length" class="home-feedback">
                <ElCollapseItem title="展开最近成绩反馈" name="home-feedback">
                  <article v-for="point in feedbackPoints" :key="`home-fb-${point.taskNo}`" class="feedback-row">
                    <div>
                      <strong>{{ point.taskName || `任务 ${point.taskNo}` }}</strong>
                      <p>{{ point.feedback }}</p>
                    </div>
                    <el-button size="small" plain @click="openGradesForTask(point.taskNo)">查看成绩详情</el-button>
                  </article>
                </ElCollapseItem>
              </ElCollapse>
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
              <span v-if="home.version?.key" class="version-note">版本 {{ shortVersion(home.version.key) }}</span>
            </footer>
          </div>
        </el-tab-pane>

        <el-tab-pane label="成绩反馈" name="grades">
          <GuideGrades
            v-if="activeTab === 'grades'"
            :student-no="studentNo"
            :course-code="courseId"
            :task-no="taskNo"
          />
        </el-tab-pane>

        <el-tab-pane label="能力雷达" name="ability">
          <div v-if="activeTab === 'ability'" class="tab-content ability-tab">
            <StudentAbilityMapPanel :student-no="studentNo" :course-code="courseId" theme="game" />
          </div>
        </el-tab-pane>

        <el-tab-pane label="角色资料" name="profile">
          <div v-if="activeTab === 'profile'" class="tab-content">
            <CharacterProfile :student-no="studentNo" :course-code="courseId" />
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
      </el-tabs>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElCollapse, ElCollapseItem } from 'element-plus'
import { getCourseList } from '../api'
import { getProfileSummary } from '../api/profile'
import { getCurrentUser, getCourseId, getStudentId } from '../utils/authContext'
import { gameBackgrounds } from '../data/gameAssetManifest'
import StudentAbilityMapPanel from '../components/StudentAbilityMapPanel.vue'
import { useGuideData } from '../student/guide/useGuideData'
import { formatSourceStatus, normalizeTrend } from '../student/guide/model'
import { knowledgeGraphLocation, taskListLocation } from '../student/guide/destinations'
import GuideFocusCard from '../student/guide/components/GuideFocusCard.vue'
import UrgentTasks from '../student/guide/components/UrgentTasks.vue'
import HomeMetrics from '../student/guide/components/HomeMetrics.vue'
import ScoreTrend from '../student/guide/components/ScoreTrend.vue'
import GuideGrades from '../student/guide/components/GuideGrades.vue'
import GuideProgress from '../student/guide/components/GuideProgress.vue'
import CharacterProfile from '../student/guide/components/CharacterProfile.vue'

const VALID_TABS = ['home', 'grades', 'ability', 'progress', 'profile']
const route = useRoute()
const router = useRouter()
const user = ref(getCurrentUser())
const storageVersion = ref(0)
const studentNo = computed(() => getStudentId(user.value))
// 显式路由参数优先；无路由参数时回退 localStorage，storage 事件递增版本以刷新缓存值
const courseId = computed(() => {
  storageVersion.value
  return getCourseId(route)
})
const courseName = computed(() => {
  const found = courseOptions.value.find(c => c.courseCode === String(courseId.value))
  return found?.courseName || route.query.courseName || localStorage.getItem('courseName') || ''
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
  reset,
  dispose
} = useGuideData(studentNo, courseId)

const courseOptions = ref([])
const profile = ref(null)
const profileError = ref('')

const pageStyle = computed(() => ({
  backgroundImage: `linear-gradient(180deg, rgba(6, 8, 12, .2), rgba(6, 8, 12, .86)), url(${gameBackgrounds.mapAct1})`
}))

const runActive = computed(() =>
  Boolean(latestRun.value?.runId && latestRun.value?.currentNodeId && latestRun.value?.status === 'active'))
const runNodeNumber = computed(() => {
  const nodes = Array.isArray(latestRun.value?.nodes) ? latestRun.value.nodes : []
  const index = nodes.findIndex(n => String(n.nodeId) === String(latestRun.value?.currentNodeId))
  return index >= 0 ? index + 1 : 1
})
const continueButtonText = computed(() => runActive.value ? `继续第 ${runNodeNumber.value} 关` : '开始本次远征')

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
  runId: runActive.value ? latestRun.value?.runId : '',
  nodeId: runActive.value ? latestRun.value?.currentNodeId : '',
  recId: home.value?.focus?.recId || ''
}))
const sourceTags = computed(() => formatSourceStatus(home.value?.sourceStatus || []))
const feedbackPoints = computed(() =>
  normalizeTrend(home.value?.trend || []).filter(point => point.feedback).slice(-3))

const shortVersion = key => {
  const text = String(key || '')
  return text.length > 34 ? `${text.slice(0, 34)}…` : text
}

const loadCourses = async () => {
  try {
    const res = await getCourseList()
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
  const query = { ...route.query, courseId: next }
  delete query.taskNo
  router.replace({ path: route.path, query })
}

const continueExpedition = () => {
  const query = { courseId: String(courseId.value), from: 'home' }
  if (runActive.value) {
    query.runId = String(latestRun.value.runId)
    query.nodeId = String(latestRun.value.currentNodeId)
    const node = (latestRun.value.nodes || []).find(n => String(n.nodeId) === String(latestRun.value.currentNodeId))
    if (node?.kpId) query.kpId = String(node.kpId)
  }
  router.push({ name: 'TowerMap', query })
}

const navigate = (location, step) => {
  if (!location) return
  router.push(location)
}

const handleFeedback = async ({ recId, actionId, event, stepId }) => {
  await sendFeedback(recId, actionId, event, stepId)
  if (event === 'skip') await loadHome()
}

const handleRefresh = async actionId => {
  await refresh(actionId)
}

const handleMetricNavigate = payload => {
  if (!payload) return
  if (payload.kind === 'knowledge') {
    const loc = knowledgeGraphLocation(courseId.value, { status: payload.status, from: 'home' })
    if (loc) router.push(loc)
    return
  }
  if (payload.kind === 'tasks') {
    const loc = taskListLocation(courseId.value, { state: payload.state, from: 'home' })
    if (loc) router.push(loc)
    return
  }
  if (payload.kind === 'grades') {
    openGradesForTask('')
  }
}

const openGradesForTask = taskNoValue => {
  activeTab.value = 'grades'
  const query = { ...route.query, tab: 'grades' }
  if (taskNoValue) {
    query.taskNo = String(taskNoValue)
  } else {
    delete query.taskNo
  }
  router.replace({ path: route.path, query })
}

const openProfileTab = () => {
  activeTab.value = 'profile'
  const query = { ...route.query, tab: 'profile' }
  delete query.taskNo
  router.replace({ path: route.path, query })
}

const syncTabToRoute = name => {
  const tab = typeof name === 'string' ? name : activeTab.value
  if (!VALID_TABS.includes(tab)) return
  activeTab.value = tab
  if (String(route.query.tab || 'home') !== tab) {
    const query = { ...route.query, tab }
    if (tab !== 'grades') delete query.taskNo
    router.replace({ path: route.path, query })
  }
}

watch(() => route.query.tab, value => {
  const next = VALID_TABS.includes(String(value || '')) ? String(value) : 'home'
  if (next !== activeTab.value) activeTab.value = next
})

let lastContextKey = ''

const handleContextChange = () => {
  const key = `${studentNo.value || ''}|${courseId.value || ''}`
  if (key === lastContextKey) return
  lastContextKey = key
  // 切课/切账号：先同步清空旧上下文（首页、最近局、刷新状态、角色属性），再按新上下文加载
  reset()
  profileSeq++
  profile.value = null
  profileError.value = ''
  if (!studentNo.value || !courseId.value) return
  loadHome()
  loadProfile()
  if (!courseOptions.value.some(c => c.courseCode === String(courseId.value))) loadCourses()
}

watch([studentNo, courseId], handleContextChange)

// 其他标签页切换账号后，storage 事件会更新登录身份并触发上下文清空
const handleStorageChange = () => {
  const next = getCurrentUser()
  user.value = next || null
  storageVersion.value++
}

onMounted(() => {
  window.addEventListener('storage', handleStorageChange)
  if (!studentNo.value || !courseId.value) return
  handleContextChange()
})

onBeforeUnmount(() => {
  window.removeEventListener('storage', handleStorageChange)
  dispose()
})
</script>

<style scoped>
.data-center { min-height: 100vh; margin: -20px; padding: 30px 28px 54px; color: #f8edcf; background-position: center; background-size: cover; background-attachment: fixed; }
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
.role-card { width: 100%; padding: 11px 13px; border: 1px solid rgba(232, 184, 91, .3); border-radius: 8px; background: linear-gradient(145deg, rgba(55, 29, 21, .78), rgba(16, 12, 13, .86)); box-shadow: inset 0 1px 0 rgba(255, 218, 133, .06); }
.role-head { display: flex; justify-content: space-between; align-items: center; color: #f5dfb8; font-size: 12px; }
.role-head b { color: #ffda85; font-family: Georgia, serif; font-size: 17px; }
.role-attrs { display: grid; gap: 6px; margin-top: 8px; }
.role-attrs > div { display: grid; grid-template-columns: 42px 1fr 28px; align-items: center; gap: 7px; color: #d6c19d; font-size: 12px; }
.role-attrs i { height: 6px; overflow: hidden; border-radius: 999px; background: rgba(255, 255, 255, .1); }
.role-attrs em { display: block; height: 100%; border-radius: inherit; }
.role-attrs b { color: #ffda85; text-align: right; }
.role-note { margin: 8px 0 0; color: #bda883; font-size: 11px; line-height: 1.5; }
.role-profile-entry { width: 100%; margin-top: 8px; border-color: rgba(232, 184, 91, .36); color: #ffda85; background: rgba(232, 184, 91, .08); }
.block-alert { margin-top: 14px; }
.guide-tabs { margin-top: 12px; }
.tab-content { padding-top: 4px; }
.home-board { border: 1px solid rgba(232, 184, 91, .28); border-radius: 10px; background: linear-gradient(145deg, rgba(55, 29, 21, .92), rgba(9, 11, 15, .94)); box-shadow: 0 16px 38px rgba(0, 0, 0, .32), inset 0 1px 0 rgba(255, 218, 133, .08); overflow: hidden; }
.home-grid { display: grid; grid-template-columns: minmax(0, 1.12fr) minmax(0, .88fr); grid-template-areas: "metrics focus" "trend urgent"; gap: 0; align-items: stretch; }
.area-metrics { grid-area: metrics; padding: 18px 20px 14px; border-bottom: 1px solid rgba(232, 184, 91, .16); }
.area-trend { grid-area: trend; padding: 16px 20px 18px; }
.area-focus { grid-area: focus; padding: 18px 20px 16px; border-left: 1px solid rgba(232, 184, 91, .16); border-bottom: 1px solid rgba(232, 184, 91, .16); }
.area-urgent { grid-area: urgent; padding: 16px 20px 18px; border-left: 1px solid rgba(232, 184, 91, .16); }
.home-board :deep(.home-metrics),
.home-board :deep(.score-trend),
.home-board :deep(.guide-focus),
.home-board :deep(.urgent-tasks) { padding: 0; border: 0; border-radius: 0; background: transparent; box-shadow: none; }
.empty-state { display: grid; justify-items: center; gap: 10px; padding: 36px 16px; color: #d6c19d; }
.home-ability { margin-top: 22px; padding: 18px 20px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 10px; background: linear-gradient(145deg, rgba(55, 29, 21, .92), rgba(9, 11, 15, .94)); box-shadow: 0 16px 38px rgba(0, 0, 0, .32), inset 0 1px 0 rgba(255, 218, 133, .08); overflow: hidden; }
.section-heading { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; margin-bottom: 14px; padding-bottom: 12px; border-bottom: 1px solid rgba(232, 184, 91, .16); }
.section-heading .kicker { margin: 0 0 4px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
.section-heading h2 { margin: 0; color: #ffda85; font-family: Georgia, serif; font-size: 24px; }
.section-heading .panel-caption { color: #cdb58e; font-size: 12px; }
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
  .data-center { margin: -16px; padding: 20px 16px 40px; }
  .data-header { flex-direction: column; padding-inline: 6px; }
  .header-side { justify-items: stretch; width: 100%; }
  .course-bar { justify-content: flex-start; }
  .run-error { text-align: left; }
  /* 手机阅读顺序：下一步建议 → 最近到期 → 指标 → 曲线 → 能力 */
  .home-grid { display: flex; flex-direction: column; }
  .area-focus { order: 1; padding: 16px 16px 14px; border-left: 0; border-bottom: 1px solid rgba(232, 184, 91, .16); }
  .area-urgent { order: 2; padding: 14px 16px 16px; border-left: 0; border-bottom: 1px solid rgba(232, 184, 91, .16); }
  .area-metrics { order: 3; padding: 16px 16px 12px; }
  .area-trend { order: 4; padding: 14px 16px 16px; }
  .section-heading { flex-wrap: wrap; }
  .role-card { width: 100%; }
  .feedback-row { flex-direction: column; align-items: flex-start; }
}
</style>

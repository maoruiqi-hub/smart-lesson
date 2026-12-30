<template>
  <div class="data-center" :class="{embedded:modal}" :style="pageStyle" v-loading="loading" data-testid="data-center">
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
          <el-button v-if="!modal" class="back-button" @click="$router.replace(archiveBack)">{{ archiveBack.name === 'TowerMap' ? '‹ 返回战报' : '‹ 返回营地' }}</el-button>
          <p class="kicker">星火营地</p>
          <h1 v-if="!modal">个人资料</h1>
          <p class="header-sub">{{ user.name || user.username }}　·　{{ courseName }}</p>
        </div>
        <div class="header-side">
          <div class="course-bar">
            <span class="course-label">当前课程</span>
            <el-select :teleported="false"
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
            <el-button v-if="!modal" @click="signOut">退出登录</el-button>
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
        <el-tab-pane label="成长足迹" name="profile">
          <div v-if="activeTab === 'profile'" class="tab-content">
            <GuideProfileSummary :student-no="studentNo" :course-code="courseId" />
            <CharacterProfile class="profile-archive" :student-no="studentNo" :course-code="courseId" />
            <div class="record-actions">
              <button @click="navigate({ name:'TowerMap', query:{ courseId, from:'profile', view:'history' } })">翻阅历次战报 ›</button>
            </div>
          </div>
        </el-tab-pane>
        <el-tab-pane label="学习建议" name="home">
          <div v-if="activeTab === 'home'" class="tab-content">
            <div v-if="home" class="home-grid">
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
            <div v-else-if="!loading" class="empty-state">
              <p>{{ homeError || '成长档案数据暂未获取' }}</p>
              <el-button size="small" @click="loadHome">重新加载</el-button>
            </div>

          </div>
        </el-tab-pane>

        <el-tab-pane label="成绩反馈" name="grades">
          <div v-if="activeTab === 'grades'" class="grade-spread" :class="{ 'has-trend': home?.trend?.length }">
            <ScoreTrend v-if="home?.trend?.length" :trend="home.trend" @select="openGradesForTask" />
            <GuideGrades :student-no="studentNo" :course-code="courseId" :task-no="taskNo" @clear="openGradesForTask('')" />
          </div>
        </el-tab-pane>

        <el-tab-pane label="课程能力雷达" name="ability">
          <div v-if="activeTab === 'ability'" class="tab-content ability-tab">
            <StudentAbilityMapPanel :student-no="studentNo" :course-code="courseId" theme="game" />

          </div>
        </el-tab-pane>

      </el-tabs>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchCourse } from '../../../api'
import { getCurrentUser, getCourseId, getStudentId } from '../../../utils/authContext'
import '../archive.css'
import { ElMessage } from 'element-plus'
import treasure from '../../../assets/game/backgrounds/generated/bg-treasure-library-vault.jpg'
import StudentAbilityMapPanel from '../../../components/StudentAbilityMapPanel.vue'
import { useGuideData } from '../useGuideData'
import GuideFocusCard from './GuideFocusCard.vue'
import UrgentTasks from './UrgentTasks.vue'
import ScoreTrend from './ScoreTrend.vue'
import GuideGrades from './GuideGrades.vue'
import GuideProfileSummary from './GuideProfileSummary.vue'
import CharacterProfile from './CharacterProfile.vue'

import { logout } from '../../tower/api'
const props = defineProps({ mode: { type: String, default: 'page' }, guide: Object })
const modal = props.mode === 'modal'
const VALID_TABS = ['profile', 'home', 'grades', 'ability']
function tabFor(tab) {
  return VALID_TABS.includes(tab) ? tab : 'profile'
}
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
const taskNo = ref('')
const activeTab = ref('profile')
if (!modal) {
  watch(() => [route.query.tab, route.query.taskNo], ([tab, task]) => {
    activeTab.value = tabFor(tab)
    taskNo.value = tab === 'grades' && task ? String(task) : ''
  }, { immediate: true })
}

const {
  loading,
  home,
  homeError,
  refreshing,
  refreshTimedOut,
  loadHome,
  refresh,
  sendFeedback,
  reset,
  dispose
} = props.guide || useGuideData(studentNo, courseId)

const courseOptions = ref([])
const pageStyle = computed(() => ({
  backgroundImage: `linear-gradient(180deg, rgba(6, 11, 12, .69), rgba(6, 11, 12, .91)), url(${treasure})`
}))
const navigationContext = computed(() => ({
  courseId: courseId.value,
  studentNo: studentNo.value,
  from: 'home',
  recId: home.value?.focus?.recId || ''
}))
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

const handleCourseChange = value => {
  const next = String(value || '')
  if (!next || next === String(courseId.value)) return
  // The route guard validates membership and asks before changing the saved course.
  const query = modal ? { courseId: next } : { courseId: next, tab: activeTab.value }
  router.replace({ name: 'DataCenter', query })
}

async function signOut() {
  if (!window.confirm('确认退出登录？未提交的本地草稿将清除。')) return
  try { await logout(router) } catch (error) { ElMessage.error(error?.message || '退出失败，请重试') }
}

const navigate = location => {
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


function openGradesForTask(value) {
  taskNo.value = value ? String(value) : ''
  syncTabToRoute('grades')
}

function syncTabToRoute(name) {
  const tab = tabFor(name)
  activeTab.value = tab
  if (tab !== 'grades') taskNo.value = ''
  if (modal) return
  const query = { ...route.query, tab }
  if (taskNo.value) query.taskNo = taskNo.value
  else delete query.taskNo
  if (tab !== 'ability') delete query.abilityId
  router.replace({ path: route.path, query })
}

watch(courseId, () => {
  if (!studentNo.value || !courseId.value) return
  if (!props.guide) {
    // 切课先同步清空旧上下文（首页、闯关、成绩与反馈状态），再按新课程加载
    reset()
    loadHome()
  }
  if (!courseOptions.value.some(c => c.courseCode === String(courseId.value))) loadCourses()
})

onMounted(() => {
  if (!modal && window.scrollY>0) window.scrollTo(0,0)
  if (!studentNo.value || !courseId.value) return
  loadCourses()
  if (!props.guide) loadHome()
})

onBeforeUnmount(() => {
  if (!props.guide) dispose()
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
.kicker { margin: 0 0 7px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h1 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: clamp(32px, 5vw, 50px); letter-spacing: .08em; }
.header-sub { margin: 10px 0 0; color: #d6c19d; }
.header-side { display: grid; gap: 12px; justify-items: end; min-width: 280px; }
.course-bar { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 8px; }
.course-label { color: #cdb58e; font-size: 12px; }
.course-select { width: 150px; }
.run-error { flex-basis: 100%; text-align: right; color: #e6b28a; font-size: 12px; }
.expedition-button { font-weight: 700; }
.block-alert { margin-top: 14px; }
.guide-tabs { margin-top: 12px; }
.tab-content { padding-top: 4px; }
.profile-archive { margin-top: 16px; }
.home-grid { display: grid; grid-template-columns: minmax(0, 1.08fr) minmax(0, .92fr); grid-template-areas: "focus urgent"; gap: 16px; align-items: start; }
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
:deep(.el-tabs__active-bar) { background-color: #e8b85b; }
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
.data-center.embedded {min-height:0;padding:12px;background-image:none!important}
</style>

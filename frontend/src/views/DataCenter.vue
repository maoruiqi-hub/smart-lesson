<template>
  <div class="data-center">
    <header class="academy-hero">
      <p class="academy-label">魔法学院 · {{ tab === 'home' ? '课程营地' : '成长档案' }}</p>
      <h1>{{ tab === 'home' ? courseName : titles[tab] }}</h1>
      <router-link v-if="tab === 'home'" class="academy-button" :to="link('map')">进入塔图　→</router-link>
      <p v-else>{{ courseName }}</p>
    </header>
    <nav class="tabs" aria-label="课程记录">
      <router-link v-for="(label,key) in titles" :key="key" :class="{chosen:tab===key}"
        :aria-current-value="tab===key ? 'page' : 'false'" :to="link(key)">{{ label }}</router-link>
    </nav>
    <ProgressView v-if="tab==='progress'" class="academy-panel" :course-id="courseId" />
    <div v-else v-loading="loading">
      <el-alert v-if="loadError" :title="loadError" type="warning" :closable="false" />
      <section v-if="tab !== 'ability'" class="academy-stats">
        <article class="academy-panel"><span>累计提交</span><strong>{{ stats.totalSubmissions || 0 }}</strong><small>次</small></article>
        <article class="academy-panel"><span>平均得分</span><strong>{{ stats.averageScore || 0 }}</strong><small>分</small></article>
        <article class="academy-panel"><span>完成任务</span><strong>{{ stats.completedCount || 0 }}</strong><small>项</small></article>
        <article class="academy-panel"><span>学习时长</span><strong>{{ formatDuration(stats.totalStudyDuration) }}</strong></article>
      </section>

      <div class="academy-grid">
        <section v-if="tab !== 'ability'" class="academy-panel">
          <div class="panel-heading">
            <div><p class="academy-label">RECENT RECORDS</p><h2>{{ tab === 'grades' ? '成绩记录' : '最近提交' }}</h2></div>
            <span class="panel-mark">✦</span>
          </div>
          <div v-if="recentDetails.length" class="recent-list">
            <article v-for="item in recentDetails" :key="item.taskNo || item.submitTime || item.taskName" class="recent-item">
              <div class="recent-icon">{{ item.score == null ? '·' : item.score >= 80 ? '✓' : '!' }}</div>
              <div class="recent-copy">
                <strong>{{ item.taskName || item.taskType || '学习任务' }}</strong>
                <span>{{ item.taskType || '任务' }} · {{ item.submitTime || '最近完成' }}</span>
              </div>
              <b :class="scoreClass(item.score)">{{ item.score == null ? '待批改' : `${item.score}分` }}</b>
            </article>
          </div>
          <el-empty v-else description="暂无提交记录" :image-size="70" />
        </section>

        <section v-if="tab !== 'grades'" class="academy-panel">
          <div class="panel-heading">
            <div><p class="academy-label">LEARNING STATUS</p><h2>学习状态</h2></div>
            <span class="level-badge">Lv.{{ profile.level || 1 }}</span>
          </div>
          <div class="attribute-list">
            <div v-for="item in attributes" :key="item.key">
              <span>{{ item.label }}</span><b>{{ item.value }}%</b>
              <i><em :style="{ width: `${item.value}%`, background: item.color }"></em></i>
            </div>
          </div>
          <p class="profile-hint">这里展示游戏化学习状态，不参与课程能力映射计算。</p>
        </section>
      </div>

      <section v-if="tab === 'ability'" class="academy-panel ability-panel">
        <div class="panel-heading">
          <div><p class="academy-label">ABILITY COMPARISON</p><h2>课程能力对照</h2></div>
          <span class="panel-caption">当前课程 · {{ courseName }}</span>
        </div>
        <StudentAbilityMapPanel :student-no="studentNo" :course-code="courseId" />
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getStudentCourseStats } from '../api'
import { getProfileSummary } from '../api/profile'
import StudentAbilityMapPanel from '../components/StudentAbilityMapPanel.vue'
import ProgressView from './ProgressView.vue'
import { destination } from '../student/tower/navigation'
import { courseLabel, getCurrentUser, getCourseId, getStudentId } from '../utils/authContext'

const route = useRoute()
const user = getCurrentUser()
const studentNo = getStudentId(user)
const courseId = getCourseId(route)
const courseName = courseLabel(courseId)
const titles = { home:'概览', grades:'成绩记录', progress:'学习进度', ability:'课程能力' }
const tab = typeof route.query.tab === 'string' && Object.hasOwn(titles, route.query.tab) ? route.query.tab : 'home'
const link = action => destination(action, { courseId })
const loading = ref(true)
const loadError = ref('')
const stats = ref({})
const profile = ref({})

const recentDetails = computed(() => {
  const records = stats.value.details || []
  if (tab !== 'grades') return records.slice(0, 6)
  return route.query.taskNo ? records.filter(item => String(item.taskNo) === route.query.taskNo) : records
})
const clamp = value => Math.max(0, Math.min(100, Math.round(Number(value) || 0)))
const attributes = computed(() => [
  { key: 'atk', label: '解题力', value: clamp(profile.value.atk), color: '#348bdb' },
  { key: 'def', label: '基础度', value: clamp(profile.value.def), color: '#2eb3a2' },
  { key: 'hp', label: '学习信心', value: clamp(profile.value.hp), color: '#e5a736' }
])
const scoreClass = score => Number(score) >= 80 ? 'good' : Number(score) > 0 ? 'warn' : 'pending'
const formatDuration = seconds => {
  const value = Number(seconds) || 0
  if (!value) return '0 分钟'
  const minutes = Math.floor(value / 60)
  return minutes >= 60 ? `${Math.floor(minutes / 60)} 小时` : `${minutes} 分钟`
}

onMounted(async () => {
  if (tab === 'progress') return
  const fetchData = async (request, apply) => {
    try {
      const { data } = await request(studentNo, courseId)
      if (data.code !== 200) throw new Error()
      apply(data.data || {})
    } catch {
      loadError.value = '部分学习记录暂时无法加载，请稍后重试。'
    }
  }
  await Promise.all([
    tab !== 'ability' && fetchData(getStudentCourseStats, data => { stats.value = data }),
    tab !== 'grades' && fetchData(getProfileSummary, data => { profile.value = data.profile || data })
  ])
  loading.value = false
})
</script>

<style scoped>
.tabs { display:flex; gap:6px; overflow:auto; margin-bottom:18px }
.tabs a { padding:10px 18px; background:#f8fcff; border-radius:9px; color:#26547c; text-decoration:none; white-space:nowrap }
.tabs .chosen { background:#205fa6; color:white }
.panel-heading,.recent-item,.attribute-list > div { display:flex; justify-content:space-between; align-items:center; gap:10px }
.panel-heading p,.panel-heading h2 { margin:0 0 6px }
.panel-heading h2 { font-size:21px }
.recent-item { border-top:1px solid #e2eef7; padding:16px 0 }
.recent-icon,.level-badge { border-radius:12px; background:#e6f4ff; color:#1764ac; padding:9px }
.recent-copy { flex:1; overflow-wrap:anywhere }
.recent-copy span,.profile-hint,.panel-caption { display:block; font-size:13px; color:#546f88; margin-top:8px }
.attribute-list > div { flex-wrap:wrap; margin:18px 0 }
.attribute-list i { width:100%; background:#e8f3fa; border-radius:9px; overflow:hidden }
.attribute-list em { display:block; height:8px }
.ability-panel { margin-top:20px }
.good { color:#167560 }
.warn { color:#9b5012 }
</style>

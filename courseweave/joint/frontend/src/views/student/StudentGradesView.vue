<script setup lang="ts">
import '../../components/grades/assessment.css'
import { taskTitle } from '../../utils/taskTitle'
import { useListTable } from '../../composables/useListTable'
import { useContentWidth } from '../../composables/useContentWidth'
import { ArrowRight, ChatLineSquare, Download, MagicStick, Search } from '@element-plus/icons-vue'
import StudentGradeFeedback from '../../components/student/StudentGradeFeedback.vue'
import StudentScoreCharts from '../../components/student/StudentScoreCharts.vue'
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { exportStudentGradeReport, generateStudentLearningRecommendation, savedLearningRecommendation, type LearningRecommendation } from '../../api/grades'
import { getBook, getRecord, type Book, type GradeRecord } from '../../api/gradebook'
import { useUserStore } from '../../stores/user'
import { studentScope } from '../../stores/studentClass'
import MasteryPanel from '../../components/grades/MasteryPanel.vue'
import { labelFor, gradeText, publishedRecords } from '../../utils/studentScores'
import { dateTime, taskTypes } from '../../components/grades/gradeLabels'
import { useRecommendation } from '../../components/grades/useRecommendation'

const route=useRoute()
const userStore = useUserStore()
const activeClassId = computed(() => studentScope.classId)

const loading=ref(true)
const failed=ref(false)
const book=ref<Book>()
const student=computed(()=>book.value?.students[0])
const items=computed(()=>student.value?.records??[])
const published = computed(() => publishedRecords(items.value))
const recent = computed(() => published.value.filter(r => r.comment?.trim()).at(-1))
const keyword=ref('')
const recordsWidth = useContentWidth('records')
const compact = computed(() => recordsWidth.value > 0 && recordsWidth.value < 810)
const filter = ref('全部任务')
const filtered = computed(() => {
  const term = keyword.value.trim().toLowerCase()
  return items.value.filter(row => {
    if (filter.value === '有评语' && !(row.published && row.comment?.trim())) return false
    if (filter.value === '已发布' && !row.published) return false
    if (filter.value === '未发布' && row.published) return false
    return !term || [taskTitle(row.taskTitle), row.taskTitle].some(t => t.toLowerCase().includes(term))
  })
})
const adviceVisible = ref(false)
const tab=ref('scores')
const show=ref(false)
const detail=ref<GradeRecord>()
const selected=ref(0)
const reading=ref(false)
const error=ref(false)
let epoch=0, pick=0
async function fetchGrades(){
  const id=activeClassId.value, ticket=++epoch
  pick++
  show.value=false
  adviceVisible.value=false
  filter.value='全部任务'
  keyword.value=''
  book.value=undefined
  detail.value=undefined

  failed.value=false
  loading.value=!!id
  if(!id) return
  try{
    const data=await getBook(id)
    if(ticket!==epoch)return
    book.value=data
    if(route.query.taskId) void openRecord(Number(route.query.taskId))
  }catch{if(ticket===epoch)failed.value=true}
  finally{if(ticket===epoch)loading.value=false}
}
watch(activeClassId,fetchGrades,{immediate:true})
watch(()=>route.query.taskId, value => {
  show.value = false
  if (value) void openRecord(Number(value))
})
watch(()=>route.query.tab, value=>{tab.value=['graph','weak','overview'].includes(String(value))?String(value):'scores'},{immediate:true})
async function openRecord(taskId:number){
  const id=activeClassId.value
  if(!id || !published.value.some(r => r.taskId === taskId)) return
  const ticket=++pick
  show.value=true
  selected.value=taskId
  detail.value=undefined
  reading.value=true
  error.value=false
  try{const data=await getRecord(id,taskId);if(ticket===pick)detail.value=data}
  catch{if(ticket===pick)error.value=true}
  finally{if(ticket===pick)reading.value=false}
}

const {result: aiRecommendation, busy: aiLoading, generate: fetchLearningRecommendation, error: adviceError} =
  useRecommendation(computed(() => {
    const classId = activeClassId.value, studentId = userStore.state.user?.id
    return classId && studentId ? { classId, studentId } : null
  }), savedLearningRecommendation, generateStudentLearningRecommendation, normalizeLearningRecommendation)

const downloadBlobResponse = (response: { data: Blob; headers?: Record<string, string> }, fallbackFilename: string) => {
  const disposition = response.headers?.['content-disposition'] || response.headers?.['Content-Disposition'] || ''
  const filenameMatch = /filename\*=UTF-8''([^;]+)|filename="?([^";]+)"?/i.exec(disposition)
  const filename = filenameMatch?.[1] ? decodeURIComponent(filenameMatch[1]) : filenameMatch?.[2] || fallbackFilename
  const url = URL.createObjectURL(response.data)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

async function handleExportGrades() {
  const userId = userStore.state.user?.id
  const classId = activeClassId.value
  if (!userId || !classId) return
  const response = await exportStudentGradeReport({ classId, studentId: userId })
  downloadBlobResponse(response, 'student-grades.csv')
}
function normalizeLearningRecommendation(value: Partial<LearningRecommendation> | null | undefined): LearningRecommendation {
  return {
    summary: String(value?.summary || ''),
    priority: String(value?.priority || ''),
    weakPoints: Array.isArray(value?.weakPoints) ? value.weakPoints.map(String) : [],
    resources: Array.isArray(value?.resources) ? value.resources.map((item) => ({
      resourceId: item.resourceId,
      title: String(item.title || '推荐资源'),
      type: item.type ? String(item.type) : undefined,
      reason: String(item.reason || ''),
    })) : [],
    tasks: Array.isArray(value?.tasks) ? value.tasks.map((item) => ({
      taskId: item.taskId,
      title: String(item.title || '建议任务'),
      reason: String(item.reason || ''),
    })) : [],
    actions: Array.isArray(value?.actions) ? value.actions.map(String) : [],
  }
}

function showAdvice() {
  adviceVisible.value = true
  if (!aiRecommendation.value && !adviceError.value) void fetchLearningRecommendation()
}
useListTable(filtered)
</script>

<template>
  <section class="results assessment-scope">
    <header>
      <h1>成绩反馈</h1>
      <div class="actions">
        <el-button v-if="student && tab === 'scores'" type="primary" plain :icon="MagicStick"
          :loading="aiLoading" @click="showAdvice">{{ aiRecommendation || adviceError ? 'AI 学习建议' : '生成 AI 学习建议' }}</el-button>
        <el-button :icon="Download" :disabled="!student?.publishedCount" @click="handleExportGrades">导出成绩</el-button>
      </div>
    </header>
    <el-skeleton v-if="loading" :rows="8" animated />
    <el-empty v-else-if="failed" description="加载成绩失败"><el-button @click="fetchGrades">重试</el-button></el-empty>
    <el-empty v-else-if="!activeClassId" description="请选择教学班" />
    <template v-else>
      <el-tabs v-model="tab" class="grade-tabs">
        <el-tab-pane label="我的成绩" name="scores" />
        <el-tab-pane label="知识点表现" name="overview" />
        <el-tab-pane label="薄弱知识点" name="weak" />
        <el-tab-pane label="个人知识图谱" name="graph" />
      </el-tabs>
      <MasteryPanel v-if="tab !== 'scores'" :key="activeClassId+'-'+tab" embedded personal :class-id="activeClassId"
        :initial="tab==='graph'?'graph':tab==='weak'?'weak':'overview'" />
      <template v-else-if="student">
        <article class="overview">
          <StudentScoreCharts :student="student" :trend="book?.trend ?? []" @open="openRecord" />
          <div v-if="recent" class="recent">
            <h2><el-icon><ChatLineSquare /></el-icon>最新评语</h2>
            <div class="excerpt">
              <strong>{{ taskTitle(recent.taskTitle) }}</strong>
              <span>{{ recent.comment }}</span>
            </div>
            <el-button link type="primary" @click="openRecord(recent.taskId)">查看反馈<el-icon><ArrowRight /></el-icon></el-button>
          </div>
        </article>
        <article ref="records" class="records">
          <header>
            <h2>任务成绩</h2>
            <div class="filters">
              <el-select v-model="filter" aria-label="筛选任务" class="filter">
                <el-option v-for="item in ['全部任务','已发布','未发布','有评语']" :key="item" :value="item" />
              </el-select>
              <el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索任务名称" aria-label="搜索任务名称" />
            </div>
          </header>
          <el-table v-if="!compact" ref="listTable" max-height="58vh" scrollbar-always-on :data="filtered" row-key="taskId" empty-text="暂无匹配的考核任务">
            <el-table-column prop="taskTitle" label="考核任务" min-width="202" show-overflow-tooltip>
              <template #default="{row}">{{ taskTitle(row.taskTitle) }}</template>
            </el-table-column>
            <el-table-column prop="component" label="类别" width="88" show-overflow-tooltip>
              <template #default="{row}">{{ row.component || taskTypes[row.taskType] || '—' }}</template>
            </el-table-column>
            <el-table-column label="得分 / 满分" align="right" width="126">
              <template #default="{row}"><strong>{{ row.published ? gradeText(row.score) : '—' }}</strong> / {{ row.totalScore ?? '—' }}</template>
            </el-table-column>
            <el-table-column label="百分制" min-width="154" align="center">
              <template #default="{row}">
                <div v-if="row.published && row.percent != null" class="rate">
                  <el-progress :percentage="row.percent" :show-text="false" :stroke-width="7" />
                  <strong>{{ row.percent }}</strong>
                </div>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="124" align="center">
              <template #default="{row}"><span :class="{ released: row.published }">{{ labelFor(row.status) }}</span></template>
            </el-table-column>
            <el-table-column v-if="recordsWidth >= 1140" label="提交时间" width="160"><template #default="{row}">{{ dateTime(row.submittedAt) }}</template></el-table-column>
            <el-table-column v-if="recordsWidth >= 980" label="发布时间" width="160"><template #default="{row}">{{ dateTime(row.publishedAt) }}</template></el-table-column>
            <el-table-column label="操作" fixed="right" width="102" align="center"><template #default="{row}">
              <el-button v-if="row.published" link type="primary" @click="openRecord(row.taskId)">查看详情</el-button>
              <span v-else>—</span>
            </template></el-table-column>
          </el-table>
          <div v-else class="mobile-tasks">
            <el-empty v-if="!filtered.length" description="暂无匹配的考核任务" />
            <section v-for="row in filtered" :key="row.taskId">
              <strong>{{ taskTitle(row.taskTitle) }}</strong>
              <div>
                <span>{{ labelFor(row.status) }}</span>
                <b v-if="row.published && row.score != null">{{ row.score }} / {{ row.totalScore }}</b>
                <el-button v-if="row.published" link type="primary" @click="openRecord(row.taskId)">查看详情</el-button>
              </div>
            </section>
          </div>
        </article>
      </template>
      <el-empty v-else :description="(book?.className || '当前教学班') + ' 暂无成绩记录'" />
    </template>
    <el-drawer v-model="show" size="min(820px, 96vw)" title="成绩与反馈" destroy-on-close>
      <el-skeleton v-if="reading" animated :rows="7" />
      <el-empty v-else-if="error" description="未能加载详情"><el-button @click="openRecord(selected)">重试</el-button></el-empty>
      <StudentGradeFeedback v-else-if="detail" :key="detail.taskId" :detail="detail" :class-id="activeClassId" />
    </el-drawer>
    <el-drawer v-model="adviceVisible" size="min(540px, 96vw)" title="AI 学习建议" destroy-on-close>
      <el-alert v-if="adviceError" :title="adviceError" type="warning" :closable="false" />
      <div v-if="aiRecommendation" class="advice">
        <p>{{ aiRecommendation.summary }}</p>
        <p v-if="aiRecommendation.priority">{{ aiRecommendation.priority }}</p>
        <template v-if="aiRecommendation.weakPoints.length">
          <h2>重点复习</h2><p>{{ aiRecommendation.weakPoints.join('、') }}</p>
        </template>
        <template v-if="aiRecommendation.actions.length">
          <h2>学习安排</h2>
          <ol><li v-for="action in aiRecommendation.actions" :key="action">{{ action }}</li></ol>
        </template>
        <template v-if="aiRecommendation.resources.length">
          <h2>推荐资源</h2>
          <p v-for="r in aiRecommendation.resources" :key="r.title"><strong>{{ r.title }}</strong> {{ r.reason }}</p>
        </template>
        <template v-if="aiRecommendation.tasks.length">
          <h2>推荐任务</h2>
          <p v-for="t in aiRecommendation.tasks" :key="t.title"><strong>{{ taskTitle(t.title) }}</strong> {{ t.reason }}</p>
        </template>
      </div>
      <el-skeleton v-else-if="aiLoading" :rows="5" animated />
      <template #footer>
        <el-button type="primary" :loading="aiLoading" @click="fetchLearningRecommendation">{{ aiRecommendation ? '重新生成' : '生成建议' }}</el-button>
      </template>
    </el-drawer>
  </section>
</template>

<style scoped>
.results { width: 100%; max-width: 1560px; margin: 0 auto; color: #1f2e46; font-size: 14px; line-height: 1.6; font-variant-numeric: tabular-nums; min-width: 0 }
header, .actions, .filters, .recent, .recent h2, .excerpt, .rate, .mobile-tasks section div {
  display: flex;
  align-items: center;
  gap: 12px;
}
header { justify-content: space-between; flex-wrap: wrap }
h1, h2, p { margin: 0 }
h1 { font-size: 22px; color: #18356c }
h2 { font-size: 17px }
.actions .el-button + .el-button { margin-left: 0 }
article, .results :deep(.mastery.solo) {
  background: white;
  border: 1px solid #e8edf4;
  border-radius: 14px;
  padding: 20px 24px;
  margin-bottom: 16px;
  box-shadow: var(--card-shadow);
  min-width: 0;
}
.overview, .records { container: grades / inline-size }
.recent { background: #edf4ff; gap: 20px; margin-top: 22px; padding: 14px 16px; border-radius: 10px }
.recent h2 { font-size: 15px; gap: 8px; color: #2853bc }
.recent h2 .el-icon { font-size: 19px }
.recent .el-button .el-icon { margin-left: 4px }
.excerpt { flex: 1; min-width: 0; font-size: 15px }
.excerpt > * { white-space: nowrap; overflow: hidden; text-overflow: ellipsis }
.excerpt strong { max-width: 40%; flex-shrink: 0 }
.excerpt span { color: #405570 }
.grade-tabs :deep(.el-tabs__header) { margin: 10px 0 16px }
.grade-tabs :deep(.el-tabs__item) { font-size: 15px }
.grade-tabs :deep(.el-tabs__item.is-active) { font-weight: 600 }
.results :deep(.el-drawer__header) { margin-bottom: 0; color: #25344b }
.results :deep(.mastery .topic-name), .results :deep(.chapter-list span:last-child) { color: var(--el-color-primary-dark-2) }
.results :deep(.mastery-graph .scene-bar button:hover) { background: #f3f7ff; color: var(--primary-hover) }
.results :deep(.mastery-graph .scene-bar nav button),
.results :deep(.mastery-graph .map-switch button[aria-pressed="true"]) { color: var(--primary-hover) }
.results :deep(.mastery-graph) { --kg-line: #dce5f5 }
.results :deep(.mastery-graph .course-root), .results :deep(.mastery-graph .plane button.current) {
  background: var(--el-color-primary); border-color: var(--el-color-primary); color: white;
}
.results :deep(.mastery-graph .PREREQUISITE) { stroke: var(--el-color-primary) }
.results :deep(.mastery-graph marker path) { fill: var(--el-color-primary) }
.results :deep(.el-table) {
  --el-table-header-bg-color: #f5f8ff;
  --el-table-row-hover-bg-color: #f1f6ff;
  --el-table-border-color: #e5ecf8;
}
.results :deep(.el-table th) { color: #41577b }
.filters { width: min(100%, 370px); gap: 10px }
.filter { flex: 0 0 116px }
.records .el-table { margin-top: 14px }
.records :deep(.el-table__cell) { padding: 10px 0 }
.released { color: var(--el-color-primary-dark-2) }
.rate { max-width: 160px; margin: auto; gap: 6px }
.rate .el-progress { flex: 1; min-width: 0 }
.rate strong { min-width: 46px; text-align: right }
.mobile-tasks section { padding: 14px 0; border-bottom: 1px solid #edf0f5; overflow-wrap: anywhere }
.mobile-tasks section > strong { font-size: 15px }
.mobile-tasks section div { margin-top: 6px; color: #53617a; flex-wrap: wrap }
.mobile-tasks .el-button { margin-left: auto }
.advice { line-height: 1.8; font-size: 15px; overflow-wrap: anywhere }
.advice h2 { margin: 18px 0 6px }
.advice p + p { margin-top: 8px }
.advice ol { padding-left: 20px; margin-top: 4px }
@container grades (max-width: 865px) {
  .recent { display: grid; grid-template-columns: 1fr auto; gap: 8px; align-items: start }
  .excerpt { grid-row: 2; grid-column: 1 / -1; display: block }
  .excerpt > * { display: block; max-width: none; white-space: normal; overflow-wrap: anywhere }
  .excerpt span { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical }
}
@media (max-width: 680px) {
  article { padding: 16px }
  .actions { gap: 8px }
  .actions .el-button { padding: 8px 10px }
  .filters { width: 100% }
  .filter { flex-basis: 106px }
  .grade-tabs :deep(.el-tabs__item) { padding: 0 10px }
}
</style>

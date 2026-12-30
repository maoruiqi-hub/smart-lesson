<script setup lang="ts">
import { useListTable } from '../../composables/useListTable'
import { TrendCharts, StarFilled, DocumentChecked, DataAnalysis, MagicStick } from '@element-plus/icons-vue'
import PublishedReview from '../../components/student/PublishedReview.vue'
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { exportStudentGradeReport, generateStudentLearningRecommendation, savedLearningRecommendation, type LearningRecommendation } from '../../api/grades'
import { getBook, getRecord, type Book, type GradeRecord } from '../../api/gradebook'
import { useUserStore } from '../../stores/user'
import { studentScope } from '../../stores/studentClass'
import MasteryPanel from '../../components/grades/MasteryPanel.vue'
import QuestionStem from '../../components/shared/QuestionStem.vue'
import QuestionPreview from '../../components/shared/QuestionPreview.vue'
import { labelFor, gradeText, answerText } from '../../utils/studentScores'

const route=useRoute()
const userStore = useUserStore()
const activeClassId = computed(() => studentScope.classId)
import { useRecommendation } from '../../components/grades/useRecommendation'

const loading=ref(true)
const failed=ref(false)
const book=ref<Book>()
const student=computed(()=>book.value?.students[0])
const items=computed(()=>student.value?.records??[])
const trend = computed(() => items.value
  .filter(r => r.published && r.percent != null && r.publishedAt)
  .sort((a, b) => (a.publishedAt ?? '').localeCompare(b.publishedAt ?? '') || a.taskId - b.taskId)
  .slice(-5))
const keyword=ref('')
const filtered=computed(()=>items.value.filter(t=>t.taskTitle.includes(keyword.value.trim())))
const tab=ref('scores')
const show=ref(false)
const detail=ref<GradeRecord>()
const selected=ref(0)
const reading=ref(false)
const wrong=ref(false)
const error=ref(false)
const questions=computed(()=>(detail.value?.questions??[]).filter(q=>!wrong.value || (q.score!=null && q.score<q.maxScore)))
const recent=computed(()=>items.value.find(t=>t.published && t.comment))
const stamp=(s?:string)=>s?.slice(0,16).replace('T',' ')??'—'
let epoch=0, pick=0
async function fetchGrades(){
  const id=activeClassId.value, ticket=++epoch
  pick++
  show.value=false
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
    if(items.value.some(t=>t.published && t.taskId===Number(route.query.taskId))) void openRecord(Number(route.query.taskId))
  }catch{if(ticket===epoch)failed.value=true}
  finally{if(ticket===epoch)loading.value=false}
}
watch(activeClassId,fetchGrades,{immediate:true})
watch(()=>route.query.tab, value=>{tab.value=['graph','weak','overview'].includes(String(value))?String(value):'scores'},{immediate:true})
async function openRecord(taskId:number){
  const id=activeClassId.value, ticket=++pick
  if(!id)return
  show.value=true
  selected.value=taskId
  detail.value=undefined
  reading.value=true
  error.value=false
  wrong.value=false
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
    summary: String(value?.summary || '暂未生成学习概述'),
    priority: String(value?.priority || '建议结合成绩、任务反馈和课程资料安排复习。'),
    weakPoints: Array.isArray(value?.weakPoints) ? value.weakPoints.map(String) : [],
    resources: Array.isArray(value?.resources) ? value.resources.map((item) => ({
      resourceId: item.resourceId,
      title: String(item.title || '推荐资源'),
      type: item.type ? String(item.type) : undefined,
      reason: String(item.reason || '与当前薄弱点相关'),
    })) : [],
    tasks: Array.isArray(value?.tasks) ? value.tasks.map((item) => ({
      taskId: item.taskId,
      title: String(item.title || '建议任务'),
      reason: String(item.reason || '建议复习或订正'),
    })) : [],
    actions: Array.isArray(value?.actions) ? value.actions.map(String) : [],
  }
}


useListTable(filtered)
</script>

<template>
  <section class="results">
    <header><h1>成绩反馈</h1>
      <el-button :disabled="!student?.publishedCount" @click="handleExportGrades">导出我的成绩</el-button>
    </header>
    <el-skeleton v-if="loading" :rows="8" animated />
    <el-empty v-else-if="failed" description="加载成绩失败"><el-button @click="fetchGrades">重试</el-button></el-empty>
    <el-empty v-else-if="!activeClassId" description="请选择教学班" />
    <template v-else>
      <el-tabs v-model="tab">
        <el-tab-pane label="我的成绩" name="scores" />
        <el-tab-pane label="知识点表现" name="overview" />
        <el-tab-pane label="薄弱知识点" name="weak" />
        <el-tab-pane label="个人知识图谱" name="graph" />
      </el-tabs>
      <MasteryPanel v-if="tab !== 'scores'" :key="activeClassId+'-'+tab" embedded personal :class-id="activeClassId"
        :initial="tab==='graph'?'graph':tab==='weak'?'weak':'overview'" />
      <template v-else-if="student">
        <div class="grades-dashboard">
          <article class="overview">
            <dl>
              <div>
                <dt><el-icon aria-hidden="true"><TrendCharts /></el-icon>当前阶段成绩</dt>
                <dd>{{ gradeText(student.stageScore) }}</dd>
              </div>
              <div>
                <dt><el-icon class="warning" aria-hidden="true"><DataAnalysis /></el-icon>已完成考核权重</dt>
                <dd>{{ student.completedWeight }}%</dd>
              </div>
              <div>
                <dt><el-icon class="success" aria-hidden="true"><DocumentChecked /></el-icon>已发布成绩</dt>
                <dd>{{ student.publishedCount }} 项</dd>
              </div>
              <div>
                <dt><el-icon aria-hidden="true"><StarFilled /></el-icon>最终综合成绩</dt>
                <dd>{{ student.finalScore ?? '待核算' }}</dd>
              </div>
            </dl>
            <section class="trend">
              <h2>最近成绩（百分制）</h2>
              <div v-if="trend.length" class="bars">
                <button v-for="row in trend" :key="row.taskId" type="button"
                  :title="row.taskTitle + ' · ' + stamp(row.publishedAt)"
                  :aria-label="row.taskTitle + '，百分制 ' + row.percent + ' 分，查看详情'"
                  @click="openRecord(row.taskId)">
                  <strong>{{ gradeText(row.percent) }}</strong>
                  <span class="track"><span :style="{ height: (row.percent ?? 0) + '%' }"></span></span>
                  <span>{{ row.publishedAt?.slice(5, 10) }}</span>
                </button>
              </div>
              <p v-else>暂无已发布的百分制成绩</p>
            </section>
          </article>
          <article class="advice" :class="{ empty: !aiRecommendation && !adviceError }">
            <header><h2><el-icon aria-hidden="true"><MagicStick /></el-icon>AI 学习建议</h2>
              <el-button type="primary" plain :loading="aiLoading" @click="fetchLearningRecommendation">{{ aiRecommendation ? '重新生成' : '生成建议' }}</el-button>
            </header>
            <p v-if="adviceError" role="status">{{ adviceError }}</p>
            <div v-if="aiRecommendation" class="advice-content">
              <p>{{ aiRecommendation.summary }} {{ aiRecommendation.priority }}</p>
              <p v-if="aiRecommendation.weakPoints.length">个人复习建议（与考试薄弱判定分开） {{ aiRecommendation.weakPoints.join('、') }}</p>
              <ul><li v-for="r in aiRecommendation.resources" :key="r.title">{{ r.title }} · {{ r.reason }}</li>
              <li v-for="t in aiRecommendation.tasks" :key="t.title">{{ t.title }} · {{ t.reason }}</li>
              <li v-for="action in aiRecommendation.actions" :key="action">{{ action }}</li></ul>
            </div>
          </article>
        </div>
        <article>
          <header><h2>成绩组成</h2><small>阶段成绩按已计分项目加权计算</small></header>
          <div class="composition">
            <div v-for="part in student.components" :key="part.label">
              <header><span>{{ part.label }} · {{ part.value }}%</span><strong>{{ gradeText(part.percent) }}</strong></header>
              <el-progress :percentage="part.percent??0" :show-text="false" />
              <small>已计 {{ part.completed }} / {{ part.taskCount }} 项　贡献 {{ gradeText(part.contribution,' 分') }}</small>
            </div>
          </div>
          <div v-if="recent" class="recent"><strong>近期评语</strong><span>{{ recent.taskTitle }}　{{ recent.comment }}</span>
            <el-button link type="primary" @click="openRecord(recent.taskId)">查看详情</el-button></div>
        </article>
        <article>
          <header><h2>任务成绩</h2><el-input v-model="keyword" clearable style="width:220px" placeholder="搜索任务名称"/></header>
          <el-table ref="listTable" max-height="58vh" scrollbar-always-on :data="filtered" row-key="taskId" empty-text="暂无匹配的考核任务">
            <el-table-column prop="taskTitle" label="考核任务" min-width="185" show-overflow-tooltip />
            <el-table-column prop="component" label="组成" width="96" />
            <el-table-column label="提交时间" width="165"><template #default="{row}">{{ stamp(row.submittedAt) }}</template></el-table-column>
            <el-table-column label="得分 / 满分" align="right" width="122"><template #default="{row}"><strong>{{ gradeText(row.score) }}</strong> / {{ row.totalScore??'—' }}</template></el-table-column>
            <el-table-column label="百分制" width="96" align="right"><template #default="{row}">{{ gradeText(row.percent) }}</template></el-table-column>
            <el-table-column label="状态" width="130" align="center"><template #default="{row}">{{ labelFor(row.status) }}</template></el-table-column>
            <el-table-column label="发布时间" width="165"><template #default="{row}">{{ stamp(row.publishedAt) }}</template></el-table-column>
            <el-table-column label="操作" fixed="right" width="94"><template #default="{row}">
              <el-button v-if="row.published" link type="primary" @click="openRecord(row.taskId)">查看详情</el-button>
              <span v-else>—</span>
            </template></el-table-column>
          </el-table>
        </article>
      </template>
      <el-empty v-else :description="(book?.className || '当前教学班') + ' 暂无成绩记录'" />
    </template>
    <el-drawer v-model="show" size="min(800px, 94vw)" title="成绩与反馈" destroy-on-close>
      <el-skeleton v-if="reading" animated :rows="7" />
      <el-empty v-else-if="error" description="未能加载详情"><el-button @click="openRecord(selected)">重试</el-button></el-empty>
      <div v-else-if="detail" class="feedback">
        <header><h2>{{ detail.taskTitle }}</h2><b>{{ gradeText(detail.score) }} / {{ detail.totalScore }}</b></header>
        <p class="grade-state">{{ labelFor(detail.status) }}</p>
        <div class="grade-dates">
          <div v-for="item in [['提交',detail.submittedAt],['批改',detail.gradedAt],['发布',detail.publishedAt]]" :key="item[0]">
            <small>{{item[0]}}</small> {{item[1]?stamp(item[1]):'暂无记录'}}
          </div>
        </div>
        <p v-if="detail.correctedAt">成绩更正于 {{ stamp(detail.correctedAt) }}</p>
        <p v-if="detail.knowledgeNodeNames?.length">相关知识点　{{ detail.knowledgeNodeNames.join('、') }}</p>
        <PublishedReview v-if="detail.taskType==='HOMEWORK'||detail.taskType==='EXAM'" :key="detail.taskId" :tid="detail.taskId" :cid="activeClassId"/>
        <template v-if="!detail.questions?.length">
          <section class="feedback-note"><h3>教师评语</h3><QuestionStem :stem="detail.comment || '暂无评语'" /></section>
          <h3>提交内容</h3><QuestionStem :stem="detail.text || '暂无可展示的答题明细'" />
          <el-button v-if="detail.taskType==='HOMEWORK'" link type="primary" @click="$router.push('/student/tasks/'+detail.taskId)">查看作业与附件</el-button>
        </template>
        <template v-else>
          <header><h3>逐题反馈 · {{ detail.questions.length }} 题</h3><el-checkbox v-model="wrong">仅看失分题</el-checkbox></header>
          <el-empty v-if="!questions.length" description="没有失分题" />
          <section v-for="q in questions" :key="q.questionId" class="mark">
            <header><strong>第 {{ detail.questions.indexOf(q)+1 }} 题　{{ q.knowledgeNodeNames?.join('、') }}</strong>
              <b :class="{low:q.score!=null&&q.score<q.maxScore}">{{ gradeText(q.score) }} / {{ q.maxScore }}</b></header>
            <QuestionPreview :stem="q.stem" :options="q.options" response-label="我的作答"
              :response="answerText(q)" :comment="q.comment || '暂无评语'" />
          </section>
        </template>
      </div>
    </el-drawer>
  </section>
</template>
<style scoped>
.results { width: 100%; max-width: 1560px; margin: 0 auto; color: #1d2129; font-size: 14px; line-height: 1.6; font-variant-numeric: tabular-nums; min-width: 0 }
header, .recent { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap }
h1, h2, h3, p { margin: 0 }
h1 { font-size: 22px }
h2 { font-size: 17px }
h3 { font-size: 15px; margin: 16px 0 }
small { color: #5f6c80; font-size: 13px }
article, .results :deep(.mastery.solo) {
  background: white;
  border: 1px solid #edf0f6;
  border-radius: 18px;
  padding: 20px 22px;
  margin-bottom: 18px;
  box-shadow: var(--card-shadow);
  min-width: 0;
}
.grades-dashboard { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr); column-gap: 18px }
.overview { display: grid; grid-template-columns: auto 1fr; gap: 22px; align-items: center }
dl { display: grid; gap: 10px; margin: 0 }
dl > div { position: relative; padding-left: 52px }
dt { color: #5f6c80; font-size: 13px }
dt .el-icon {
  position: absolute;
  top: 2px;
  left: 0;
  width: 40px;
  height: 40px;
  font-size: 20px;
  border-radius: 12px;
  background: var(--el-color-primary-light-9);
  color: var(--primary-color);
}
dt .success { color: #039467; background: #e6fff7 }
dt .warning { color: #e67700; background: #fff7e8 }
dd { font-size: 19px; font-weight: 700; margin: 0; line-height: 1.25 }
.trend { min-width: 0; background: #f7f8fb; padding: 16px; border-radius: 14px; align-self: stretch; display: flex; flex-direction: column }
.trend h2 { font-size: 14px; color: #4e5969 }
.trend p { margin: auto; color: #617087 }
.bars { display: flex; justify-content: space-evenly; gap: 2px; flex: 1; min-height: 145px; margin-top: 12px }
.bars button {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  background: none;
  border: none;
  padding: 0;
  color: #506078;
  font-size: 13px;
}
.bars button:hover { color: var(--primary-hover) }
.track { width: 22px; flex: 1; background: #e5e9f2; border-radius: 6px; display: flex; align-items: end; overflow: hidden }
.track span { width: 100%; background: var(--primary-color); border-radius: 6px }
.bars button:hover .track span { background: var(--primary-hover) }
.advice { background: #faf8ff; border-color: #e8e3ff; overflow-wrap: anywhere }
.advice h2 { display: flex; gap: 8px; align-items: center; color: #6d43cd }
.advice .el-button { color: #6741c3; border-color: #cec2f5; background: #f2eeff }
.advice .el-button:hover, .empty .el-button { background: #7350d4; border-color: #7350d4; color: white }
.empty { display: grid; place-content: center }
.empty header { flex-direction: column; gap: 18px }
.advice-content, .advice > p { margin-top: 12px; line-height: 1.8 }
.advice-content { max-height: 240px; overflow-y: auto; padding-right: 8px }
.advice-content ul { padding-left: 18px; margin-bottom: 0 }
.composition { display: grid; grid-template-columns: repeat(auto-fit, minmax(175px, 1fr)); gap: 16px; margin-top: 18px }
.composition .el-progress { margin: 10px 0 }
.recent { margin-top: 18px; padding: 12px 14px; background: var(--el-color-primary-light-9); border-radius: 10px; justify-content: start }
.recent span { flex: 1; min-width: 100px; overflow-wrap: anywhere; line-height: 1.6; display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 3; overflow: hidden }
.results :deep(.el-tabs__header) { margin: 10px 0 16px }
.results :deep(.mastery .topic-name), .results :deep(.mastery .chapter-list span:last-child) { color: var(--el-color-primary) }
.results :deep(.mastery .chapter-list button:hover) { background: var(--el-color-primary-light-9) }
article :deep(.el-table) { margin-top: 12px }
.feedback { line-height: 1.75 }
.feedback b { color: var(--el-color-primary); font-size: 18px; white-space: nowrap }
.mark { border-top: 1px solid #e5eaf4; padding: 14px 0 }
.mark header { margin-bottom: 10px }
pre { white-space: pre-wrap; overflow-wrap: anywhere; margin: 4px 0 0 }
.feedback .low { color: #b8542a }
@media (max-width: 1170px) {
  .grades-dashboard { grid-template-columns: minmax(0, 1fr) }
  .empty { display: block }
  .empty header { flex-direction: row }
}
@media (max-width: 680px) {
  .overview { grid-template-columns: 1fr }
  .overview dl { grid-template-columns: repeat(auto-fit, minmax(135px, 1fr)) }
  .recent span { order: 1; flex-basis: 100% }
  .trend { overflow-x: auto }
  .bars { min-width: 238px }
}
.feedback{overflow-wrap:anywhere}.feedback h3{font-size:16px;margin:14px 0 8px}.feedback header h2{font-size:20px}
.grade-dates{display:flex;flex-wrap:wrap;gap:8px 22px;padding-block:12px;border-block:1px solid #e1eae8;font-size:14px;color:#314e52}
.grade-dates small{color:#597373;margin-right:6px}.grade-state{color:#156b60;font-size:14px;margin:4px 0 12px}
.feedback-note{background:#f0f7f5;border-radius:9px;padding:14px 18px;margin:16px 0;color:#274c48}.feedback-note h3{margin-top:0}
@media(max-width:600px){.grade-dates{display:grid;gap:5px}.grade-dates div{display:flex;justify-content:space-between}}
</style>

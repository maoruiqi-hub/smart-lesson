<template>
  <section class="guide-grades" data-testid="guide-grades" v-loading="loading">
    <header class="grades-header">
      <div>

        <h2>成绩与反馈</h2>
        <button v-if="taskNo" type="button" class="clear-filter" @click="emit('clear')">‹ 查看全部成绩</button>
        <p v-else class="subtitle">待批改和退回的任务单独列在下方。</p>
      </div>
      <el-button size="small" @click="load" :loading="loading">刷新成绩</el-button>
    </header>

    <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false" />
    <template v-else-if="summary">
      <div class="source-row">
        <el-tag v-for="item in sourceStatus.filter(s => s.status!=='ok')" :key="item.source" size="small" :type="item.status === 'ok' ? 'success' : 'warning'" effect="plain">
          {{ item.label }} · {{ item.statusText }}{{ item.updatedAtLabel ? `（${item.updatedAtLabel}）` : '' }}
        </el-tag>
      </div>
      <p v-for="item in sourceStatus.filter(s => s.message && (s.status!=='ok' || s.source==='external'))" :key="`msg-${item.source}`" class="source-message">{{ item.message }}</p>

      <section v-if="summary.results.length" class="result-list">
        <article
          v-for="item in summary.results"
          :key="`${item.taskNo}-${item.submissionId || item.revision}`"
          class="result-card"
          :class="{ highlighted: taskNo && item.taskNo === String(taskNo) }"
        >
          <div class="result-head">
            <div>
              <strong>{{ item.taskName || `任务 ${item.taskNo}` }}</strong>
              <span>第 {{ item.attemptNo ?? '—' }} 次提交</span>
            </div>
            <div class="score-box">
              <b>{{ item.scoreText }}</b>
              <small v-if="item.pct !== null">{{ item.pct }}%</small>
              <small v-else>未设置满分</small>
            </div>
          </div>
          <p v-if="item.kpIds && item.kpIds.length" class="kp-line">关联知识点：{{ formatKpIds(item.kpIds) }}</p>
          <el-collapse :model-value="taskNo && String(taskNo) === item.taskNo ? ['fb-' + item.taskNo] : []">
            <el-collapse-item title="查看评语" :name="`fb-${item.taskNo}`">
              <p class="feedback-text">{{ item.feedbackText }}</p>
              <p class="meta-text">{{ item.timeBasis === 'external_formal' ? '评分时间' : '最近提交或批改' }}　{{ dateLabel(item.gradedAt) || '暂无时间' }}</p>
            </el-collapse-item>
          </el-collapse>
          <div class="grade-links">
            <router-link v-if="taskIds.has(item.taskNo)" :to="{name:'TaskDetail',params:{taskNo:item.taskNo},query:{courseId:courseCode, from:'grades',gradeTaskNo:item.taskNo}}">查看提交记录 ›</router-link>
            <router-link v-for="kp in gradePoints(item)" :key="kp.kpId" :to="pointLocation(kp.kpId,item.taskNo)">{{kp.name}} ›</router-link>
          </div>
        </article>
      </section>
      <el-empty v-else :image-size="64" description="暂无已发布成绩" />

      <section v-if="summary.pending.length" class="pending-panel">
        <h3>待批改 / 退回</h3>
        <ul>
          <li v-for="item in summary.pending" :key="`${item.taskNo}-${item.submissionId}`">
            <router-link v-if="item.taskNo" :to="{name:'TaskDetail', params:{taskNo:item.taskNo}, query:{courseId:courseCode, from:'grades'}}">{{ item.taskName || `任务 ${item.taskNo}` }} ›</router-link>
            <span v-else>{{ item.taskName || '待批改作业' }}</span>
            <small v-if="item.submittedAt" class="pending-time">{{ dateLabel(item.submittedAt) }}</small>
            <el-tag size="small" type="info">{{ pendingLabel(item.status) }}</el-tag>
          </li>
        </ul>
      </section>

      <section v-if="summary.kpScores.length" class="kp-panel">
        <h3>各知识点的表现</h3>
        <ul>
          <li v-for="kp in summary.kpScores" :key="kp.kpId">
            <router-link v-if="points.has(String(kp.kpId))" :to="pointLocation(kp.kpId,taskNo)">{{ points.get(String(kp.kpId)).name }} ›</router-link>
            <span v-else>{{ kp.name || `知识点 ${kp.kpId}` }}</span>
            <b>{{ kp.scorePct === null || kp.scorePct === undefined ? '暂未评估' : `${kp.scorePct}%` }}</b>
            <small>
              {{ kp.sampleCount ? `共 ${kp.sampleCount} 次` : '暂无次数' }}
              · {{ kp.basis === 'single_kp_task_approx' ? '按相关作业估算' : kp.basis === 'external' ? '课程评分' : '答题正确率' }}
            </small>
          </li>
        </ul>
      </section>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { dateLabel } from '../../study/presentation'
import { snapshot } from '../../study/api'
import { getGuideGrades } from '../api'
import { formatSourceStatus, gradesSummary } from '../model'

const props = defineProps({
  studentNo: { type: [String, Number], default: '' },
  courseCode: { type: [String, Number], default: '' },
  taskNo: { type: [String, Number], default: '' }
})
const emit = defineEmits(['loaded', 'error', 'clear'])
const study = ref(null)
const points = computed(() => new Map((study.value?.nodes || []).map(kp => [kp.kpId, kp])))
const taskIds = computed(() => new Set((study.value?.tasks || []).map(task => task.taskNo)))
function gradePoints(item) {
  const task = study.value?.tasks?.find(row => row.taskNo === item.taskNo)
  const ids = item.kpIds?.length ? item.kpIds : task?.kpIds || []
  return [...new Set(ids.map(String))].map(id => points.value.get(id)).filter(Boolean)
}
function pointLocation(kpId, taskNo) {
  return {name:'KnowledgeGraph',params:{code:props.courseCode},query:{courseId:props.courseCode, kpId, from:'grades',gradeTaskNo:taskNo || undefined}}
}
const formatKpIds = ids => (Array.isArray(ids) ? ids.map(id => String(id)).join('、') : '')

const loading = ref(false)
const error = ref('')
const response = ref(null)
let requestId = 0

const summary = computed(() => response.value ? gradesSummary(response.value) : null)
const sourceStatus = computed(() => formatSourceStatus(response.value?.sourceStatus || []))
const pendingLabel = status => ({
  submitted: '待批改',
  returned: '已退回',
  pending: '待发布',
  pending_publish: '待发布'
}[status] || status || '待处理')

const load = async () => {
  if (!props.studentNo || !props.courseCode) {
    error.value = '请先选择课程'
    return
  }
  const token = ++requestId
  loading.value = true
  error.value = ''
  try {
    study.value = null
    snapshot(props.courseCode).then(value => {
      if (token === requestId) study.value = value
    }).catch(() => {})
    const res = await getGuideGrades(props.courseCode, props.taskNo || undefined)
    if (token !== requestId) return
    if (res?.data?.code === 200) {
      response.value = res.data.data || null
      emit('loaded', response.value)
    } else {
      response.value = null
      error.value = res?.data?.msg || '成绩暂未获取'
      emit('error', error.value)
    }
  } catch (e) {
    if (token !== requestId) return
    response.value = null
    error.value = e?.response?.data?.msg || e?.message || '成绩暂未获取'
    emit('error', error.value)
  } finally {
    if (token === requestId) loading.value = false
  }
}

watch(() => [props.studentNo, props.courseCode, props.taskNo], load)
onMounted(load)
</script>

<style scoped>
.grade-links {display:flex;flex-wrap:wrap;gap:14px;margin-top:10px}
.grade-links:empty {display:none}
.grade-links a,.kp-panel a,.clear-filter {font:inherit;font-size:13px;color:#efcc8f;text-decoration:none;cursor:pointer;background:none;border:none;padding:0}
.clear-filter {margin-top:10px}
.grade-links a:hover,.kp-panel a:hover,.clear-filter:hover {text-decoration:underline}
.guide-grades { padding: 18px 20px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 9px; background: linear-gradient(145deg, rgba(55, 29, 21, .86), rgba(9, 11, 15, .9)); }
.grades-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.kicker { margin: 0 0 5px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h2 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 24px; }
.subtitle { margin: 8px 0 0; color: #cdb58e; font-size: 12px; line-height: 1.6; }
.source-row { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 14px; }
.source-message { margin: 6px 0 0; color: #d6c19d; font-size: 12px; }
.result-list { display: grid; gap: 10px; margin-top: 14px; }
.result-card { padding: 12px 14px; border: 1px solid rgba(232, 184, 91, .2); border-radius: 8px; background: rgba(255, 255, 255, .04); }
.result-card.highlighted { border-color: #e8b85b; box-shadow: 0 0 0 1px rgba(232, 184, 91, .5); }
.result-head { display: flex; justify-content: space-between; gap: 12px; align-items: flex-start; }
.result-head strong { display: block; color: #fff1c9; }
.result-head span { display: block; margin-top: 4px; color: #bda883; font-size: 12px; }
.kp-line { margin: 6px 0 0; color: #cdb58e; font-size: 12px; }
.pending-time { color: #bda883; font-size: 11px; }
.score-box { display: grid; justify-items: end; gap: 3px; }
.score-box b { color: #ffda85; font-size: 20px; }
.score-box small { color: #cdb58e; font-size: 11px; }
.feedback-text { margin: 0; color: #f5dfb8; line-height: 1.7; }
.meta-text { margin: 8px 0 0; color: #bda883; font-size: 12px; }
.pending-panel a { color: inherit; text-underline-offset: 3px; }
.pending-panel li { flex-wrap: wrap; }
.pending-panel, .kp-panel { margin-top: 16px; }
h3 { margin: 0 0 8px; color: #fff5d6; font-size: 16px; font-weight: 600; }
.pending-panel ul, .kp-panel ul { list-style: none; display: grid; gap: 7px; margin: 0; padding: 0; }
.pending-panel li, .kp-panel li { display: flex; align-items: center; gap: 8px; padding: 8px 10px; border-radius: 6px; background: rgba(232, 184, 91, .07); color: #f5dfb8; font-size: 13px; }
.kp-panel li { flex-wrap: wrap; }
.kp-panel b { color: #ffda85; }
.kp-panel small { color: #bda883; }
:deep(.el-collapse) { border: none; margin-top: 8px; }
:deep(.el-collapse-item__header), :deep(.el-collapse-item__wrap) { background: transparent; color: #f5dfb8; border-color: rgba(232, 184, 91, .16); }
:deep(.el-collapse-item__content) { padding-bottom: 6px; }
@media (max-width: 760px) { .result-head { flex-direction: column; } .score-box { justify-items: start; } }
</style>

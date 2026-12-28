<template>
  <section class="guide-grades" data-testid="guide-grades" v-loading="loading">
    <header class="grades-header">
      <div>
        <p class="kicker">GRADES & FEEDBACK</p>
        <h2>成绩与反馈</h2>
        <p class="subtitle">只展示本人已发布的有效成绩；待批改、退回单列，不把待批改当作 0 分。</p>
      </div>
      <el-button size="small" @click="load" :loading="loading">刷新成绩</el-button>
    </header>

    <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false" />
    <template v-else-if="summary">
      <div class="source-row">
        <el-tag v-for="item in sourceStatus" :key="item.source" size="small" :type="item.status === 'ok' ? 'success' : 'warning'" effect="plain">
          {{ item.label }} · {{ item.statusText }}{{ item.updatedAtLabel ? `（${item.updatedAtLabel}）` : '' }}
        </el-tag>
      </div>
      <p v-for="item in sourceStatus.filter(s => s.message)" :key="`msg-${item.source}`" class="source-message">{{ item.message }}</p>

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
              <span>任务 {{ item.taskNo }} · 第 {{ item.attemptNo ?? '—' }} 次提交 · 修订 {{ item.revision ?? '—' }}</span>
            </div>
            <div class="score-box">
              <b>{{ item.scoreText }}</b>
              <small v-if="item.pct !== null">{{ item.pct }}%</small>
              <small v-else>满分缺失，不计算百分比</small>
            </div>
          </div>
          <p v-if="item.kpIds && item.kpIds.length" class="kp-line">关联知识点：{{ formatKpIds(item.kpIds) }}</p>
          <ElCollapse v-model="openNames">
            <ElCollapseItem :title="`查看反馈：${item.feedbackText}`" :name="`fb-${item.taskNo}`">
              <p class="feedback-text">{{ item.feedbackText }}</p>
              <p class="meta-text">评分时间：{{ item.gradedAt || '时间未知' }} · 来源：{{ item.timeBasis === 'external_formal' ? '外组正式成绩' : '本仓兼容时间近似' }}</p>
            </ElCollapseItem>
          </ElCollapse>
        </article>
      </section>
      <el-empty v-else :image-size="64" description="暂无已发布成绩" />

      <section v-if="summary.pending.length" class="pending-panel">
        <h3>待批改 / 退回</h3>
        <ul>
          <li v-for="item in summary.pending" :key="`${item.taskNo}-${item.submissionId}`">
            <span>任务 {{ item.taskNo }}</span>
            <el-tag size="small" type="info">{{ pendingLabel(item.status) }}</el-tag>
            <small v-if="item.submittedAt" class="pending-time">{{ formatTime(item.submittedAt) }}</small>
          </li>
        </ul>
      </section>

      <section v-if="summary.kpScores.length" class="kp-panel">
        <h3>知识点得分摘要</h3>
        <ul>
          <li v-for="kp in summary.kpScores" :key="kp.kpId">
            <span>{{ kp.name || `知识点 ${kp.kpId}` }}</span>
            <b>{{ kp.scorePct === null || kp.scorePct === undefined ? '暂未评估' : `${kp.scorePct}%` }}</b>
            <small>
              {{ kp.sampleCount ? `样本 ${kp.sampleCount}` : '样本数未知' }}
              · {{ kp.basis === 'single_kp_task_approx' ? '仅单知识点任务近似' : kp.basis === 'external' ? '外组正式知识点分数' : '本仓作答证据' }}
            </small>
          </li>
        </ul>
      </section>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElCollapse, ElCollapseItem } from 'element-plus'
import { getGuideGrades } from '../api'
import { formatSourceStatus, gradesSummary } from '../model'

const props = defineProps({
  studentNo: { type: [String, Number], default: '' },
  courseCode: { type: [String, Number], default: '' },
  taskNo: { type: [String, Number], default: '' }
})
const emit = defineEmits(['loaded', 'error'])

const loading = ref(false)
const error = ref('')
const response = ref(null)
const openNames = ref([])
let requestId = 0

const summary = computed(() => response.value ? gradesSummary(response.value) : null)
const sourceStatus = computed(() => formatSourceStatus(response.value?.sourceStatus || []))
const pendingLabel = status => ({
  submitted: '待批改',
  returned: '已退回',
  pending: '待发布',
  pending_publish: '待发布'
}[status] || status || '待处理')
const formatKpIds = ids => (Array.isArray(ids) ? ids.map(id => String(id)).join('、') : '')
const formatTime = value => {
  if (value === null || value === undefined || value === '') return ''
  if (typeof value !== 'string') return String(value)
  const text = value.replace('T', ' ')
  return text.length > 16 ? text.slice(0, 16) : text
}

const load = async () => {
  if (!props.studentNo || !props.courseCode) {
    error.value = '缺少学习上下文'
    return
  }
  const token = ++requestId
  loading.value = true
  error.value = ''
  try {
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
watch(
  () => [props.taskNo, summary.value],
  () => {
    if (!props.taskNo || !summary.value?.results) return
    const matched = summary.value.results.some(item => String(item.taskNo) === String(props.taskNo))
    if (matched) openNames.value = [`fb-${props.taskNo}`]
  },
  { immediate: true }
)
onMounted(load)
</script>

<style scoped>
.guide-grades { padding: 20px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 10px; background: linear-gradient(145deg, rgba(55, 29, 21, .92), rgba(9, 11, 15, .94)); box-shadow: 0 16px 38px rgba(0, 0, 0, .32), inset 0 1px 0 rgba(255, 218, 133, .08); }
.grades-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.grades-header :deep(.el-button) { border-color: rgba(232, 184, 91, .45); background: rgba(232, 184, 91, .1); color: #f5dfb8; }
.grades-header :deep(.el-button:hover) { border-color: #e8b85b; background: rgba(232, 184, 91, .2); color: #fff5d6; }
.kicker { margin: 0 0 5px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h2 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 24px; }
.subtitle { margin: 8px 0 0; color: #cdb58e; font-size: 12px; line-height: 1.6; }
.source-row { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 14px; }
.source-row :deep(.el-tag) { border-color: rgba(232, 184, 91, .4); background: rgba(232, 184, 91, .1); color: #f5dfb8; }
.source-row :deep(.el-tag.el-tag--success) { color: #c9e9c9; }
.source-message { margin: 6px 0 0; color: #d6c19d; font-size: 12px; }
.result-list { display: grid; gap: 0; margin-top: 14px; }
.result-card { padding: 14px 0; border: 0; border-bottom: 1px solid rgba(232, 184, 91, .14); border-radius: 0; background: transparent; }
.result-card:last-child { border-bottom: 0; }
.result-card.highlighted { margin: 4px 0; padding: 12px 14px; border: 1px solid rgba(232, 184, 91, .45); border-radius: 8px; background: rgba(232, 184, 91, .08); box-shadow: 0 0 0 1px rgba(232, 184, 91, .18); }
.result-head { display: flex; justify-content: space-between; gap: 12px; align-items: flex-start; }
.result-head strong { display: block; color: #fff1c9; }
.result-head span { display: block; margin-top: 4px; color: #bda883; font-size: 12px; }
.kp-line { margin: 6px 0 0; color: #cdb58e; font-size: 12px; }
.score-box { display: grid; justify-items: end; gap: 3px; }
.score-box b { color: #ffda85; font-size: 20px; }
.score-box small { color: #cdb58e; font-size: 11px; }
.feedback-text { margin: 0; color: #f5dfb8; line-height: 1.7; }
.meta-text { margin: 8px 0 0; color: #bda883; font-size: 12px; }
.pending-panel, .kp-panel { margin-top: 16px; }
h3 { margin: 0 0 8px; color: #fff5d6; font-size: 16px; font-weight: 600; }
.pending-panel ul, .kp-panel ul { list-style: none; display: grid; gap: 0; margin: 0; padding: 0; }
.pending-panel li, .kp-panel li { display: flex; align-items: center; gap: 8px; padding: 8px 0; border-bottom: 1px solid rgba(232, 184, 91, .12); border-radius: 0; background: transparent; color: #f5dfb8; font-size: 13px; }
.pending-panel li:last-child, .kp-panel li:last-child { border-bottom: 0; }
.pending-time { color: #bda883; font-size: 11px; }
.pending-panel :deep(.el-tag) { border-color: rgba(232, 184, 91, .4); background: rgba(232, 184, 91, .1); color: #e8d4ad; }
.kp-panel li { flex-wrap: wrap; }
.kp-panel b { color: #ffda85; }
.kp-panel small { color: #bda883; }
:deep(.el-collapse) { border: none; margin-top: 8px; }
:deep(.el-collapse-item__header), :deep(.el-collapse-item__wrap) { background: transparent; color: #f5dfb8; border-color: rgba(232, 184, 91, .16); }
:deep(.el-collapse-item__content) { padding-bottom: 6px; }
@media (max-width: 760px) { .result-head { flex-direction: column; } .score-box { justify-items: start; } }
</style>

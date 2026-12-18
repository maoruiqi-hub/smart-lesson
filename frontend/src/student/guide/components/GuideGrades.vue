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
          <el-collapse>
            <el-collapse-item :title="`查看反馈：${item.feedbackText}`" :name="`fb-${item.taskNo}`">
              <p class="feedback-text">{{ item.feedbackText }}</p>
              <p class="meta-text">评分时间：{{ item.gradedAt || '时间未知' }} · 来源：{{ item.timeBasis === 'external_formal' ? '外组正式成绩' : '本仓兼容时间近似' }}</p>
            </el-collapse-item>
          </el-collapse>
        </article>
      </section>
      <el-empty v-else :image-size="64" description="暂无已发布成绩" />

      <section v-if="summary.pending.length" class="pending-panel">
        <h3>待批改 / 退回</h3>
        <ul>
          <li v-for="item in summary.pending" :key="`${item.taskNo}-${item.submissionId}`">
            <span>任务 {{ item.taskNo }}</span>
            <el-tag size="small" type="info">{{ pendingLabel(item.status) }}</el-tag>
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
onMounted(load)
</script>

<style scoped>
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
.score-box { display: grid; justify-items: end; gap: 3px; }
.score-box b { color: #ffda85; font-size: 20px; }
.score-box small { color: #cdb58e; font-size: 11px; }
.feedback-text { margin: 0; color: #f5dfb8; line-height: 1.7; }
.meta-text { margin: 8px 0 0; color: #bda883; font-size: 12px; }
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

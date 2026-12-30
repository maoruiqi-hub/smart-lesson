<template>
  <section class="score-trend" data-testid="score-trend">
    <header>
      <div>
        <h3>成绩趋势</h3>
      </div>
      <span class="caption">{{ series.points.length ? '点一次成绩，查看评语' : '近七次测验与作业' }}</span>
    </header>
    <div v-if="series.points.length" class="trend-body">
      <div v-show="series.hasLine" ref="chartRef" class="trend-chart" aria-label="成绩趋势折线图"></div>
      <div
        v-if="!series.hasLine && series.points.length === 1"
        class="single-point"
        role="button"
        tabindex="0"
        @click="selectPoint(series.points[0])"
        @keydown.enter.prevent="selectPoint(series.points[0])"
        @keydown.space.prevent="selectPoint(series.points[0])"
      >
        <strong>{{ series.points[0].taskName }}</strong>
        <span>{{ series.points[0].scorePct === null ? '缺少满分，不计算百分比' : `${series.points[0].scorePct}%` }}</span>
        <small>再有一次成绩就能看到变化了。</small>
      </div>
      <ul class="trend-points">
        <li
          v-for="point in series.points"
          :key="point.key"
          class="point-chip"
          role="button"
          tabindex="0"
          @click="selectPoint(point)"
          @keydown.enter.prevent="selectPoint(point)"
          @keydown.space.prevent="selectPoint(point)"
        >
          <button class="point-name" type="button" :disabled="!point.taskNo" @click.stop="selectPoint(point)">{{ point.taskName }} ›</button>
          <b :class="{ pending: point.scorePct === null }">
            {{ point.scorePct === null ? '无百分比' : `${point.scorePct}%` }}
          </b>
          <small>{{ point.score ?? '—' }}<template v-if="point.maxScore !== null">/{{ point.maxScore }}</template> · {{ point.gradedAt ? point.gradedAt.slice(0, 10) : '时间未知' }}</small>
        </li>
      </ul>
      <section v-if="recentLoss" class="recent-loss" data-testid="recent-loss">
        <div class="loss-copy">
          <span class="loss-label">最近一次失分点</span>
          <strong>{{ recentLoss.taskName }}</strong>
          <small>
            {{ recentLoss.gradedAt ? recentLoss.gradedAt.slice(0, 16).replace('T', ' ') : '时间未知' }}
            <template v-if="recentLoss.kpIds.length"> · 关联知识点 {{ recentLoss.kpIds.join('、') }}</template>
          </small>
        </div>
        <div class="loss-score">
          <b>{{ recentLoss.score ?? '—' }}<template v-if="recentLoss.maxScore !== null">/{{ recentLoss.maxScore }}</template></b>
          <em>得分率 {{ recentLoss.scorePct }}%</em>
        </div>
      </section>
      <ElCollapse v-if="feedbackPoints.length" class="feedback-collapse">
        <ElCollapseItem title="展开成绩反馈" name="feedback">
          <article v-for="point in feedbackPoints" :key="`fb-${point.key}`" class="feedback-item">
            <strong>{{ point.taskName }}</strong>
            <p>{{ point.feedback }}</p>
          </article>
        </ElCollapseItem>
      </ElCollapse>
    </div>
    <el-empty v-else :image-size="64" description="暂无已发布成绩" />
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElCollapse, ElCollapseItem } from 'element-plus'
import { echarts } from '../../../utils/echarts'
import { buildTrendSeries, buildRecentLossPoint } from '../model'

const props = defineProps({
  trend: { type: Array, default: () => [] }
})

const chartRef = ref(null)
let chart = null
let resizeObserver = null
const series = computed(() => buildTrendSeries(props.trend))
const recentLoss = computed(() => buildRecentLossPoint(props.trend))
const feedbackPoints = computed(() => series.value.points.filter(p => p.feedback))
const emit = defineEmits(['select'])

const selectPoint = point => {
  if (point?.taskNo) emit('select', String(point.taskNo))
}

const renderChart = async () => {
  await nextTick()
  if (!chartRef.value) return
  if (!series.value.hasLine) {
    destroyChart()
    return
  }
  if (!chart) {
    chart = echarts.init(chartRef.value)
    chart.on?.('click', e => {
      const point = series.value.points[e.dataIndex]
      if (e.componentType === 'series' && point?.taskNo) selectPoint(point)
    })
  }
  const points = series.value.points
  chart.setOption({
    color: ['#e8b85b'],
    grid: { left: 36, right: 18, top: 20, bottom: 30 },
    tooltip: {
      trigger: 'axis',
      renderMode: 'richText',
      formatter: params => {
        const item = params?.[0]
        if (!item) return ''
        const point = points[item.dataIndex]
        return `${point?.taskName || ''}\n${item.value === null || item.value === undefined ? '无百分比' : `${item.value}%`}`
      }
    },
    xAxis: {
      type: 'category',
      data: points.map(p => p.taskName),
      axisLabel: { color: '#d6c19d', fontSize: 11, interval: 0, hideOverlap: true },
      axisLine: { lineStyle: { color: 'rgba(232,184,91,.35)' } }
    },
    yAxis: {
      type: 'value',
      min: 0,
      max: 100,
      axisLabel: { color: '#cdb58e', formatter: '{value}%' },
      splitLine: { lineStyle: { color: 'rgba(232,184,91,.12)' } }
    },
    series: [{
      type: 'line',
      name: '得分率',
      data: points.map(p => p.scorePct),
      connectNulls: false,
      smooth: false,
      symbol: 'circle',
      symbolSize: 12,
      lineStyle: { width: 3, color: '#e8b85b' },
      itemStyle: { color: '#ffda85', borderColor: '#3a2116', borderWidth: 2 }
    }]
  }, true)
}

const destroyChart = () => {
  if (chart) {
    chart.dispose()
    chart = null
  }
}

const resizeChart = () => {
  if (chart) chart.resize()
}

const observe = () => {
  if (typeof ResizeObserver !== 'undefined' && chartRef.value && !resizeObserver) {
    resizeObserver = new ResizeObserver(resizeChart)
    resizeObserver.observe(chartRef.value)
  }
}

watch(series, async () => {
  await renderChart()
  observe()
}, { deep: true })

onMounted(async () => {
  await renderChart()
  observe()
  window.addEventListener('resize', resizeChart)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeChart)
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }
  destroyChart()
})
</script>

<style scoped>
.score-trend { padding: 16px 18px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 9px; background: linear-gradient(145deg, rgba(55, 29, 21, .86), rgba(9, 11, 15, .88)); }
.score-trend header { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.kicker { margin: 0 0 5px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h3 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 21px; }
.caption { color: #cdb58e; font-size: 12px; }
.trend-chart { width: 100%; height: 230px; margin-top: 8px; }
.single-point { margin: 14px 0; padding: 14px; border-radius: 8px; background: rgba(232, 184, 91, .1); display: grid; gap: 4px; color: #f5dfb8; cursor: pointer; transition: background .15s ease, box-shadow .15s ease; }
.single-point:hover { background: rgba(232, 184, 91, .16); }
.single-point:focus-visible { outline: 2px solid #dfa54f; outline-offset: 2px; background: rgba(232, 184, 91, .16); }
.single-point strong { color: #ffda85; }
.single-point small { color: #cdb58e; }
.trend-points { list-style: none; display: flex; flex-wrap: wrap; gap: 8px; margin: 10px 0 0; padding: 0; }
.point-name {font:inherit;color:#f4ddb3;background:none;border:none;padding:0;cursor:pointer;overflow-wrap:anywhere}
.point-name:hover {text-decoration:underline}
.trend-points li { min-width:0;flex-wrap:wrap;display: flex; align-items: center; gap: 7px; padding: 6px 9px; border: 1px solid rgba(232, 184, 91, .18); border-radius: 999px; background: rgba(255, 255, 255, .04); color: #f5dfb8; font-size: 12px; }
.trend-points li.point-chip { cursor: pointer; transition: background .15s ease, border-color .15s ease; }
.trend-points li.point-chip:hover { border-color: rgba(232, 184, 91, .55); background: rgba(232, 184, 91, .14); }
.trend-points li.point-chip:focus-visible { outline: 2px solid #dfa54f; outline-offset: 2px; border-color: rgba(232, 184, 91, .7); }
.trend-points b { color: #ffda85; }
.trend-points b.pending { color: #cdb58e; font-weight: 500; }
.trend-points small { color: #bda883; }
.recent-loss { display: flex; align-items: center; justify-content: space-between; gap: 14px; margin-top: 12px; padding: 11px 14px; border-left: 3px solid #dfa54f; border-radius: 0 8px 8px 0; background: linear-gradient(110deg, rgba(223, 165, 79, .18), rgba(232, 184, 91, .05) 62%, rgba(9, 11, 15, .2)); }
.loss-copy { display: grid; gap: 3px; min-width: 0; }
.loss-label { color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .1em; }
.loss-copy strong { overflow: hidden; color: #fff1c9; font-size: 14px; text-overflow: ellipsis; white-space: nowrap; }
.loss-copy small { color: #bda883; font-size: 12px; }
.loss-score { display: grid; justify-items: end; gap: 2px; flex: none; text-align: right; }
.loss-score b { color: #ffda85; font-family: Georgia, serif; font-size: 20px; }
.loss-score em { color: #bda883; font-size: 12px; font-style: normal; }
.feedback-collapse { margin-top: 12px; }
.feedback-item { padding: 8px 0; color: #f5dfb8; }
.feedback-item p { margin: 4px 0 0; color: #d6c19d; line-height: 1.6; }
:deep(.el-collapse) { border: none; background: transparent; }
:deep(.el-collapse-item__header), :deep(.el-collapse-item__wrap) { background: transparent; color: #f5dfb8; border-color: rgba(232, 184, 91, .2); }
@media (max-width: 760px) { .recent-loss { flex-direction: column; align-items: flex-start; } .loss-score { justify-items: start; text-align: left; } }
</style>

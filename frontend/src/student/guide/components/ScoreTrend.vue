<template>
  <section class="score-trend" data-testid="score-trend">
    <header>
      <div>
        <p class="kicker">SCORE TREND</p>
        <h3>成绩趋势</h3>
      </div>
      <span class="caption">最近 7 条已发布有效成绩</span>
    </header>
    <div v-if="series.points.length" class="trend-body">
      <div v-show="series.hasLine" ref="chartRef" class="trend-chart" aria-label="成绩趋势折线图"></div>
      <div v-if="!series.hasLine" class="single-point">
        <strong>{{ series.points[0].taskName }}</strong>
        <span>{{ series.points[0].scorePct === null ? '缺少满分，不计算百分比' : `${series.points[0].scorePct}%` }}</span>
        <small>只有 1 条有效成绩，不生成虚假折线</small>
      </div>
      <ul class="trend-points">
        <li v-for="point in series.points" :key="point.key">
          <span class="point-name">{{ point.taskName }}</span>
          <b :class="{ pending: point.scorePct === null }">
            {{ point.scorePct === null ? '无百分比' : `${point.scorePct}%` }}
          </b>
          <small>{{ point.score ?? '—' }}<template v-if="point.maxScore !== null">/{{ point.maxScore }}</template> · {{ point.gradedAt ? point.gradedAt.slice(0, 10) : '时间未知' }}</small>
        </li>
      </ul>
      <el-collapse v-if="feedbackPoints.length" class="feedback-collapse">
        <el-collapse-item title="展开成绩反馈" name="feedback">
          <article v-for="point in feedbackPoints" :key="`fb-${point.key}`" class="feedback-item">
            <strong>{{ point.taskName }}</strong>
            <p>{{ point.feedback }}</p>
          </article>
        </el-collapse-item>
      </el-collapse>
    </div>
    <el-empty v-else :image-size="64" description="暂无已发布成绩，待批改成绩不会显示为 0 分" />
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { echarts } from '../../../utils/echarts'
import { buildTrendSeries } from '../model'

const props = defineProps({
  trend: { type: Array, default: () => [] }
})

const chartRef = ref(null)
let chart = null
let resizeObserver = null
const series = computed(() => buildTrendSeries(props.trend))
const feedbackPoints = computed(() => series.value.points.filter(p => p.feedback))

const renderChart = async () => {
  await nextTick()
  if (!chartRef.value) return
  if (!series.value.hasLine) {
    destroyChart()
    return
  }
  if (!chart) chart = echarts.init(chartRef.value)
  const points = series.value.points
  chart.setOption({
    color: ['#e8b85b'],
    grid: { left: 36, right: 18, top: 20, bottom: 30 },
    tooltip: {
      trigger: 'axis',
      formatter: params => {
        const item = params?.[0]
        if (!item) return ''
        const point = points[item.dataIndex]
        return `${point?.taskName || ''}<br/>${item.value === null || item.value === undefined ? '无百分比' : `${item.value}%`}`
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
      symbolSize: 8,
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
.single-point { margin: 14px 0; padding: 14px; border-radius: 8px; background: rgba(232, 184, 91, .1); display: grid; gap: 4px; color: #f5dfb8; }
.single-point strong { color: #ffda85; }
.single-point small { color: #cdb58e; }
.trend-points { list-style: none; display: flex; flex-wrap: wrap; gap: 8px; margin: 10px 0 0; padding: 0; }
.trend-points li { display: flex; align-items: center; gap: 7px; padding: 6px 9px; border: 1px solid rgba(232, 184, 91, .18); border-radius: 999px; background: rgba(255, 255, 255, .04); color: #f5dfb8; font-size: 12px; }
.trend-points b { color: #ffda85; }
.trend-points b.pending { color: #cdb58e; font-weight: 500; }
.trend-points small { color: #bda883; }
.feedback-collapse { margin-top: 12px; }
.feedback-item { padding: 8px 0; color: #f5dfb8; }
.feedback-item p { margin: 4px 0 0; color: #d6c19d; line-height: 1.6; }
:deep(.el-collapse) { border: none; background: transparent; }
:deep(.el-collapse-item__header), :deep(.el-collapse-item__wrap) { background: transparent; color: #f5dfb8; border-color: rgba(232, 184, 91, .2); }
</style>

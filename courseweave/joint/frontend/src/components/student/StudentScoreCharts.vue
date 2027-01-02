<script setup lang="ts">
import { computed, ref } from 'vue'
import type { EChartsOption } from 'echarts'
import { ArrowRight } from '@element-plus/icons-vue'
import type { Book, BookStudent } from '../../api/gradebook'
import { gradeText, scoreSeries } from '../../utils/studentScores'
import { taskTitle } from '../../utils/taskTitle'
import { useContentWidth } from '../../composables/useContentWidth'
import ChartFrame from '../ChartFrame.vue'

const props = defineProps<{ student: BookStudent; trend: Book['trend'] }>()
const emit = defineEmits<{ open: [taskId: number] }>()
const scores = computed(() => scoreSeries(props.student.records ?? [], props.trend))
const counted = computed(() => scores.value.filter(r => r.counted))
const scope = ref(counted.value.length > 1 ? '计入总评' : '全部成绩')
const rows = computed(() => scope.value === '计入总评' ? counted.value : scores.value)
const hasAverage = computed(() => rows.value.some(r => r.average != null))
const trendSummary = computed(() => rows.value.map(r =>
  taskTitle(r.title) + '，我的成绩 ' + r.score + (r.average == null ? '' : '，班级均分 ' + r.average)
).join('。'))
const details = ref(false)
const colors = ['#315fda', '#53aaf1', '#203e85', '#8875cf', '#dd718f', '#578aa9']
const partColor = (i: number) => colors[i % colors.length]!
const parts = computed(() => props.student.components ?? [])
const title = (s: string) => taskTitle(s).match(/.{1,16}/gu)?.join('\n') || ''
const chartWidth = useContentWidth('plot')
const visibleCount = computed(() => Math.max(2, Math.min(10, Math.floor(((chartWidth.value || 650) - 44) / 74))))

function axisLabel(value: string) {
  const name = value.replace(/（([^（）]+)）$/, ' $1')
  if (name.length <= 5) return name
  const cut = name.indexOf(' ')
  if (cut > 0 && cut <= 6 && name.length - cut <= 6) return name.replace(' ', '\n')
  if (name.length <= 10 && cut < 0) {
    const half = Math.ceil(name.length / 2)
    return name.slice(0, half) + '\n' + name.slice(half)
  }
  return name.slice(0, cut === 6 ? 6 : 5) + '\n…' + name.slice(-4).trim()
}

const weightChart = computed<EChartsOption>(() => ({
  tooltip: {
    trigger: 'item', renderMode: 'richText', confine: true,
    formatter: p => {
      const part = parts.value[(Array.isArray(p) ? p[0] : p)!.dataIndex]
      return part ? title(part.label) + '  ' + part.value + '%' : ''
    },
  },
  series: [{
    type: 'pie', radius: ['65%', '90%'], label: { show: false }, cursor: 'default',
    stillShowZeroSum: false, itemStyle: { borderWidth: 3, borderColor: '#fff', borderRadius: 5 },
    data: parts.value.map((p, i) => ({ name: p.label, value: p.value, itemStyle: { color: partColor(i) } })),
  }],
}))

const trendChart = computed<EChartsOption>(() => {
  const series = rows.value
  const zoom = series.length > visibleCount.value
  return {
    tooltip: {
      trigger: 'axis', renderMode: 'html', transitionDuration: 0, hideDelay: 0,
      // Keep the hover band under both series and the readout above the plotting area.
      axisPointer: { type: 'shadow', z: 0, shadowStyle: { color: 'rgba(49, 95, 218, 0.06)' } },
      position: (_point, _params, _el, _rect, { viewSize, contentSize }) =>
        [Math.max(0, viewSize[0] - contentSize[0]), -contentSize[1]],
      padding: [6, 10], borderColor: '#dce6fa', textStyle: { color: '#32476c', fontSize: 13 },
      extraCssText: 'max-width:100%; box-sizing:border-box; white-space:pre-wrap; overflow-wrap:anywhere;',
      formatter: params => {
        const point = Array.isArray(params) ? params[0] : params
        const row = point && series[point.dataIndex]
        if (!row) return ''
        const tip = document.createElement('div')
        const date = row.date?.slice(0, 16).replace('T', ' ')
        const heading = [taskTitle(row.title), date].filter(Boolean).join(' · ')
        const average = row.average == null ? '' : '    班级均分 ' + row.average
        tip.textContent = heading + '\n我的成绩 ' + row.score + average
        return tip
      },
    },
    grid: { left: 36, right: 8, top: 30, bottom: zoom ? 74 : 48 },
    xAxis: {
      type: 'category', data: series.map(r => taskTitle(r.title)), axisTick: { show: false },
      axisLabel: { color: '#53617a', fontSize: 14, margin: 9, interval: 0, hideOverlap: true, lineHeight: 18,
        formatter: axisLabel },
      axisLine: { lineStyle: { color: '#dfe5f0' } },
    },
    yAxis: { type: 'value', min: 0, max: 100, interval: 25,
      axisLabel: { color: '#63718a', fontSize: 14 }, splitLine: { lineStyle: { type: 'dashed', color: '#e3e9f3' } } },
    dataZoom: zoom ? [{ type: 'slider', height: 16, bottom: 1, startValue: series.length - visibleCount.value,
      endValue: series.length - 1, showDetail: false, brushSelect: false, zoomLock: true }] : [],
    series: [
      { name: '我的成绩', type: 'line', symbol: 'circle', symbolSize: 10, showAllSymbol: true,
        lineStyle: { color: colors[0], width: 3 }, itemStyle: { color: colors[0], borderColor: '#fff', borderWidth: 2 },
        label: { show: true, position: 'top', distance: 6, fontSize: 14, fontWeight: 600, color: '#23489e',
          textBorderWidth: 4, textBorderColor: '#fff' },
        labelLayout: { hideOverlap: true }, data: series.map(r => r.score) },
      { name: '班级均分', type: 'bar', barMaxWidth: 38, barWidth: '44%',
        itemStyle: { color: '#a9cfff', borderRadius: [5, 5, 0, 0] },
        data: series.map(r => r.average) },
    ],
  }
})
function pick(index: number) {
  const row = rows.value[index]
  if (row) emit('open', row.id)
}
</script>

<template>
  <div class="summary">
    <el-statistic title="阶段成绩" :value="student.stageScore ?? undefined" :formatter="() => gradeText(student.stageScore)" />
    <el-statistic title="最终成绩" :value="student.finalScore ?? undefined" :formatter="() => student.finalScore ?? '待核算'" />
    <el-statistic title="已发布成绩" :value="student.publishedCount" suffix="项" />
    <el-statistic title="计入总评" :value="counted.length" suffix="项" />
  </div>
  <div class="plots">
    <section ref="plot" class="trend">
      <header>
        <h2>成绩趋势</h2>
        <el-segmented v-if="counted.length && counted.length < scores.length" v-model="scope"
          :options="['计入总评', '全部成绩']" aria-label="趋势范围" />
      </header>
      <template v-if="rows.length">
        <div class="legend"><span>我的成绩（百分制）</span><span v-if="hasAverage">班级均分</span></div>
        <ChartFrame class="trend-chart" :options="trendChart" role="img" :aria-label="trendSummary" @pick="pick" />
      </template>
      <el-empty v-else :image-size="82" description="暂无已发布的成绩" />
    </section>
    <section class="weights">
      <header><h2>成绩组成</h2>
        <el-button v-if="parts.length" type="primary" link @click="details = true">查看明细<el-icon><ArrowRight /></el-icon></el-button>
      </header>
      <div v-if="parts.length" class="composition">
        <div class="donut">
          <ChartFrame :options="weightChart" class="ring" aria-hidden="true" />
          <div class="center"><strong>{{ student.completedWeight }}%</strong>已计权重</div>
        </div>
        <div class="breakdown">
          <div class="columns"><span>类别</span><span>权重</span><span>百分制</span></div>
          <div v-for="(part,i) in parts" :key="part.label" class="columns">
            <span><i :style="{ background: partColor(i) }" />{{ part.label }}</span>
            <span>{{ part.value }}%</span><strong>{{ gradeText(part.percent) }}</strong>
          </div>
        </div>
      </div>
      <el-empty v-else :image-size="82" description="暂无成绩组成" />
    </section>
  </div>
  <el-dialog v-model="details" width="min(700px, 94vw)" title="成绩组成明细" destroy-on-close>
    <el-table :data="parts" max-height="58vh" row-key="label">
      <el-table-column label="类别" prop="label" min-width="96" fixed />
      <el-table-column label="权重" align="right" width="80"><template #default="{ row }">{{ row.value }}%</template></el-table-column>
      <el-table-column label="已计 / 总项" align="right" width="106"><template #default="{ row }">{{ row.completed }} / {{ row.taskCount ?? '—' }}</template></el-table-column>
      <el-table-column label="累计得分 / 满分" align="right" min-width="148"><template #default="{ row }">{{ gradeText(row.score) }} / {{ row.totalScore }}</template></el-table-column>
      <el-table-column label="百分制" align="right" width="90"><template #default="{ row }">{{ gradeText(row.percent) }}</template></el-table-column>
      <el-table-column label="贡献分" align="right" width="90"><template #default="{ row }">{{ gradeText(row.contribution) }}</template></el-table-column>
    </el-table>
  </el-dialog>
</template>
<style scoped>
.summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  padding: 2px 0 18px;
  margin-bottom: 20px;
  border-bottom: 1px solid #e8edf4;
}
.summary .el-statistic {
  --el-statistic-title-font-size: 15px;
  --el-statistic-title-color: #52617a;
  --el-statistic-content-font-size: 26px;
  --el-statistic-content-font-weight: 650;
  --el-statistic-content-color: #1f2e46;
}
.summary .el-statistic:first-child { --el-statistic-content-color: #315fda }
.summary .el-statistic + .el-statistic { padding-left: clamp(20px, 4vw, 76px); border-left: 1px solid #e8edf4 }
.summary :deep(.el-statistic__suffix) { font-weight: 400; font-size: 15px; margin-left: 6px }
.summary :deep(.el-statistic__content) { line-height: 1.3 }
.plots { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(364px, 1fr); gap: 24px }
h2 { margin: 0; font-size: 17px }
header, .legend, .legend span { display: flex; align-items: center }
header { min-height: 32px; justify-content: space-between; gap: 10px; flex-wrap: wrap }
header .el-icon { margin-left: 4px }
.legend { gap: 18px; color: #52617a; margin: 12px 0 0; flex-wrap: wrap }
.legend span::before { display: inline-block; content: ''; width: 20px; height: 3px; margin-right: 7px; border-radius: 3px; background: #315fda }
.legend span + span::before { width: 12px; height: 12px; background: #a9cfff }
.trend { min-width: 0 }
.trend-chart { height: 226px }
.weights { border-left: 1px solid #e8edf4; padding-left: 24px; display: flex; flex-direction: column; min-width: 0; container-type: inline-size }
.composition { display: grid; grid-template-columns: minmax(132px, 0.93fr) minmax(185px, 1.07fr); gap: 16px; align-items: center; flex: 1 }
.donut { position: relative; width: 100%; max-width: 236px; justify-self: center }
.ring { height: auto; aspect-ratio: 1 }
.center { position: absolute; inset: 0; display: grid; place-content: center; text-align: center; color: #52617a; pointer-events: none }
.center strong { font-size: clamp(18px, 5.5cqw, 25px); line-height: 1.35; color: #1f2e46 }
.breakdown { max-height: 236px; overflow: auto }
.columns { display: grid; grid-template-columns: 1fr 56px 60px; gap: 4px; text-align: right; padding: 10px 0; font-size: 15px; align-items: center }
.columns:first-child { color: #52617a; font-size: 14px }
.columns + .columns { border-top: 1px solid #edf0f5 }
.columns span:first-child { text-align: left; display: flex; align-items: center; overflow-wrap: anywhere }
.columns i { width: 10px; height: 10px; flex: none; margin-right: 8px; border-radius: 3px }
@container grades (max-width: 865px) {
  .plots { grid-template-columns: minmax(0, 1fr) }
  .weights { padding: 18px 0 0; border: none; border-top: 1px solid #e8edf4 }
  .donut { max-width: 194px }
}
@container grades (max-width: 540px) {
  .summary { grid-template-columns: 1fr 1fr; row-gap: 16px; margin-bottom: 14px }
  .summary .el-statistic { --el-statistic-content-font-size: 22px }
  .summary .el-statistic:nth-child(odd) { padding: 0; border: none }
  .legend { gap: 8px; font-size: 14px }
  .trend-chart { height: 212px }
  .plots { gap: 16px }
}
@container (max-width: 338px) {
  .composition { grid-template-columns: 1fr; gap: 0 }
  .donut { max-width: 164px }
  .columns { padding: 6px 0 }
}
</style>

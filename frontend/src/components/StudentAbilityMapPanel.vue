<template>
  <section class="student-ability-map" :class="{ compact, 'theme-game': theme === 'game' }" v-loading="loading">
    <div v-if="!compact && !dims.length && abilityCards.length" class="summary-row">
      <div>
        <strong>{{ abilityCards.length }}</strong>
        <span>课程能力</span>
      </div>
      <div>
        <strong>{{ linkedKnowledgeCount }}</strong>
        <span>关联知识点</span>
      </div>
      <div>
        <strong>{{ trueCompetencies.length }}</strong>
        <span>核心能力</span>
      </div>
    </div>

    <p v-if="unavailable" class="ability-error" role="alert">暂时读不到课程能力和知识点的对应关系。<el-button @click="loadData">重新读取</el-button></p>
    <el-empty v-else-if="!abilityCards.length && !dims.length && !loading" description="暂无课程能力图谱" />

    <section v-if="dims.length || trueCompetencies.length" class="radar-comparison">
      <article v-if="dims.length" class="radar-panel">
        <div class="radar-title">
          <strong>课程能力</strong>
          <select v-if="!nodeMode && display.useChart" class="ability-pick" aria-label="选择分析能力" v-model="selectedDimensionId">
            <option v-for="row in display.rows" :key="row.abilityPointId" :value="row.abilityPointId">{{ row.name }} · {{ row.valueLabel }}</option>
          </select>
          <span v-if="nodeMode">{{display.validDims.length}} 项已评估　·　{{linkedKnowledgeCount}} 个关联知识点</span>
        </div>
        <div v-if="display.useChart" ref="radarRef" class="radar-chart" aria-label="课程能力雷达图"></div>
        <ul v-else class="bar-list" aria-label="课程能力横条列表">
          <li v-for="row in display.rows" :key="`bar-${row.abilityPointId}`">
            <div class="bar-head">
              <button type="button" class="dim-link" @click="selectDim(row)">{{ row.name }}</button>
              <b>{{ row.valueLabel }}</b>
            </div>
            <div class="bar-track">
              <i v-if="row.value !== null" :style="{ width: `${row.value}%` }"></i>
            </div>
            <small>
              覆盖 {{ row.coverageLabel || '0/0' }}
              <template v-if="nodeMode"> · 评价前 {{ row.beforeLabel }} → 评价后 {{ row.afterLabel }}</template>
            </small>
          </li>
        </ul>
        <p v-if="nodeMode && !display.useChart" class="mode-hint">有三项能力完成评估后，这里会显示雷达图。</p>
        <p>{{ radarSummary }}</p>
      </article>

      <article v-if="nodeMode && trueCompetencies.length" class="radar-panel true-radar-panel">
        <div class="radar-title">
          <strong>核心能力</strong>
          <span>体现通过课程学习形成的综合能力</span>
        </div>
        <div v-show="chartTrueCompetencies.length" ref="trueRadarRef" class="radar-chart" aria-label="核心能力雷达图"></div>
        <el-empty v-if="!chartTrueCompetencies.length" :image-size="72" description="完成相关练习后可查看核心能力" />
        <p>{{ trueCompetencySummary }}</p>
      </article>
    </section>

    <RadarAdvice v-if="!nodeMode && selectedDimension && !loading" :dimension="selectedDimension" :rows="display.rows" :course-code="courseCode" />
    <section v-if="nodeMode && dims.length" class="dimension-explorer">
      <div class="dimension-list" role="list" aria-label="课程能力维度列表">
        <button
          v-for="row in display.rows"
          :key="`dim-${row.abilityPointId}`"
          type="button"
          :aria-pressed="selectedDimensionId === row.abilityPointId"
          class="dimension-button"
          :class="{ active: selectedDimensionId === row.abilityPointId }"
          @click="selectDim(row)"
        >
          <span>
            <strong>{{ row.name }}</strong>
            <small>
              {{ row.valueLabel }}
              <template v-if="row.coverageLabel"> · 已练 {{ row.coverageLabel }}</template>
              <template v-if="nodeMode"> · {{ row.beforeLabel }} → {{ row.afterLabel }}</template>
            </small>
          </span>
          <i class="dim-dot" :class="row.state"></i>
        </button>
      </div>
      <aside v-if="selectedDimension" class="dimension-detail" aria-label="维度详情">
        <div class="detail-head">
          <div>
            <strong>{{ selectedDimension.name }}</strong>
            <span>
              {{ selectedDimension.valueLabel }}
              <template v-if="selectedDimension.coverageLabel"> · 已练 {{ selectedDimension.coverageLabel }}</template>
            </span>
          </div>
          <el-tag size="small" effect="plain">{{ dimensionSourceLabel }}</el-tag>
        </div>
        <p v-if="selectedDimension.description" class="dim-desc">{{ selectedDimension.description }}</p>
        <p v-if="nodeMode" class="dim-node">
          对应评价快照：评价前 {{ selectedDimension.beforeLabel }} → 评价后 {{ selectedDimension.afterLabel }}
          <template v-if="selectedDimension.deltaLabel">（{{ selectedDimension.deltaLabel }}）</template>
        </p>
        <h5>关联知识点</h5>
        <ul v-if="selectedDimension.knowledgePoints.length" class="kp-list">
          <li v-for="kp in selectedDimension.knowledgePoints" :key="kp.id">
            <div class="kp-copy">
              <strong>{{ kp.name }}</strong>
              <span>
                掌握度 {{ kp.masteryLabel }} · {{ kp.stateLabel }}
                <template v-if="kp.weight"> · 权重 {{ kp.weight }}</template>
              </span>
              <small>最近学习　{{ latestEvidenceText(kp) }}</small>
            </div>
            <el-button size="small" type="primary" plain @click="goPractice(kp)">去练习</el-button>
          </li>
        </ul>
        <p v-else class="dim-empty">这项能力还没有关联知识点</p>
      </aside>
    </section>

    <div v-if="abilityCards.length && !compact && (!dims.length || nodeMode)" class="ability-grid">
      <article
        v-for="ability in abilityCards"
        :key="ability.abilityPointId"
        class="ability-card"
        :class="statusClass(ability.status)"
      >
        <header>
          <div>
            <small>{{ ability.status }}</small>
            <h3>{{ ability.name }}</h3>
          </div>
          <b>{{ ability.masteryRate === null ? '未评估' : `${ability.masteryRate}%` }}</b>
        </header>
        <div v-if="ability.latestDelta && nodeMode" class="delta-line" :class="{ positive: ability.latestDelta.deltaScore >= 0, negative: ability.latestDelta.deltaScore < 0 }">
          <strong>{{ ability.latestDelta.deltaScore >= 0 ? '+' : '' }}{{ ability.latestDelta.deltaScore }}</strong>
          <span>{{ ability.latestDelta.reason || '由本次评价前后快照得出' }}</span>
        </div>
        <p v-if="ability.description">{{ ability.description }}</p>
        <div class="knowledge-chips">
          <span
            v-for="point in ability.knowledgePoints"
            :key="point.id"
            :class="chipClass(point.mastery)"
          >
            {{ point.name }}
            <b>{{ point.mastery === null ? '未评估' : `${point.mastery}%` }}</b>
          </span>
          <span v-if="!ability.knowledgePoints.length" class="empty-chip">未绑定知识点</span>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import RadarAdvice from '../student/guide/components/RadarAdvice.vue'
import { snapshot } from '../student/study/api'
import { echarts } from '../utils/echarts'
import { getTrueCompetency, getAbilityMap, getAbilityRadar, getKnowledgeGraph, getKnowledgeMastery } from '../api'
import {
  buildAbilityRadarDims,
  buildMasteryIndex,
  buildRadarDisplay
} from '../student/guide/abilityRadarModel'
import { knowledgePointLocation } from '../student/guide/destinations'
import { round1 } from '../student/guide/model'

const props = defineProps({
  studentNo: { type: [String, Number], required: true },
  courseCode: { type: [String, Number], required: true },
  runId: { type: [String, Number], default: '' },
  nodeId: { type: [String, Number], default: '' },
  compact: { type: Boolean, default: false },
  theme: { type: String, default: 'light' }
})

const isGameTheme = computed(() => props.theme === 'game')
const router = useRouter()
const route = useRoute()
const unavailable = ref(false)
const loading = ref(false)
const abilityPoints = ref([])
const mappings = ref([])
const knowledgePoints = ref([])
const masteryRows = ref([])
const abilityRadar = ref(null)
const trueCompetencies = ref([])
const radarRef = ref(null)
const trueRadarRef = ref(null)
const selectedDimensionId = ref(null)
let radarChart = null
let trueRadarChart = null
let resizeObserver = null
let requestSeq = 0

const nodeMode = computed(() => Boolean(props.runId || props.nodeId))
const masteryIndex = computed(() => buildMasteryIndex(masteryRows.value))
const latestMasteryRow = computed(() => {
  const map = new Map()
  masteryRows.value.forEach(row => {
    const id = String(row.knowledgePointId || row.knowledge_point_id || row.kpId || '')
    if (id) map.set(id, row)
  })
  return map
})

const dims = computed(() => buildAbilityRadarDims({
  abilityPoints: abilityPoints.value,
  mappings: mappings.value,
  knowledgePoints: knowledgePoints.value,
  masteryRows: masteryRows.value,
  abilityRadar: abilityRadar.value,
  nodeMode: nodeMode.value
}))
const display = computed(() => buildRadarDisplay(dims.value))

const abilityCards = computed(() => abilityPoints.value.map(ability => {
  const abilityId = String(ability.abilityPointId || ability.ability_point_id || ability.id || '')
  const dim = dims.value.find(item => String(item.abilityPointId) === abilityId)
  const linkedKnowledgePoints = dim?.knowledgePoints || []
  const masteryRate = dim?.value === undefined ? null : dim.value
  const status = masteryRate === null ? '未评估' : masteryRate >= 85 ? '已掌握' : masteryRate >= 60 ? '学习中' : '薄弱'
  const latestDelta = dim && dim.delta !== null && dim.delta !== undefined
    ? { deltaScore: dim.delta, reason: dim.reason || '由本次评价快照得出' }
    : null
  return {
    ...ability,
    abilityPointId: abilityId,
    name: ability.name || ability.title || abilityId,
    description: ability.description || '',
    knowledgePoints: linkedKnowledgePoints,
    masteryRate,
    status,
    latestDelta
  }
}))

const linkedKnowledgeCount = computed(() => new Set(
  mappings.value.map(item => String(item.knowledgePointId || item.knowledge_point_id || '')).filter(Boolean)
).size)
const chartTrueCompetencies = computed(() => trueCompetencies.value.filter(item => item.score !== null && item.score !== undefined))
const radarSummary = computed(() => display.value.useChart
  ? (nodeMode.value ? '选一项能力，看看哪些知识点还能提高。' : '点击雷达上的能力名称，查看学习建议。')
  : '完成三项能力的练习后，就能看到雷达图。')
const trueCompetencySummary = computed(() => {
  const sourceCount = trueCompetencies.value.reduce((sum, item) => {
    const matched = String(item.coverage || '').match(/^\d+/)
    return sum + Number(matched?.[0] || 0)
  }, 0)
  return sourceCount
    ? `当前 ${trueCompetencies.value.length} 项核心能力，共聚合 ${sourceCount} 个有效能力来源。`
    : `当前 ${trueCompetencies.value.length} 项核心能力，依据已发布映射矩阵计算。`
})

const selectedDimension = computed(() =>
  display.value.rows.find(row => row.abilityPointId === selectedDimensionId.value) || null)
const dimensionSourceLabel = computed(() => {
  const source = selectedDimension.value?.source
  if (source === 'backend') return '课程评分'
  if (source === 'fallback') return '按掌握度估算'
  return '未评估'
})

const statusClass = status => status === '已掌握' ? 'mastered' : status === '学习中' ? 'progressing' : status === '未评估' ? 'no-evidence' : 'weak'
const chipClass = mastery => mastery === null ? 'no-evidence-chip' : mastery >= 85 ? 'mastered-chip' : mastery >= 60 ? 'progress-chip' : 'weak-chip'

const selectDim = row => {
  selectedDimensionId.value = row.abilityPointId
}

const latestEvidenceText = kp => {
  if (kp.mastery === null) return '尚未练习'
  const row = latestMasteryRow.value.get(String(kp.id))
  const source = row?.sourceType || row?.source_type || row?.source
  const time = row?.updatedAt || row?.updated_at || row?.createdAt
  const parts = []
  const names = {tower:'登塔挑战',tower_drill:'备战',tower_review:'关卡复习',study_drill:'专项练习',assessment:'课程测评',quiz:'测验',battle_room:'登塔挑战'}
  if (names[source]) parts.push(names[source])
  if (time && !Number.isNaN(Date.parse(time))) parts.push(new Date(time).toLocaleDateString('zh-CN'))
  return parts.length ? parts.join(' · ') : `掌握度 ${kp.masteryLabel}`
}

const goPractice = kp => {
  const location = knowledgePointLocation(kp.id, {
    courseId: props.courseCode,
    runId: props.runId,
    nodeId: props.nodeId,
    from: 'ability-radar',
    abilityId: selectedDimensionId.value
  })
  if (location) router.push(location)
}

const formatRadarLabel = value => {
  const text = String(value || '')
  if (text.length <= 8) return text
  const secondLine = text.slice(8, 15)
  return `${text.slice(0, 8)}\n${secondLine}${text.length > 15 ? '…' : ''}`
}

const loadData = async () => {
  if (!props.studentNo || !props.courseCode) return
  const token = ++requestSeq
  loading.value = true
  selectedDimensionId.value = null
  unavailable.value = false
  try {
    // A configured course service owns the point IDs and ability mapping together.
    // Never mix its graph with the local cumulative score for a different set of IDs.
    const study = nodeMode.value ? null : await snapshot(props.courseCode)
    if (token !== requestSeq) return
    if (study?.unavailable?.some(key => key === 'graph' || key === 'abilities')) throw new Error('课程能力暂时无法读取')
    if (study?.source === 'curriculum-api') {
      const rows = Array.isArray(study.abilities) ? study.abilities.filter(a => a?.abilityId && Array.isArray(a.kpIds)) : []
      const known = new Set(study.nodes.map(n => n.kpId))
      abilityPoints.value = rows.map(a => ({ ...a, abilityPointId: String(a.abilityId) }))
      mappings.value = rows.flatMap(a => a.kpIds.map(String).filter(id => known.has(id))
        .map(knowledgePointId => ({ abilityPointId: String(a.abilityId), knowledgePointId })))
      knowledgePoints.value = study.nodes
      masteryRows.value = study.nodes
      abilityRadar.value = null
      trueCompetencies.value = []
    } else {
      const [abilityRes, graphRes, masteryRes, trueCompetencyRes, radarRes] = await Promise.allSettled([
        getAbilityMap(props.courseCode),
        getKnowledgeGraph(props.courseCode),
        getKnowledgeMastery(props.studentNo, props.courseCode),
        nodeMode.value ? getTrueCompetency(props.studentNo, props.courseCode) : null,
        getAbilityRadar(props.studentNo, props.courseCode, props.runId, props.nodeId)
      ])
      if (token !== requestSeq) return
      if (abilityRes.status === 'fulfilled' && abilityRes.value?.data?.code === 200) {
        abilityPoints.value = abilityRes.value.data.data?.abilityPoints || []
        mappings.value = abilityRes.value.data.data?.mappings || []
      } else {
        abilityPoints.value = []
        mappings.value = []
      }
      if (graphRes.status === 'fulfilled' && graphRes.value?.data?.code === 200) {
        knowledgePoints.value = graphRes.value.data.data?.nodes || []
      } else {
        knowledgePoints.value = []
      }
      if (masteryRes.status === 'fulfilled' && masteryRes.value?.data?.code === 200) {
        masteryRows.value = masteryRes.value.data.data || []
      } else {
        masteryRows.value = []
      }
      if (trueCompetencyRes.status === 'fulfilled' && trueCompetencyRes.value?.data?.code === 200) {
        trueCompetencies.value = trueCompetencyRes.value.data.data || []
      } else {
        trueCompetencies.value = []
      }
      if (radarRes.status === 'fulfilled' && radarRes.value?.data?.code === 200) {
        abilityRadar.value = radarRes.value.data.data || null
      } else {
        abilityRadar.value = null
      }
    }
    if (selectedDimensionId.value && !dims.value.some(d => d.abilityPointId === selectedDimensionId.value)) {
      selectedDimensionId.value = null
    }
    if (!selectedDimensionId.value) {
      const rows = [...display.value.rows].sort((a,b)=>(a.value??101)-(b.value??101))
      const previous = rows.find(row => String(row.abilityPointId) === route.query.abilityId)
      selectedDimensionId.value = previous?.abilityPointId ?? rows[0]?.abilityPointId ?? null
    }
    await nextTick()
    renderRadars()
    observeCharts()
  } catch {
    if (token !== requestSeq) return
    abilityPoints.value = []
    mappings.value = []
    knowledgePoints.value = []
    masteryRows.value = []
    abilityRadar.value = null
    trueCompetencies.value = []
    unavailable.value = true
  } finally {
    if (token === requestSeq) loading.value = false
  }
}

// Leave enough horizontal room for the axis labels in the narrow camp panel.
const courseRadius = () => {
  const { clientWidth: width, clientHeight: height } = radarRef.value || {}
  return width && height ? Math.max(35, Math.min((width - 146) / 2, height * .38)) : '66%'
}
const radarBase = indicators => {
  const game = isGameTheme.value
  const axisColor = game ? (nodeMode.value ? '#40382f' : '#cdb58e') : (nodeMode.value ? '#40382f' : '#edd8b1')
  const splitLine = game ? (nodeMode.value ? '#d6c9ae' : 'rgba(232, 184, 91, .18)') : (nodeMode.value ? '#d6c9ae' : '#ae844974')
  const splitArea = game
    ? (nodeMode.value ? ['#f1ead9', '#faf5e8'] : ['rgba(232, 184, 91, .06)', 'rgba(0, 0, 0, 0)'])
    : (nodeMode.value ? ['#f1ead9', '#faf5e8'] : ['#b7853921', '#ad7e2c08'])
  const axisLine = game ? (nodeMode.value ? '#cdbf9e' : 'rgba(232, 184, 91, .35)') : (nodeMode.value ? '#cdbf9e' : '#b6884b80')
  return {
    indicator: indicators,
    radius: nodeMode.value ? '61%' : courseRadius(),
    splitNumber: 5,
    triggerEvent: true,
    axisName: { color: axisColor, fontSize: 14, lineHeight: 19, formatter: formatRadarLabel },
    splitLine: { lineStyle: { color: splitLine } },
    splitArea: { areaStyle: { color: splitArea } },
    axisLine: { lineStyle: { color: axisLine } }
  }
}

const disposeRadar = () => {
  if (radarChart) {
    radarChart.dispose()
    radarChart = null
  }
}

const renderOriginalRadar = () => {
  if (!display.value.useChart) {
    disposeRadar()
    return
  }
  if (!radarRef.value) return
  if (radarChart?.getDom?.() && radarChart.getDom() !== radarRef.value) disposeRadar()
  if (!radarChart) {
    radarChart = echarts.init(radarRef.value)
    radarChart.on?.('click', event => {
      if (event.targetType !== 'axisName' && event.componentType !== 'radar') return
      const row = display.value.rows.find(item => item.name === event.name || formatRadarLabel(item.name) === event.name)
      if (row) selectDim(row)
    })
  }
  const chartDims = display.value.validDims
  const indicators = chartDims.map(dim => ({ name: dim.name, max: 100,
    ...(!nodeMode.value && dim.abilityPointId === selectedDimensionId.value ? { color: '#ffcb63' } : {}),
  }))
  const seriesData = [{
    value: chartDims.map(dim => round1(dim.value)),
    name: nodeMode.value ? '评价后' : '当前能力',
    areaStyle: { opacity: nodeMode.value ? .2 : .32 },
    ...(!nodeMode.value ? { symbol: 'circle', symbolSize: 9, lineStyle: { width: 2.5, shadowColor:'#e5a43580', shadowBlur:9 },
      itemStyle: { color: '#ffde93', borderColor: '#b57625', borderWidth: 2 } } : {})
  }]
  if (nodeMode.value && chartDims.every(dim => dim.beforeValue !== null && dim.beforeValue !== undefined)) {
    seriesData.unshift({
      value: chartDims.map(dim => round1(dim.beforeValue)),
      name: '评价前',
      areaStyle: { opacity: 0.08 }
    })
  }
  const game = isGameTheme.value
  const legend = nodeMode.value && seriesData.length > 1
    ? { bottom: 0, ...(game ? { textStyle: { color: '#d6c19d' } } : {}) }
    : undefined
  radarChart.setOption({
    color: game
      ? (nodeMode.value ? ['#b98c55', '#ffda85'] : ['#e8b85b'])
      : (nodeMode.value ? ['#a9905e', '#23665c'] : ['#f2b954']),
    legend,
    tooltip: game
      ? { trigger: 'item', backgroundColor: 'rgba(20,14,13,.94)', borderColor: 'rgba(232,184,91,.45)', textStyle: { color: '#f5e4c0' } }
      : { trigger: 'item', backgroundColor:'#2b2018', textStyle:{ color:'#ffefcb' }, borderColor:'#b08750' },
    radar: radarBase(indicators),
    series: [{ type: 'radar', data: seriesData }]
  }, true)
}

const renderTrueRadar = () => {
  const chartList = chartTrueCompetencies.value
  if (!trueRadarRef.value || !chartList.length) {
    if (trueRadarChart) {
      trueRadarChart.dispose()
      trueRadarChart = null
    }
    return
  }
  if (!trueRadarChart) trueRadarChart = echarts.init(trueRadarRef.value)
  const game = isGameTheme.value
  trueRadarChart.setOption({
    color: game ? ['#8fd694'] : ['#16a34a'],
    tooltip: game
      ? { trigger: 'item', backgroundColor: 'rgba(20,14,13,.94)', borderColor: 'rgba(232,184,91,.45)', textStyle: { color: '#f5e4c0' } }
      : { trigger: 'item' },
    radar: radarBase(chartList.map(item => ({ name: item.name || item.competencyId, max: 100 }))),
    series: [{
      type: 'radar',
      data: [{
        value: chartList.map(item => Math.max(0, Math.min(100, Number(item.score || 0)))),
        name: '核心能力',
        areaStyle: { opacity: 0.2 }
      }]
    }]
  }, true)
}

const renderRadars = () => {
  renderOriginalRadar()
  renderTrueRadar()
}

const resizeRadars = () => {
  if (radarChart) {
    radarChart.resize()
    if (!nodeMode.value && radarRef.value) radarChart.setOption({ radar: { radius: courseRadius() } })
  }
  if (trueRadarChart) trueRadarChart.resize()
}

const observeCharts = () => {
  if (typeof ResizeObserver === 'undefined') return
  if (!resizeObserver) resizeObserver = new ResizeObserver(resizeRadars)
  if (radarRef.value) resizeObserver.observe(radarRef.value)
  if (trueRadarRef.value) resizeObserver.observe(trueRadarRef.value)
}

watch(() => [props.studentNo, props.courseCode, props.runId, props.nodeId], loadData)
watch(selectedDimensionId, () => { if (!nodeMode.value && !loading.value) renderOriginalRadar() })
watch(display, async () => {
  await nextTick()
  renderOriginalRadar()
  observeCharts()
}, { deep: true })
watch(chartTrueCompetencies, async () => {
  await nextTick()
  renderTrueRadar()
  observeCharts()
}, { deep: true })

onMounted(() => {
  loadData()
  window.addEventListener('resize', resizeRadars)
})

onBeforeUnmount(() => {
  requestSeq++
  window.removeEventListener('resize', resizeRadars)
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }
  disposeRadar()
  if (trueRadarChart) {
    trueRadarChart.dispose()
    trueRadarChart = null
  }
})
</script>

<style scoped>
.student-ability-map { display: grid; gap: 16px; }
.ability-pick {font-family:inherit;font-size:14px;max-width:100%;padding:7px 10px;border:1px solid #846442;border-radius:5px;background:#302419;color:#f9ddb0;cursor:pointer}
.summary-row { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.summary-row div { min-height: 72px; padding: 14px; border: 1px solid #e5e7eb; border-radius: 8px; background: #f8fafc; }
.summary-row strong { display: block; color: #111827; font-size: 26px; line-height: 1; }
.summary-row span { display: block; margin-top: 8px; color: #64748b; }
.ability-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 12px; }
.radar-comparison { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 360px), 1fr)); gap: 10px; }
.radar-panel { display: grid; align-content: start; gap: 10px; padding: 16px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fff; }
.true-radar-panel { border-color: #bbf7d0; background: #fbfffc; }
.radar-title strong, .radar-title span { display: block; }
.radar-title strong { color: #0f172a; font-size: 17px; }
.radar-title span { margin-top: 4px; color: #64748b; font-size: 12px; line-height: 1.5; }
.radar-chart { width: 100%; height: 360px; }
.student-ability-map.compact .radar-chart { height: 300px; }
.radar-panel p { margin: 0; color: #475569; line-height: 1.6; }
.mode-hint { font-size: 12px; color: #64748b; }
.bar-list { list-style: none; display: grid; gap: 11px; margin: 4px 0 0; padding: 0; }
.bar-list li { display: grid; gap: 5px; }
.bar-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; color: #111827; }
.bar-head b { color: #0f172a; }
.dim-link { padding: 0; border: none; background: transparent; color: #1d4ed8; font-weight: 600; cursor: pointer; text-align: left; }
.bar-track { height: 9px; overflow: hidden; border-radius: 999px; background: #e5e7eb; }
.bar-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #2563eb, #38bdf8); }
.bar-list small { color: #64748b; font-size: 12px; }
.dimension-explorer { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.2fr); gap: 12px; }
.dimension-list { display: grid; gap: 7px; align-content: start; }
.dimension-button { display: flex; justify-content: space-between; align-items: center; gap: 10px; width: 100%; padding: 10px 12px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fff; cursor: pointer; text-align: left; }
.dimension-button.active { border-color: #2563eb; box-shadow: 0 0 0 1px rgba(37, 99, 235, .25); }
.dimension-button span { display: grid; gap: 3px; }
.dimension-button strong { color: #0f172a; }
.dimension-button small { color: #64748b; font-size: 12px; }
.dim-dot { width: 10px; height: 10px; flex: none; border-radius: 50%; background: #94a3b8; }
.dim-dot.mastered { background: #16a34a; }
.dim-dot.learning { background: #ca8a04; }
.dim-dot.weak { background: #dc2626; }
.dim-dot.unknown { background: #94a3b8; }
.dimension-detail { padding: 14px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fff; }
.detail-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; }
.detail-head strong { display: block; color: #0f172a; font-size: 16px; }
.detail-head span { display: block; margin-top: 3px; color: #64748b; font-size: 12px; }
.dim-desc, .dim-node { margin: 8px 0 0; color: #475569; font-size: 13px; line-height: 1.6; }
.dimension-detail h5 { margin: 12px 0 6px; color: #0f172a; font-size: 13px; }
.kp-list { list-style: none; display: grid; gap: 7px; margin: 0; padding: 0; }
.kp-list li { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 8px 10px; border-radius: 7px; background: #f8fafc; }
.kp-copy { display: grid; gap: 3px; min-width: 0; }
.kp-copy strong { color: #111827; font-size: 13px; }
.kp-copy span, .kp-copy small { color: #64748b; font-size: 12px; }
.dim-empty { margin: 0; color: #64748b; font-size: 13px; }
.ability-card { display: grid; align-content: start; gap: 12px; padding: 16px; border: 1px solid #e5e7eb; border-left: 5px solid #ef4444; border-radius: 8px; background: #fff; }
.ability-card.progressing { border-left-color: #ca8a04; }
.ability-card.no-evidence { border-left-color: #94a3b8; }
.ability-card.mastered { border-left-color: #16a34a; }
.no-evidence-chip { color: #64748b; background: #f1f5f9; }
.ability-card header { display: flex; justify-content: space-between; gap: 12px; }
.ability-card small { color: #64748b; font-size: 12px; font-weight: 800; }
.ability-card h3 { margin: 4px 0 0; color: #111827; font-size: 17px; line-height: 1.35; }
.ability-card header b { color: #111827; font-size: 20px; }
.ability-card p { min-height: 42px; margin: 0; color: #64748b; line-height: 1.5; }
.delta-line { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: 8px; align-items: center; padding: 8px 10px; border-radius: 8px; background: #f1f5f9; }
.delta-line strong { font-size: 18px; }
.delta-line.positive strong { color: #15803d; }
.delta-line.negative strong { color: #b91c1c; }
.delta-line span { color: #475569; line-height: 1.4; }
.knowledge-chips { display: flex; flex-wrap: wrap; gap: 8px; }
.knowledge-chips span { display: inline-flex; align-items: center; gap: 6px; max-width: 100%; padding: 6px 9px; border-radius: 999px; font-size: 12px; line-height: 1.3; }
.knowledge-chips b { font-weight: 800; }
.mastered-chip { color: #14532d; background: #dcfce7; }
.progress-chip { color: #713f12; background: #fef3c7; }
.weak-chip { color: #7f1d1d; background: #fee2e2; }
.empty-chip { color: #64748b; background: #f1f5f9; }
.theme-game { gap: 14px; }
.theme-game .summary-row { gap: 0; border-top: 1px solid rgba(232, 184, 91, .14); border-bottom: 1px solid rgba(232, 184, 91, .14); }
.theme-game .summary-row div { min-height: 58px; padding: 12px 14px; border: 0; border-left: 1px solid rgba(232, 184, 91, .14); border-radius: 0; background: transparent; }
.theme-game .summary-row div:first-child { border-left: 0; padding-left: 0; }
.theme-game .summary-row strong { color: #ffda85; font-family: Georgia, serif; }
.theme-game .summary-row span { color: #cdb58e; font-size: 12px; }
.theme-game .radar-panel,
.theme-game .true-radar-panel { padding: 12px 0 0; border: 0; border-radius: 0; background: transparent; }
.theme-game .radar-comparison { gap: 18px; }
.theme-game .radar-title strong { color: #fff1c9; }
.theme-game .radar-title span { color: #bda883; }
.theme-game .radar-panel p { color: #d6c19d; font-size: 12px; }
.theme-game .mode-hint { color: #bda883; }
.theme-game .bar-head { color: #f5dfb8; }
.theme-game .bar-head b { color: #ffda85; }
.theme-game .dim-link { color: #e8b85b; }
.theme-game .bar-track { background: rgba(255, 255, 255, .1); }
.theme-game .bar-track i { background: linear-gradient(90deg, #b98c55, #ffda85); }
.theme-game .bar-list small { color: #bda883; }
.theme-game .dimension-explorer { gap: 18px; }
.theme-game .dimension-button { padding: 10px 8px; border: 0; border-bottom: 1px solid rgba(232, 184, 91, .14); border-radius: 0; background: transparent; transition: background .15s ease; }
.theme-game .dimension-button.active { border-bottom-color: #e8b85b; box-shadow: none; background: linear-gradient(90deg, rgba(232, 184, 91, .14), transparent); }
.theme-game .dimension-button strong { color: #f5dfb8; }
.theme-game .dimension-button small { color: #bda883; }
.theme-game .dim-dot.mastered { background: #8fd694; }
.theme-game .dim-dot.learning { background: #e8c37a; }
.theme-game .dim-dot.weak { background: #f2a58b; }
.theme-game .dim-dot.unknown { background: #bda883; }
.theme-game .dimension-detail { padding: 12px 14px; border: 1px solid rgba(232, 184, 91, .2); border-radius: 8px; background: rgba(20, 14, 13, .42); }
.theme-game .detail-head strong { color: #fff1c9; }
.theme-game .detail-head span { color: #cdb58e; }
.theme-game .detail-head :deep(.el-tag) { border-color: rgba(232, 184, 91, .4); background: rgba(232, 184, 91, .1); color: #f5dfb8; }
.theme-game .dim-desc,
.theme-game .dim-node,
.theme-game .dim-empty { color: #d6c19d; }
.theme-game .dimension-detail h5 { color: #f5dfb8; }
.theme-game .kp-list { gap: 0; }
.theme-game .kp-list li { padding: 9px 0; border-radius: 0; border-bottom: 1px solid rgba(232, 184, 91, .1); background: transparent; }
.theme-game .kp-list li:last-child { border-bottom: 0; }
.theme-game .kp-copy strong { color: #f5dfb8; }
.theme-game .kp-copy span,
.theme-game .kp-copy small { color: #bda883; }
.theme-game .kp-list :deep(.el-button) { border-color: rgba(232, 184, 91, .42); background: rgba(232, 184, 91, .1); color: #f5dfb8; }
.theme-game .kp-list :deep(.el-button:hover) { border-color: #e8b85b; background: rgba(232, 184, 91, .2); color: #fff5d6; }
.theme-game .ability-grid { gap: 0 18px; }
.theme-game .ability-card,
.theme-game .ability-card.progressing,
.theme-game .ability-card.no-evidence,
.theme-game .ability-card.mastered { padding: 12px 0; border: 0; border-top: 1px solid rgba(232, 184, 91, .14); border-left: 0; border-radius: 0; background: transparent; }
.theme-game .ability-card small { color: #dfa54f; }
.theme-game .ability-card.weak small { color: #f2a58b; }
.theme-game .ability-card.progressing small { color: #e8c37a; }
.theme-game .ability-card.mastered small { color: #9fd6a3; }
.theme-game .ability-card.no-evidence small { color: #bda883; }
.theme-game .ability-card h3 { color: #fff1c9; }
.theme-game .ability-card header b { color: #ffda85; font-family: Georgia, serif; }
.theme-game .ability-card p { color: #cdb58e; }
.theme-game .delta-line { background: rgba(232, 184, 91, .08); }
.theme-game .delta-line.positive strong { color: #9fd6a3; }
.theme-game .delta-line.negative strong { color: #f2a58b; }
.theme-game .delta-line span { color: #d6c19d; }
.theme-game .knowledge-chips span { border: 1px solid rgba(232, 184, 91, .24); background: rgba(255, 255, 255, .03); color: #f5dfb8; }
.theme-game .mastered-chip { color: #c9e9c9; border-color: rgba(159, 214, 163, .35); background: rgba(143, 214, 148, .12); }
.theme-game .progress-chip { color: #ffda85; border-color: rgba(232, 195, 122, .35); background: rgba(232, 195, 122, .1); }
.theme-game .weak-chip { color: #f2a58b; border-color: rgba(242, 165, 139, .35); background: rgba(242, 165, 139, .1); }
.theme-game .no-evidence-chip,
.theme-game .empty-chip { color: #bda883; background: rgba(255, 255, 255, .03); }
.theme-game :deep(.el-empty__description p) { color: #cdb58e; }
@media (max-width: 720px) {
  .summary-row { grid-template-columns: 1fr; }
  .radar-comparison { grid-template-columns: 1fr; }
  .dimension-explorer { grid-template-columns: 1fr; }
  .theme-game .summary-row div { border-left: 0; border-top: 1px solid rgba(232, 184, 91, .14); padding-left: 0; }
  .theme-game .summary-row div:first-child { border-top: 0; }
}
</style>

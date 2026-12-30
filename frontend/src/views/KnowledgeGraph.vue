<template>
  <StudyMap v-if="isLearner" :key="$route.params.code" />
  <template v-else>
  <div v-loading="loading">
    <el-button @click="$router.back()" style="margin-bottom:12px">← 返回课程</el-button>
    <h3>课程知识图谱</h3>
    <div v-if="statusFilter" class="kg-filter-bar" data-testid="kg-filter-bar">
      <el-tag type="warning" effect="dark">筛选：{{ statusLabel }}（{{ visibleNodes.length }}）</el-tag>
      <span v-if="!loading && !masteryLoaded" class="kg-filter-warn">掌握度暂未获取，暂未应用状态筛选</span>
      <el-button size="small" link @click="clearStatusFilter">显示全部</el-button>
    </div>
    <el-empty v-if="!visibleNodes.length && !loading" :description="emptyDescription" />
    <div v-show="visibleNodes.length" ref="chartRef" :style="chartStyle" />
    <el-alert v-if="visibleEdges.length" style="margin-top:12px" type="info" :closable="false" title="可拖拽节点；单击节点进入知识点详情。" />
  </div>
  </template>
</template>
<script setup>
import StudyMap from '../student/study/StudyMap.vue'
import {getCurrentUser as studyUser} from '../utils/authContext'
const isLearner=studyUser().role==='student'

import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { echarts } from '../utils/echarts'
import { getKnowledgeGraph, getKnowledgeMastery } from '../api'
import { getCurrentUser, getStudentId } from '../utils/authContext'
import {
  KNOWLEDGE_STATUS_LABELS,
  buildMasteryScoreMap,
  deriveNodeStatus,
  filterGraphByStatus,
  normalizeKnowledgeStatus
} from '../utils/knowledgeGraphStatus'

const route = useRoute()
const router = useRouter()
const allNodes = ref([])
const allEdges = ref([])
const masteryMap = ref(new Map())
const masteryLoaded = ref(false)
const masteryCourseCode = ref('')
const loading = ref(true)
const chartRef = ref(null)
let chart
let resizeObserver
let loadSeq = 0

const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, ch => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[ch]))

const relationLabel = { hierarchy: '层级', prerequisite: '前置', related: '关联' }
const statusFilter = computed(() => normalizeKnowledgeStatus(route.query.status))
const statusLabel = computed(() => KNOWLEDGE_STATUS_LABELS[statusFilter.value] || '')
const selectedKpId = computed(() => String(route.query.kpId || '').trim())
const filtered = computed(() => {
  if (!statusFilter.value || !masteryLoaded.value) {
    return { nodes: allNodes.value, edges: allEdges.value }
  }
  return filterGraphByStatus(allNodes.value, allEdges.value, statusFilter.value, masteryMap.value)
})
const visibleNodes = computed(() => filtered.value.nodes)
const visibleEdges = computed(() => filtered.value.edges)
const emptyDescription = computed(() => {
  if (statusFilter.value && masteryLoaded.value) return `没有状态为“${statusLabel.value}”的知识点`
  return '暂无知识点'
})
const chartStyle = computed(() => ({
  height: `${Math.max(520, Math.min(820, 420 + visibleNodes.value.length * 24))}px`,
  minHeight: '460px',
  border: '1px solid #dcdfe6',
  borderRadius: '8px'
}))
const layoutOptions = () => {
  const width = chartRef.value?.clientWidth || 960
  const count = Math.max(visibleNodes.value.length, 1)
  return {
    repulsion: Math.max(360, Math.min(1100, width * 0.62 + count * 18)),
    edgeLength: Math.max(150, Math.min(260, width / Math.max(Math.sqrt(count), 2.5)))
  }
}
const shortLabel = name => {
  const value = String(name || '')
  return value.length > 12 ? `${value.slice(0, 11)}…` : value
}
const statusOfNode = node => deriveNodeStatus(node, masteryMap.value)
const disposeChart = () => {
  resizeObserver?.disconnect()
  resizeObserver = null
  chart?.dispose()
  chart = null
}
const drawGraph = () => {
  if (!chartRef.value || !visibleNodes.value.length) {
    disposeChart()
    return
  }
  chart?.dispose()
  chart = echarts.init(chartRef.value)
  const force = layoutOptions()
  chart.setOption({
    animation: false,
    tooltip: {
      confine: true,
      formatter: p => {
        if (p.dataType === 'edge') return relationLabel[p.data.relationType] || p.data.relationType
        const statusText = p.data.knowledgeStatus
          ? ` · ${escapeHtml(KNOWLEDGE_STATUS_LABELS[p.data.knowledgeStatus] || '')}` : ''
        return `<strong>${escapeHtml(p.data.name)}</strong><br>${escapeHtml(p.data.value || '')}${statusText}`
      }
    },
    series: [{
      type: 'graph',
      layout: 'force',
      roam: true,
      draggable: true,
      label: { show: true, position: 'right', formatter: p => shortLabel(p.data.name), width: 140, overflow: 'truncate' },
      labelLayout: { hideOverlap: true, moveOverlap: 'shiftY' },
      emphasis: { focus: 'adjacency', label: { show: true, formatter: p => p.data.name, width: 260, overflow: 'break' } },
      force: { ...force, layoutAnimation: false },
      data: visibleNodes.value.map(n => {
        const id = String(n.knowledgePointId ?? n.id ?? '')
        const selected = Boolean(selectedKpId.value && id === selectedKpId.value)
        const item = {
          id: n.knowledgePointId,
          name: n.name,
          value: n.chapter,
          symbolSize: Math.min(42, 26 + (n.importance || 1) * 3),
          knowledgeStatus: masteryLoaded.value ? statusOfNode(n) : ''
        }
        if (selected) {
          item.symbolSize = Math.min(52, item.symbolSize + 8)
          item.itemStyle = { borderColor: '#e0a84f', borderWidth: 4, shadowBlur: 14, shadowColor: 'rgba(224, 168, 79, .65)' }
        }
        return item
      }),
      links: visibleEdges.value.map(e => ({
        source: e.fromKnowledgePointId,
        target: e.toKnowledgePointId,
        relationType: e.relationType,
        label: { show: false, formatter: relationLabel[e.relationType] || e.relationType }
      })),
      lineStyle: { curveness: 0.15, color: '#909399' }
    }]
  })
  chart.on('click', params => { if (params.dataType === 'node') router.push(`/knowledge-point/${params.data.id}`) })
  resizeObserver?.disconnect()
  resizeObserver = new ResizeObserver(() => {
    if (!chart) return
    chart.resize()
    chart.setOption({ series: [{ force: { ...layoutOptions(), layoutAnimation: false } }] })
  })
  resizeObserver.observe(chartRef.value)
}
const clearStatusFilter = () => {
  const query = { ...route.query }
  delete query.status
  router.replace({ path: route.path, query })
}
const loadMastery = async (code, token) => {
  const user = getCurrentUser()
  const studentNo = user?.role === 'student' ? getStudentId(user) : ''
  if (!studentNo) {
    masteryLoaded.value = false
    masteryMap.value = new Map()
    masteryCourseCode.value = ''
    return
  }
  try {
    const res = await getKnowledgeMastery(studentNo, code)
    if (token !== loadSeq) return
    if (res?.data?.code === 200) {
      masteryMap.value = buildMasteryScoreMap(res.data.data || [])
      masteryLoaded.value = true
      masteryCourseCode.value = String(code)
    } else {
      masteryLoaded.value = false
      masteryMap.value = new Map()
      masteryCourseCode.value = ''
    }
  } catch {
    if (token !== loadSeq) return
    masteryLoaded.value = false
    masteryMap.value = new Map()
    masteryCourseCode.value = ''
  }
}

const loadData = async () => {
  const token = ++loadSeq
  const code = route.params.code
  loading.value = true
  masteryLoaded.value = false
  masteryMap.value = new Map()
  masteryCourseCode.value = ''
  try {
    const graphRes = await getKnowledgeGraph(code)
    if (token !== loadSeq) return
    if (graphRes?.data?.code === 200) {
      allNodes.value = graphRes.data.data?.nodes || []
      allEdges.value = graphRes.data.data?.edges || []
    } else {
      allNodes.value = []
      allEdges.value = []
      ElMessage.error(graphRes?.data?.msg || '知识图谱加载失败')
    }
  } catch {
    if (token !== loadSeq) return
    allNodes.value = []
    allEdges.value = []
    ElMessage.error('知识图谱加载失败')
  }
  if (statusFilter.value) {
    await loadMastery(code, token)
    if (token !== loadSeq) return
  }
  loading.value = false
  await nextTick()
  if (token !== loadSeq) return
  if (visibleNodes.value.length) drawGraph()
  else disposeChart()
}

let filterSeq = 0
watch(() => [statusFilter.value, selectedKpId.value], async () => {
  if (isLearner || loading.value) return
  const code = route.params.code
  // 同页从无筛选切换为带 status，或课程变化时补取/重取掌握度，避免沿用旧课掌握度
  const needMastery = statusFilter.value
    && (!masteryLoaded.value || String(masteryCourseCode.value) !== String(code))
  if (needMastery) {
    const token = ++loadSeq
    const filterToken = ++filterSeq
    loading.value = true
    masteryLoaded.value = false
    await loadMastery(code, token)
    if (token !== loadSeq || filterToken !== filterSeq) return
    loading.value = false
  }
  await nextTick()
  if (visibleNodes.value.length) drawGraph()
  else disposeChart()
})
watch(() => route.params.code, () => { if (!isLearner) loadData() })
onMounted(() => { if (!isLearner) loadData() })
onBeforeUnmount(() => {
  loadSeq++
  filterSeq++
  disposeChart()
})
</script>
<style scoped>
.kg-filter-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin-bottom: 12px; }
.kg-filter-warn { color: #b26a00; font-size: 13px; }
</style>

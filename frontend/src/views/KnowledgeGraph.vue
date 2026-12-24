<template>
  <StudyMap v-if="isLearner" :key="$route.params.code" />
  <template v-else>
  <div v-loading="loading">
    <el-button @click="$router.back()" style="margin-bottom:12px">← 返回课程</el-button>
    <h3>课程知识图谱</h3>
    <el-empty v-if="!nodes.length && !loading" description="暂无知识点" />
    <div v-show="nodes.length" ref="chartRef" :style="chartStyle" />
    <el-alert v-if="edges.length" style="margin-top:12px" type="info" :closable="false" title="可拖拽节点；单击节点进入知识点详情。" />
  </div>
  </template>
</template>
<script setup>
import StudyMap from '../student/study/StudyMap.vue'
import {getCurrentUser as studyUser} from '../utils/authContext'
const isLearner=studyUser().role==='student'

import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { echarts } from '../utils/echarts'
import { getKnowledgeGraph } from '../api'
const route = useRoute(); const router = useRouter(); const nodes = ref([]); const edges = ref([]); const loading = ref(true); const chartRef = ref(null)
let chart
let resizeObserver
const relationLabel = { hierarchy: '层级', prerequisite: '前置', related: '关联' }
const chartStyle = computed(() => ({
  height: `${Math.max(520, Math.min(820, 420 + nodes.value.length * 24))}px`,
  minHeight: '460px',
  border: '1px solid #dcdfe6',
  borderRadius: '8px'
}))
const layoutOptions = () => {
  const width = chartRef.value?.clientWidth || 960
  const count = Math.max(nodes.value.length, 1)
  return {
    repulsion: Math.max(360, Math.min(1100, width * 0.62 + count * 18)),
    edgeLength: Math.max(150, Math.min(260, width / Math.max(Math.sqrt(count), 2.5)))
  }
}
const shortLabel = name => {
  const value = String(name || '')
  return value.length > 12 ? `${value.slice(0, 11)}…` : value
}
const drawGraph = () => {
  chart?.dispose()
  chart = echarts.init(chartRef.value)
  const force = layoutOptions()
  chart.setOption({
    animation: false,
    tooltip: {
      confine: true,
      formatter: p => p.dataType === 'edge'
        ? relationLabel[p.data.relationType] || p.data.relationType
        : `<strong>${p.data.name}</strong><br>${p.data.value || ''}`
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
      data: nodes.value.map(n => ({ id: n.knowledgePointId, name: n.name, value: n.chapter, symbolSize: Math.min(42, 26 + (n.importance || 1) * 3) })),
      links: edges.value.map(e => ({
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
onMounted(async () => {
  if (isLearner) return
 try { const r = await getKnowledgeGraph(route.params.code); if (r.data.code === 200) { nodes.value = r.data.data.nodes; edges.value = r.data.data.edges; await nextTick(); if (nodes.value.length) drawGraph() } else ElMessage.error(r.data.msg) } catch { ElMessage.error('知识图谱加载失败') } finally { loading.value = false } })
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

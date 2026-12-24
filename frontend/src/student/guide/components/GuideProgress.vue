<template>
  <section class="guide-progress" data-testid="guide-progress">
    <header>
      <div>
        <p class="kicker">PROGRESS · 学习进度</p>
        <h2>课程推进与远征</h2>
      </div>
      <el-button v-if="latestRun?.battle || latestRun?.game" size="small" @click="$emit('navigate', { name: 'TowerMap', query: { courseId, from: 'progress' } })">查看塔图</el-button>
      <el-button size="small" type="warning" plain @click="$emit('navigate', towerLocation)">
        {{ runActive ? `继续第 ${currentNodeNumber} 关` : '开始本次远征' }}
      </el-button>
    </header>

    <div class="progress-grid">
      <article class="progress-card">
        <span>课程掌握进度</span>
        <template v-if="progress">
          <strong>{{ progress.mastered }}<small>/{{ progress.total }} 个知识点已掌握</small></strong>
          <div class="bar"><i :style="{ width: `${progress.masteryPct ?? 0}%` }"></i></div>
          <p>有作答证据 {{ progress.evidenced }}/{{ progress.total }} · 未评估 {{ progress.unknown }}</p>
          <div class="state-tags">
            <el-tag size="small" type="success">已掌握 {{ progress.statusCounts.mastered || 0 }}</el-tag>
            <el-tag size="small" type="warning">学习中 {{ progress.statusCounts.learning || 0 }}</el-tag>
            <el-tag size="small" type="danger">薄弱 {{ progress.statusCounts.weak || 0 }}</el-tag>
            <el-tag size="small" type="info">未评估 {{ progress.statusCounts.unknown || 0 }}</el-tag>
          </div>
        </template>
        <p v-else class="empty">学习证据暂未获取</p>
      </article>

      <article class="progress-card">
        <span>任务完成情况</span>
        <template v-if="taskCounts">
          <strong>{{ taskCounts.done }}<small>/{{ taskCounts.total }} 项已完成</small></strong>
          <div class="bar"><i :style="{ width: `${completionPct}%` }"></i></div>
          <p>待提交 {{ taskCounts.pending }} · 待批改 {{ taskCounts.awaitingReview }} · 退回 {{ taskCounts.returned }} · 逾期 {{ taskCounts.overdue }}</p>
        </template>
        <p v-else class="empty">任务数据暂未获取</p>
      </article>

      <article class="progress-card">
        <span>本次远征</span>
        <template v-if="runActive">
          <strong>第 {{ currentNodeNumber }} 关<small> · {{ runStatusLabel }}</small></strong>
          <p>当前节点：{{ currentNode?.kpName || currentNode?.kpId || latestRun.currentNodeId }}</p>
          <p>已通过 {{ runNodes.filter(n => n.status === 'cleared' && !n.optional && n.roomType!=='event').length }} / {{ runNodes.filter(n => !n.optional && n.roomType!=='event').length }} 场挑战</p>
        </template>
        <template v-else-if="latestRunError">
          <p class="empty">闯关进度暂不可用：{{ latestRunError }}</p>
        </template>
        <template v-else>
          <p class="empty">还没有活跃的远征，准备好就开始本次远征。</p>
        </template>
      </article>
    </div>

    <p v-if="progress && progress.mainlineTotal" class="mainline">
      本局主线进度：{{ progress.mainlineCleared ?? 0 }}/{{ progress.mainlineTotal }}
    </p>
  </section>
</template>

<script setup>
import { battleNumber } from '../../tower/model'
import { computed } from 'vue'
import { buildProgressView, buildTaskCountsView } from '../model'

const props = defineProps({
  progress: { type: Object, default: null },
  taskCounts: { type: Object, default: null },
  latestRun: { type: Object, default: null },
  latestRunError: { type: String, default: '' },
  courseId: { type: [String, Number], default: '' }
})
const emit = defineEmits(['navigate'])

const progress = computed(() => props.progress ? buildProgressView(props.progress) : null)
const taskCounts = computed(() => props.taskCounts ? buildTaskCountsView(props.taskCounts) : null)
const completionPct = computed(() => {
  if (!taskCounts.value?.total) return 0
  return Math.round((taskCounts.value.done * 100) / taskCounts.value.total)
})
const runActive = computed(() => Boolean(props.latestRun?.runId && props.latestRun?.currentNodeId && props.latestRun?.status === 'active'))
const runNodes = computed(() => Array.isArray(props.latestRun?.nodes) ? props.latestRun.nodes : [])
const currentNode = computed(() => runNodes.value.find(n => String(n.nodeId) === String(props.latestRun?.currentNodeId)) || null)
const currentNodeNumber = computed(() => battleNumber(props.latestRun))
const runStatusLabel = computed(() => props.latestRun?.status === 'active' ? '进行中' : (props.latestRun?.status || ''))
const towerLocation = computed(() => {
  const query = { courseId: String(props.courseId || ''), from: 'home' }
  if (runActive.value) {
    query.runId = String(props.latestRun.runId)
    query.nodeId = String(props.latestRun.currentNodeId)
    if (currentNode.value?.kpId) query.kpId = String(currentNode.value.kpId)
  }
  return { name: 'TowerMap', query }
})
</script>

<style scoped>
.guide-progress { padding: 18px 20px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 9px; background: linear-gradient(145deg, rgba(55, 29, 21, .86), rgba(9, 11, 15, .9)); }
header { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: flex-start; gap: 12px; }
.kicker { margin: 0 0 5px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h2 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 24px; }
.progress-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; margin-top: 16px; }
.progress-card { padding: 14px; border: 1px solid rgba(232, 184, 91, .18); border-radius: 8px; background: rgba(255, 255, 255, .04); }
.progress-card > span { color: #cdb58e; font-size: 12px; }
.progress-card strong { display: block; margin-top: 8px; color: #ffda85; font-size: 22px; }
.progress-card strong small { color: #d6c19d; font-size: 12px; font-weight: 400; }
.progress-card p { margin: 8px 0 0; color: #d6c19d; font-size: 12px; line-height: 1.6; }
.progress-card p.empty { color: #bda883; }
.bar { height: 7px; margin-top: 10px; overflow: hidden; border-radius: 999px; background: rgba(255, 255, 255, .1); }
.bar i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #b98c55, #ffda85); }
.state-tags { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 10px; }
.mainline { margin: 12px 0 0; color: #cdb58e; font-size: 12px; }
@media (max-width: 760px) { .progress-grid { grid-template-columns: 1fr; } header { flex-direction: column; } }
</style>

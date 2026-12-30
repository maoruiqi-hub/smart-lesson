<template>
  <section class="guide-progress" data-testid="guide-progress">
    <header>
      <div>

        <h2>课程与登塔进度</h2>
      </div>
      <el-button v-if="latestRun?.battle || latestRun?.game" size="small" @click="$emit('navigate', { name: 'TowerMap', query: { courseId, from: 'progress', view: 'history' } })">历次战报</el-button>
    </header>

    <div class="progress-grid">
      <article class="progress-card">
        <span>课程掌握进度</span>
        <template v-if="progress?.total">
          <strong>{{ progress.mastered }}<small>/{{ progress.total }} 个知识点已掌握</small></strong>
          <div class="bar"><i :style="{ width: `${progress.masteryPct ?? 0}%` }"></i></div>
          <p>练过的知识点 {{ progress.evidenced }}/{{ progress.total }} · 未评估 {{ progress.unknown }}</p>
          <div class="state-tags" aria-label="按学习状态打开知识图谱">
            <button v-for="(name, key) in stateNames" :key="key" :class="key"
              :disabled="!progress.statusCounts[key]" @click="showPoints(key)">
              {{ name }} {{ progress.statusCounts[key] || 0 }}<span v-if="progress.statusCounts[key]"> ›</span>
            </button>
          </div>
        </template>
        <p v-else-if="progress" class="empty">这门课还没有发布知识点。</p>
        <p v-else class="empty">暂时读不到练习记录</p>
      </article>

      <article class="progress-card">
        <span>任务完成情况</span>
        <template v-if="taskCounts?.total">
          <strong>{{ taskCounts.done }}<small>/{{ taskCounts.total }} 项已完成</small></strong>
          <div class="bar"><i :style="{ width: `${completionPct}%` }"></i></div>
          <p>待提交 {{ taskCounts.pending }} · 待批改 {{ taskCounts.awaitingReview }} · 退回 {{ taskCounts.returned }} · 逾期 {{ taskCounts.overdue }}</p>
          <button class="tasks-link" @click="openTasks">查看课程任务 ›</button>
        </template>
        <p v-else-if="taskCounts" class="empty">这门课还没有布置任务。</p>
        <p v-else class="empty">任务数据暂未获取</p>
      </article>

      <article class="progress-card">
        <span>本次登塔</span>
        <template v-if="runActive">
          <strong>第 {{ currentNodeNumber }} 关<small> · {{ runStatusLabel }}</small></strong>
          <p>{{ latestRun.battle?.phase === 'map' ? '下一站' : latestRun.battle?.phase === 'settled' ? '已结算' : '正在挑战' }}　{{ currentNode?.roomType==='boss' ? '章节首领' : currentNode?.kpName || '本章关卡' }}</p>
          <p>已通过 {{ runNodes.filter(n => n.status === 'cleared' && !n.optional && n.roomType!=='event').length }} / {{ runNodes.filter(n => !n.optional && n.roomType!=='event').length }} 场挑战</p>
        </template>
        <template v-else-if="latestRunError">
          <p class="empty">闯关进度暂不可用：{{ latestRunError }}</p>
        </template>
        <template v-else>
          <p v-if="latestRun?.status==='completed'" class="ended-run">已登顶 · 第 {{latestRun.section||1}} 章</p>
          <p v-else-if="latestRun?.status==='failed'" class="ended-run">本局结束，可重新挑战</p>
          <p v-else class="empty">还没开局，随时可以开始登塔。</p>
          <p v-if="latestRun?.battle">本局剩余 {{latestRun.battle.life}} 生命　·　{{latestRun.battle.coins}} 金币</p>
        </template>
      </article>
    </div>

    <p v-if="mainline.total" class="mainline">本局主线进度：{{ mainline.cleared }}/{{ mainline.total }}</p>
  </section>
</template>

<script setup>
import { battleNumber, nextRoom } from '../../tower/model'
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

const stateNames = { mastered: '已掌握', learning: '学习中', weak: '薄弱', unknown: '未评估' }
function showPoints(filter) {
  const code = String(props.courseId)
  emit('navigate', { name:'KnowledgeGraph', params:{code}, query:{courseId:code, from:'progress', filter} })
}
function openTasks() {
  const courseId = String(props.courseId)
  emit('navigate', {name:'TaskList', params:{courseCode: courseId}, query:{courseId, from:'progress'}})
}
const progress = computed(() => props.progress ? buildProgressView(props.progress) : null)
const taskCounts = computed(() => props.taskCounts ? buildTaskCountsView(props.taskCounts) : null)
const completionPct = computed(() => {
  if (!taskCounts.value?.total) return 0
  return Math.round((taskCounts.value.done * 100) / taskCounts.value.total)
})
const runActive = computed(() => Boolean(props.latestRun?.runId && props.latestRun?.currentNodeId && props.latestRun?.status === 'active'))
const runNodes = computed(() => Array.isArray(props.latestRun?.nodes) ? props.latestRun.nodes : [])
const currentNode = computed(() => {
  if (props.latestRun?.battle?.phase === 'map') return nextRoom(props.latestRun)
  const id = props.latestRun?.battle?.nodeId || props.latestRun?.currentNodeId
  return runNodes.value.find(n => String(n.nodeId) === String(id))
})
const currentNodeNumber = computed(() => battleNumber({ ...props.latestRun, currentNodeId: currentNode.value?.nodeId }))
const runStatusLabel = computed(() => props.latestRun?.status === 'active' ? '进行中' : (props.latestRun?.status || ''))
const mainline = computed(() => {
  const p = props.progress
  if (p && p.mainlineCleared !== null && p.mainlineCleared !== undefined
    && p.mainlineTotal !== null && p.mainlineTotal !== undefined && typeof p.mainlineTotal === 'number') {
    const total = Math.max(0, p.mainlineTotal)
    const cleared = Math.min(total, Math.max(0, Number(p.mainlineCleared) || 0))
    return { total, cleared }
  }
  const run = props.latestRun
  if (!run || !Array.isArray(run.nodes)) return { total: 0, cleared: 0 }
  const hasRunTotal = run.mainlineTotal !== null && run.mainlineTotal !== undefined
    && Number.isFinite(Number(run.mainlineTotal))
  // 只有显式 optional/mainline 标记或服务端主线统计才纳入主线；节点缺少标记时不猜测全部为主线
  const classified = run.nodes.filter(n => n && (typeof n.optional === 'boolean' || typeof n.mainline === 'boolean'))
  const mainNodes = classified.filter(n => n.mainline === true || n.optional === false)
  if (!hasRunTotal && mainNodes.length === 0) return { total: 0, cleared: 0 }
  const total = hasRunTotal ? Math.max(0, Number(run.mainlineTotal)) : mainNodes.length
  if (!Number.isFinite(total) || total <= 0) return { total: 0, cleared: 0 }
  const clearedStates = ['cleared', 'completed', 'done', 'passed', 'finished']
  const rawCleared = run.mainlineCleared !== null && run.mainlineCleared !== undefined
    ? Number(run.mainlineCleared)
    : mainNodes.filter(n => clearedStates.includes(String(n.status || n.state || '').toLowerCase())).length
  const cleared = Math.min(total, Math.max(0, Number.isFinite(rawCleared) ? rawCleared : 0))
  return { total, cleared }
})
</script>

<style scoped>
.guide-progress { padding: 18px 20px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 9px; background: linear-gradient(145deg, rgba(55, 29, 21, .86), rgba(9, 11, 15, .9)); }
header {display:flex;align-items:center;flex-wrap:wrap;gap:10px} header > div{margin-right:auto} header .el-button+.el-button{margin:0}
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
.state-tags button,.tasks-link {border:0;cursor:pointer;background:none;font:inherit;color:#f6d393;padding:6px 0;font-size:13px}
.state-tags button {border:1px solid #ddcba33b;border-radius:4px;padding:6px 9px}
.state-tags .mastered {color:#a5d9ba}.state-tags .weak {color:#ffad98}.state-tags .unknown {color:#d2d3cd}
.state-tags button:disabled {opacity:.65;cursor:default}
.state-tags button:enabled:hover,.tasks-link:hover {text-decoration:underline}
.tasks-link {margin-top:8px}
.mainline { margin: 12px 0 0; color: #cdb58e; font-size: 12px; }
@media (max-width: 760px) { .progress-grid { grid-template-columns: 1fr; } header > div { width:100% } }
</style>

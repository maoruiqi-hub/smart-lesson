<template>
  <section class="home-metrics" data-testid="home-metrics">
    <article
      class="metric-card"
      role="button"
      tabindex="0"
      @click="goKnowledge()"
      @keydown.enter.prevent="goKnowledge()"
      @keydown.space.prevent="goKnowledge()"
    >
      <span class="metric-label">课程掌握进度</span>
      <template v-if="progress && progress.total > 0">
        <strong>{{ progress.mastered }}<small>/{{ progress.total }}</small></strong>
        <p>有作答证据 {{ progress.evidenced }}/{{ progress.total }} · 未评估 {{ progress.unknown }}</p>
        <div class="status-chips">
          <button
            v-for="chip in statusChips"
            :key="chip.key"
            type="button"
            class="status-chip"
            :class="`status-${chip.key}`"
            @click.stop="goKnowledge(chip.key)"
            @keydown.stop
          >
            {{ chip.label }} <b>{{ chip.count }}</b>
          </button>
        </div>
      </template>
      <template v-else-if="progress">
        <strong class="empty-value">课程尚未配置知识点</strong>
        <p>掌握进度按知识点评估，暂无配置</p>
      </template>
      <template v-else>
        <strong class="empty-value">暂未获取</strong>
        <p>学习证据快照不可用时不会显示 0</p>
      </template>
    </article>

    <article
      class="metric-card"
      role="button"
      tabindex="0"
      @click="goGrades()"
      @keydown.enter.prevent="goGrades()"
      @keydown.space.prevent="goGrades()"
    >
      <span class="metric-label">最近成绩变化</span>
      <template v-if="trend.validCount">
        <strong>{{ trend.points[trend.points.length - 1].scorePct ?? '—' }}<small>%</small></strong>
        <p v-if="trend.hasLine">
          最近 {{ trend.validCount }} 次已发布成绩
          <em :class="trend.delta > 0 ? 'up' : trend.delta < 0 ? 'down' : ''">
            {{ trend.delta > 0 ? '+' : '' }}{{ trend.delta }}
          </em>
        </p>
        <p v-else>仅 1 次有效成绩，不伪造趋势</p>
      </template>
      <template v-else>
        <strong class="empty-value">暂无成绩</strong>
        <p>待批改不计为 0 分，缺少满分不计算百分比</p>
      </template>
    </article>

    <article
      class="metric-card"
      role="button"
      tabindex="0"
      @click="goTasks()"
      @keydown.enter.prevent="goTasks()"
      @keydown.space.prevent="goTasks()"
    >
      <span class="metric-label">任务完成</span>
      <template v-if="counts">
        <strong>{{ counts.done }}<small>/{{ counts.total }}</small></strong>
        <p>{{ counts.subtitle }}</p>
      </template>
      <template v-else>
        <strong class="empty-value">暂未获取</strong>
        <p>任务数据不可用</p>
      </template>
    </article>

    <p v-if="changeText" class="recent-change">{{ changeText }}</p>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { buildProgressView, buildTaskCountsView, buildTrendSeries, recentChangeText } from '../model'

const props = defineProps({
  progress: { type: Object, default: null },
  taskCounts: { type: Object, default: null },
  trend: { type: Array, default: () => [] },
  recentChange: { type: Object, default: null }
})
const emit = defineEmits(['navigate'])

const KNOWLEDGE_STATUSES = [
  { key: 'weak', label: '薄弱' },
  { key: 'learning', label: '学习中' },
  { key: 'mastered', label: '已掌握' },
  { key: 'unknown', label: '未评估' }
]
const TASK_STATE_ORDER = [
  { key: 'pending', state: 'pending' },
  { key: 'returned', state: 'returned' },
  { key: 'overdue', state: 'overdue' },
  { key: 'awaitingReview', state: 'submitted' }
]

const progress = computed(() => props.progress ? buildProgressView(props.progress) : null)
const counts = computed(() => props.taskCounts ? buildTaskCountsView(props.taskCounts) : null)
const trend = computed(() => buildTrendSeries(props.trend))
const changeText = computed(() => recentChangeText(props.recentChange))
const statusChips = computed(() => {
  const statusCounts = progress.value?.statusCounts || {}
  return KNOWLEDGE_STATUSES.map(item => ({
    ...item,
    count: Number(statusCounts[item.key]) || 0
  }))
})
const primaryKnowledgeStatus = computed(() => {
  const statusCounts = progress.value?.statusCounts || {}
  const order = ['weak', 'learning', 'unknown', 'mastered']
  return order.find(key => Number(statusCounts[key]) > 0) || ''
})
const primaryTaskState = computed(() => {
  const view = counts.value
  if (!view) return 'pending'
  const hit = TASK_STATE_ORDER.find(item => Number(view[item.key]) > 0)
  return hit ? hit.state : 'pending'
})

const goKnowledge = (status = primaryKnowledgeStatus.value) => {
  emit('navigate', { kind: 'knowledge', status: status || '' })
}
const goGrades = () => {
  emit('navigate', { kind: 'grades' })
}
const goTasks = () => {
  emit('navigate', { kind: 'tasks', state: primaryTaskState.value })
}
</script>

<style scoped>
.home-metrics { display: grid; gap: 0; grid-template-columns: repeat(3, minmax(0, 1fr)); }
.metric-card { padding: 14px 16px; border: 0; border-left: 1px solid rgba(232, 184, 91, .18); border-radius: 0; background: transparent; cursor: pointer; transition: background .18s ease, box-shadow .18s ease; }
.metric-card:first-child { border-left: 0; }
.metric-card:hover { background: linear-gradient(145deg, rgba(232, 184, 91, .12), rgba(232, 184, 91, .02)); }
.metric-card:focus-visible { outline: none; background: linear-gradient(145deg, rgba(232, 184, 91, .12), rgba(232, 184, 91, .02)); box-shadow: inset 0 0 0 1px rgba(223, 165, 79, .55); }
.metric-label { color: #cdb58e; font-size: 12px; }
.metric-card strong { display: block; margin-top: 8px; color: #ffda85; font-family: Georgia, serif; font-size: 27px; }
.metric-card strong small { color: #d6c19d; font-size: 14px; font-weight: 400; }
.metric-card strong.empty-value { color: #cdb58e; font-size: 18px; }
.metric-card p { margin: 8px 0 0; color: #d6c19d; font-size: 12px; line-height: 1.6; }
.metric-card em { font-style: normal; margin-left: 4px; color: #ffda85; }
.metric-card em.up { color: #8fd694; }
.metric-card em.down { color: #ff9b7a; }
.status-chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
.status-chip { display: inline-flex; align-items: center; gap: 5px; padding: 4px 9px; border: 1px solid rgba(232, 184, 91, .26); border-radius: 999px; background: rgba(15, 11, 10, .55); color: #d6c19d; font: inherit; font-size: 11px; line-height: 1.4; cursor: pointer; transition: background .15s ease, border-color .15s ease, color .15s ease; }
.status-chip b { font-weight: 700; }
.status-chip.status-weak { color: #f2a58b; border-color: rgba(242, 165, 139, .32); }
.status-chip.status-learning { color: #e8c37a; border-color: rgba(232, 195, 122, .32); }
.status-chip.status-mastered { color: #9fd6a3; border-color: rgba(159, 214, 163, .32); }
.status-chip.status-unknown { color: #bda883; border-color: rgba(189, 168, 131, .3); }
.status-chip:hover, .status-chip:focus-visible { border-color: rgba(232, 184, 91, .62); background: rgba(232, 184, 91, .16); color: #fff1c9; outline: none; }
.status-chip:focus-visible { box-shadow: 0 0 0 2px rgba(223, 165, 79, .35); }
.recent-change { grid-column: 1 / -1; margin: 10px 0 0; padding: 9px 12px; border-left: 3px solid #e0a84f; border-radius: 0 6px 6px 0; background: linear-gradient(90deg, rgba(232, 184, 91, .14), rgba(232, 184, 91, .05)); color: #f5dfb8; font-size: 13px; line-height: 1.6; }
@media (max-width: 760px) {
  .home-metrics { grid-template-columns: 1fr; }
  .metric-card { border-left: 0; border-top: 1px solid rgba(232, 184, 91, .18); }
  .metric-card:first-child { border-top: 0; }
}
</style>

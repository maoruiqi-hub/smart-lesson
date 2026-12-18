<template>
  <section class="home-metrics" data-testid="home-metrics">
    <article class="metric-card">
      <span class="metric-label">课程掌握进度</span>
      <template v-if="progress">
        <strong>{{ progress.mastered }}<small>/{{ progress.total }}</small></strong>
        <p>有作答证据 {{ progress.evidenced }}/{{ progress.total }} · 未评估 {{ progress.unknown }}</p>
      </template>
      <template v-else>
        <strong class="empty-value">暂未获取</strong>
        <p>学习证据快照不可用时不会显示 0</p>
      </template>
    </article>

    <article class="metric-card">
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

    <article class="metric-card">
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

const progress = computed(() => props.progress ? buildProgressView(props.progress) : null)
const counts = computed(() => props.taskCounts ? buildTaskCountsView(props.taskCounts) : null)
const trend = computed(() => buildTrendSeries(props.trend))
const changeText = computed(() => recentChangeText(props.recentChange))
</script>

<style scoped>
.home-metrics { display: grid; gap: 12px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
.metric-card { padding: 14px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 8px; background: rgba(20, 14, 12, .62); }
.metric-label { color: #cdb58e; font-size: 12px; }
.metric-card strong { display: block; margin-top: 8px; color: #ffda85; font-family: Georgia, serif; font-size: 27px; }
.metric-card strong small { color: #d6c19d; font-size: 14px; font-weight: 400; }
.metric-card strong.empty-value { color: #cdb58e; font-size: 18px; }
.metric-card p { margin: 8px 0 0; color: #d6c19d; font-size: 12px; line-height: 1.6; }
.metric-card em { font-style: normal; margin-left: 4px; color: #ffda85; }
.metric-card em.up { color: #8fd694; }
.metric-card em.down { color: #ff9b7a; }
.recent-change { grid-column: 1 / -1; margin: 0; padding: 9px 12px; border-left: 3px solid #e0a84f; background: rgba(232, 184, 91, .1); color: #f5dfb8; font-size: 13px; line-height: 1.6; }
@media (max-width: 760px) { .home-metrics { grid-template-columns: 1fr; } }
</style>

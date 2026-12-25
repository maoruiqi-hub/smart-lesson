<template>
  <section class="home-metrics" data-testid="home-metrics">
    <article class="metric-card">
      <span class="metric-label">课程掌握进度</span>
      <template v-if="progress?.total">
        <strong>{{ progress.mastered }}<small>/{{ progress.total }}</small></strong>
        <p>练过 {{ progress.evidenced }}/{{ progress.total }} · 未评估 {{ progress.unknown }}</p>
      </template>
      <template v-else>
        <strong class="empty-value">{{ progress ? '尚未发布' : '暂未获取' }}</strong>
        <p>{{ progress ? '老师还没有发布知识点。' : '稍后再看学习进度。' }}</p>
      </template>
    </article>

    <article class="metric-card">
      <span class="metric-label">最近成绩变化</span>
      <template v-if="trend.validCount">
        <strong>{{ latestScore ?? '—' }}<small>%</small></strong>
        <p v-if="trend.hasLine">
          最近 {{ trend.validCount }} 次已发布成绩
          <em :class="trend.delta > 0 ? 'up' : trend.delta < 0 ? 'down' : ''">
            {{ trend.delta > 0 ? '+' : '' }}{{ trend.delta }}
          </em>
        </p>
        <p v-else>再有一次成绩就能看到变化了。</p>
      </template>
      <template v-else>
        <strong class="empty-value">暂无成绩</strong>
        <p>老师发布成绩后，就能在这里看到。</p>
      </template>
    </article>

    <article class="metric-card">
      <span class="metric-label">任务完成</span>
      <template v-if="counts?.total">
        <strong>{{ counts.done }}<small>/{{ counts.total }}</small></strong>
        <p>{{ counts.subtitle }}</p>
      </template>
      <template v-else>
        <strong class="empty-value">{{ counts ? '暂无任务' : '暂未获取' }}</strong>
        <p>{{ counts ? '这门课还没有布置任务。' : '稍后再看课程任务。' }}</p>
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
const latestScore = computed(() => [...trend.value.points].reverse().find(p => p.scorePct != null)?.scorePct)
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

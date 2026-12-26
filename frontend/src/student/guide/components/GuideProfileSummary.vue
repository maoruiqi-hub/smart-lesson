<template>
  <section class="profile-summary" data-testid="profile-summary">
    <header>
      <div>
        <p class="kicker">本课程</p>
        <h3>我的足迹</h3>
      </div>
      <el-tag v-if="title" type="warning" effect="plain">{{ title }}</el-tag>
    </header>
    <ul class="milestones">
      <li v-if="progress?.evidenced">练过 <b>{{ progress.evidenced }}</b> 个知识点，已掌握 <b>{{ progress.mastered }}</b> 个</li>
      <li v-if="taskCounts?.done">完成 <b>{{ taskCounts.done }}</b> 项课程任务</li>
      <li v-if="latestRun?.battle">第 {{ latestRun.section || 1 }} 章 · {{ runLabel }}</li>
      <li v-if="!progress?.evidenced && !taskCounts?.done && !latestRun?.battle">完成一次练习或课程任务后，就能在这里看到记录。</li>
    </ul>
    <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false" />
    <div class="summary-grid">
      <article>
        <h4>历史徽章</h4>
        <div v-if="achievements.length" class="achievement-list">
          <span v-for="item in achievements" :key="item.id || item.name" class="achievement-chip">
            {{ item.name }}
          </span>
        </div>
        <p v-else class="empty">暂无历史徽章</p>
      </article>
      <article>
        <h4>历史奖励</h4>
        <ul v-if="growthHistory.length" class="growth-list">
          <li v-for="(item, index) in growthHistory.slice(0, 8)" :key="index">
            <span>{{ item.type === 'exp' ? '经验' : '金币' }} {{ item.amount > 0 ? '+' : '' }}{{ item.amount }}</span>
            <small>{{ sourceLabel(item.source) }} · {{ item.createdAt ? formatTime(item.createdAt) : '' }}</small>
          </li>
        </ul>
        <p v-else class="empty">暂无历史奖励</p>
      </article>
    </div>
    <p class="footnote">称号和历史奖励会保留。每次重新登塔，金币和背包都会重新计算。</p>
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { getAchievements, getGrowthHistory, getTitle } from '../../../api/profile'

const props = defineProps({
  progress: Object,
  taskCounts: Object,
  latestRun: Object,
  studentNo: { type: [String, Number], default: '' },
  courseCode: { type: [String, Number], default: '' }
})

const runLabel = computed(() => ({ completed: '已登顶', failed: '本局结束', active: '登塔中' }[props.latestRun?.status] || '已有登塔记录'))
const title = ref('')
const achievements = ref([])
const growthHistory = ref([])
const error = ref('')
let seq = 0

const sourceLabel = src => ({
  quiz: '测验', boss: '综合测验', default: '答题', task_complete: '任务完成',
  exam_pass: '考试通过', streak: '连续学习'
}[src] || '课程学习')
const formatTime = value => {
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? String(value) : d.toLocaleDateString()
}

const load = async () => {
  const token = ++seq
  title.value = ''
  growthHistory.value = []
  achievements.value = []
  if (!props.studentNo || !props.courseCode) return
  error.value = ''
  const results = await Promise.allSettled([
    getTitle(props.studentNo, props.courseCode),
    getAchievements(props.studentNo, props.courseCode),
    getGrowthHistory(props.studentNo, props.courseCode)
  ])
  if (token !== seq) return
  const [titleRes, achRes, growthRes] = results
  if (titleRes.status === 'fulfilled' && titleRes.value?.data?.code === 200) title.value = titleRes.value.data.data || ''
  if (achRes.status === 'fulfilled' && achRes.value?.data?.code === 200) achievements.value = achRes.value.data.data || []
  if (growthRes.status === 'fulfilled' && growthRes.value?.data?.code === 200) growthHistory.value = growthRes.value.data.data || []
  if (results.some(r => r.status === 'rejected' || r.value?.data?.code !== 200)) error.value = '部分成长档案暂不可用'
}

watch(() => [props.studentNo, props.courseCode], load)
onMounted(load)
</script>

<style scoped>
.milestones {margin:20px 0;display:flex;gap:14px 28px;padding:0 0 20px;border-bottom:1px solid #d3b47a40;flex-wrap:wrap;color:#f7ebd7;list-style:none;line-height:1.8}
.milestones b {color:#edca88;font-size:19px}
.footnote {font-size:13px;color:#c8b89f;margin:20px 0 0;line-height:1.7}
.profile-summary { padding: 16px 18px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 9px; background: rgba(25, 16, 14, .78); }
header { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.kicker { margin: 0 0 5px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h3 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 20px; }
h4 { margin: 0 0 8px; color: #f5dfb8; font-size: 14px; }
.summary-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; margin-top: 12px; }
.achievement-list { display: flex; flex-wrap: wrap; gap: 7px; }
.achievement-chip { display: inline-flex; align-items: center; gap: 5px; padding: 5px 9px; border-radius: 999px; background: rgba(232, 184, 91, .12); color: #f5dfb8; font-size: 12px; }
.growth-list { list-style: none; display: grid; gap: 6px; margin: 0; padding: 0; }
.growth-list li { display: flex; justify-content: space-between; gap: 8px; padding: 6px 8px; border-radius: 6px; background: rgba(255, 255, 255, .04); color: #f5dfb8; font-size: 12px; }
.growth-list small { color: #bda883; }
.empty { margin: 0; color: #bda883; font-size: 13px; }
</style>

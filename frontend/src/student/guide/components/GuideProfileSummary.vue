<template>
  <section class="profile-summary" data-testid="profile-summary">
    <header>
      <div>
        <p class="kicker">GROWTH · 成长档案</p>
        <h3>称号、成就与成长记录</h3>
      </div>
      <el-tag v-if="title" type="warning" effect="plain">{{ title }}</el-tag>
    </header>
    <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false" />
    <div class="summary-grid">
      <article>
        <h4>我的成就</h4>
        <div v-if="achievements.length" class="achievement-list">
          <span v-for="item in achievements" :key="item.id || item.name" class="achievement-chip">
            <b>{{ badgeIcon(item.name) }}</b>{{ item.name }}
          </span>
        </div>
        <p v-else class="empty">暂无成就</p>
      </article>
      <article>
        <h4>成长记录</h4>
        <ul v-if="growthHistory.length" class="growth-list">
          <li v-for="(item, index) in growthHistory.slice(0, 8)" :key="index">
            <span>{{ item.type === 'exp' ? '经验' : '金币' }} {{ item.amount > 0 ? '+' : '' }}{{ item.amount }}</span>
            <small>{{ sourceLabel(item.source) }} · {{ item.createdAt ? formatTime(item.createdAt) : '' }}</small>
          </li>
        </ul>
        <p v-else class="empty">暂无成长记录</p>
      </article>
    </div>
  </section>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { getAchievements, getGrowthHistory, getTitle } from '../../../api/profile'

const props = defineProps({
  studentNo: { type: [String, Number], default: '' },
  courseCode: { type: [String, Number], default: '' }
})

const title = ref('')
const achievements = ref([])
const growthHistory = ref([])
const error = ref('')
let seq = 0

const badgeIcon = name => ({
  '连击王': '🔥', '完美主义': '💎', '速通者': '🏃', 'Pythonic': '🐍',
  'Debug之眼': '🔍', '夜枭': '🦉', '助人者': '🤝'
}[name] || '🏆')
const sourceLabel = src => ({
  quiz: '测验', boss: '综合测验', default: '答题', task_complete: '任务完成',
  exam_pass: '考试通过', streak: '连续学习'
}[src] || src || '学习')
const formatTime = value => {
  const d = new Date(value)
  return Number.isNaN(d.getTime()) ? String(value) : d.toLocaleDateString()
}

const load = async () => {
  if (!props.studentNo || !props.courseCode) return
  const token = ++seq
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
  if (results.some(r => r.status === 'rejected')) error.value = '部分成长档案暂不可用'
}

watch(() => [props.studentNo, props.courseCode], load)
onMounted(load)
</script>

<style scoped>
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

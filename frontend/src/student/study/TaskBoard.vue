<template>
  <StudyShell :course="course" :title="mistakes ? '错题本' : '课程任务'" :error="error" @retry="load">
    <template #summary
      ><div class="st-stat" v-if="!mistakes && !loading && !error && items.length">
        已交或完成 <strong>{{ finished }} / {{ items.length }}</strong>
        <div class="meter"><i :style="{ width: progress(finished, items.length) + '%' }" /></div></div
    ></template>
    <WrongBook v-if="mistakes" :course="course" />
    <div v-else class="st-stack">
      <div class="field-banner">
        <h2>
          {{
            loading
              ? '正在读取任务'
              : error
              ? '任务暂不可用'
              : urgent.length
              ? '有 ' + urgent.length + ' 项任务将在 48 小时内截止'
              : items.length === finished && items.length
              ? '本课任务已全部完成'
              : !items.length ? '本课暂时没有任务' : '本课还有 ' + (items.length - finished) + ' 项未完成'
          }}
        </h2>
        <p v-if="urgent.length">
          请优先处理「{{ visibleUrgent.taskName || visibleUrgent.taskType }}」，截止时间
          {{ dateLabel(visibleUrgent.deadline) }}。
        </p>
        <p v-else>当任务关联的知识点都已掌握（85% 及以上），它会自动移出待办。已有提交和退回修改记录保留。</p>
      </div>
      <div v-if="items.length" class="filters" aria-label="筛选任务">
        <button
          v-for="s in filters"
          :key="s"
          :aria-pressed="filter === s"
          :class="{ chosen: filter === s }"
          @click="filter = s"
        >
          {{ s==='todo' ? '待处理' : labels[s] || '全部' }}　{{ items.filter(t => matches(t, s)).length }}
        </button>
      </div>
      <p v-if="loading">正在读取任务…</p>
      <p v-else-if="items.length && !visible.length && !error" class="st-panel">{{ filter==='todo' ? '没有待处理的任务。' : '当前分类没有任务。' }} <button v-if="items.length && filter!=='all'" @click="filter='all'">查看全部任务</button></p>
      <article
        v-for="t in visible"
        :key="t.taskNo"
        class="st-panel mission"
        :class="{ urgent: dueSoon(t, now) }"
      >
        <span class="badge-icon" :data-kind="taskIcon(t)"><Icon :name="taskIcon(t)" /></span>
        <div class="mission-body">
          <div class="st-row">
            <h3>
              <router-link :to="taskLink(route, t.taskNo, filter)">{{
                t.taskName || t.description || t.taskType
              }}</router-link>
            </h3>
            <span :class="['st-tag', t.state]">{{ labels[t.state] }}</span>
            <span v-if="dueSoon(t, now)" class="st-tag weak">即将截止</span>
            <strong v-if="t.state === 'graded' && t.records[0]?.score != null"
              >得分 {{ t.records[0].score }} 分</strong
            >
          </div>
          <div class="st-row muted">
            <span>{{ typeName(t.taskType) }}</span
            ><span>{{ t.automatic ? '按学习记录完成' : '满分 ' + (t.score ?? '待定') + ' 分' }}</span>
            <span v-if="!t.automatic">已提交 {{ t.attempts }} / {{ t.maxAttempts }} 次</span>
            <span><Icon name="clock" /> {{ t.deadline ? '截止 ' + dateLabel(t.deadline) : '不限时' }}</span>
          </div>
          <div v-if="!done(t) && reason(t)" class="end-note">{{ reason(t) }}</div>
          <p v-if="t.state === 'returned' && t.records[0]?.feedback">退回意见　{{ t.records[0].feedback }}</p>
        </div>
        <router-link
          :class="!done(t) && (t.canSubmit || (t.automatic && t.material)) ? 'primary' : 'secondary'"
          :to="taskLink(route, t.taskNo, filter)"
        >
          {{
            done(t)
              ? t.automatic
                ? '回看材料'
                : '查看记录'
              : t.state === 'returned' && t.canSubmit
              ? '按反馈修改'
              : '查看任务'
          }}
          <Icon name="arrow" />
        </router-link>
      </article>
    </div>
  </StudyShell>
</template>
<script setup>
import Icon from './TrailIcon.vue'
import { taskIcon, dateLabel, dueSoon, progress } from './presentation'
import { computed, onMounted, ref, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import StudyShell from './StudyShell.vue'
import WrongBook from '../../views/WrongBook.vue'
import { taskList, labels, taskLink, done, typeName, reason } from './api'
const route = useRoute(),
  course = route.params.courseCode
const filters = ['todo', 'returned', 'submitted', 'graded', 'completed', 'all']
const matches = (task, state) => state === 'all' || (state === 'todo' ? !done(task) : task.state === state)
const router = useRouter()
const filter = computed({
  get: () => filters.includes(route.query.state) ? route.query.state : 'todo',
  set: state => router.replace({ query: { ...route.query, state } })
})
const
  items = ref([]),
  error = ref(''),
  loading = ref(false)
const mistakes = computed(() => route.query.tab === 'mistakes')
const now = ref(Date.now())
const clock = setInterval(() => (now.value = Date.now()), 30000)
onBeforeUnmount(() => clearInterval(clock))
const finished = computed(() => items.value.filter(done).length)
const priority = (t) =>
  dueSoon(t, now.value)
    ? 0
    : t.state === 'returned' && t.canSubmit
    ? 1
    : done(t)
    ? 3
    : t.canSubmit || t.automatic
    ? 2
    : 4
const urgent = computed(() => items.value.filter((t) => dueSoon(t, now.value)))
const visibleUrgent = computed(
  () => [...urgent.value].sort((a, b) => Date.parse(a.deadline) - Date.parse(b.deadline))[0]
)
const visible = computed(() =>
  items.value
    .filter((t) => matches(t, filter.value))
    .sort(
      (a, b) =>
        priority(a) - priority(b) ||
        (Date.parse(a.deadline) || Infinity) - (Date.parse(b.deadline) || Infinity) ||
        String(a.taskNo).localeCompare(String(b.taskNo),'zh-CN',{numeric:true})
    )
)
async function load() {
  error.value = ''
  loading.value = true
  try {
    items.value = await taskList(course)
    if (filter.value === 'todo' && items.value.every(done)) filter.value = 'all'
  } catch (e) {
    error.value = e.message
    items.value = []
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.mission {
  display: flex;
  gap: 18px;
  align-items: center;
  padding: 21px 26px;
}
.mission.urgent {
  border-left: 4px solid #c47427;
}
.mission-body {
  flex: 1;
  display: grid;
  gap: 7px;
}
.mission h3 {
  font-size: 18px;
}
.mission .end-note {
  color: #984a0d;
  font-size: 13px;
}
@media (max-width: 680px) {
  .mission {
    padding: 16px;
    flex-wrap: wrap;
    gap: 12px;
    align-items: start;
  }
  .mission > a {
    width: 100%;
  }
  .mission .muted {
    font-size: 12px;
  }
}
</style>

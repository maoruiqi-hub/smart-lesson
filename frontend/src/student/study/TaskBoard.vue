<template>
  <StudyShell :course="course" title="课程任务" :error="error" @retry="load">
    <div class="st-stack">
      <div class="st-row spread">
        <div class="st-actions">
          <button :class="{ chosen: !mistakes }" @click="tab(false)">我的任务</button>
          <button :class="{ chosen: mistakes }" @click="tab(true)">错题本</button>
        </div>
        <strong>已交或完成 {{ items.filter(done).length }} / {{ items.length }}</strong>
      </div>
      <WrongBook v-if="mistakes" :course="course" />
      <template v-else>
        <div class="st-row">
          <button v-for="s in filters" :key="s" :class="{ chosen: filter === s }" @click="filter = s">
            {{ labels[s] || '全部' }} {{ s ? items.filter((t) => t.state === s).length : items.length }}
          </button>
        </div>
        <p v-if="loading">正在读取任务…</p>
        <p v-else-if="!visible.length && !error" class="st-panel">暂无符合条件的任务。</p>
        <article v-for="t in visible" :key="t.taskNo" class="st-panel">
          <div class="st-row spread">
            <h2>
              <router-link :to="taskLink(route, t.taskNo)">{{
                t.taskName || t.description || t.taskType
              }}</router-link>
            </h2>
            <span :class="['st-tag', t.state]">{{ labels[t.state] }}</span>
          </div>
          <p class="muted">
            {{ typeName(t.taskType) }}　{{
              t.deadline ? '截止 ' + new Date(t.deadline).toLocaleString() : '不限时'
            }}　{{ t.automatic ? '按学习记录完成' : '满分 ' + (t.score ?? '待定') + ' 分' }}
          </p>
          <p v-if="t.state === 'returned'">{{ t.records[0]?.feedback }}</p>
          <div class="st-row spread">
            <small>{{
              reason(t) ||
              (t.automatic ? '学习进度自动保存' : '已提交 ' + t.attempts + ' / ' + t.maxAttempts + ' 次')
            }}</small>
            <router-link :to="taskLink(route, t.taskNo)"
              >{{
                done(t) ? '查看记录' : t.state === 'returned' && t.canSubmit ? '按反馈修改' : '查看任务'
              }}
              →</router-link
            >
          </div>
        </article>
      </template>
    </div>
  </StudyShell>
</template>
<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import StudyShell from './StudyShell.vue'
import WrongBook from '../../views/WrongBook.vue'
import { taskList, labels, taskLink, done, typeName, reason } from './api'
const route = useRoute(),
  router = useRouter(),
  course = route.params.courseCode
const filters = ['', 'pending', 'returned', 'submitted', 'graded', 'completed']
const filter = ref(filters.includes(route.query.state) ? route.query.state : ''),
  items = ref([]),
  error = ref(''),
  loading = ref(false)
const mistakes = computed(() => route.query.tab === 'mistakes')
const visible = computed(() => items.value.filter((t) => !filter.value || filter.value === t.state))
function tab(show) {
  router.replace({
    name: 'TaskList',
    params: { courseCode: course },
    query: { ...route.query, tab: show ? 'mistakes' : undefined },
  })
}
async function load() {
  error.value = ''
  loading.value = true
  try {
    items.value = await taskList(course)
  } catch (e) {
    error.value = e.message
    items.value = []
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

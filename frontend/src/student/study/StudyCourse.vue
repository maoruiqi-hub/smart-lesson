<template>
  <StudyShell :course="course" title="课程内容" :error="error" @retry="load">
    <div class="st-stack">
      <PersonalPath v-if="!busy" :data="data" :history="history" />
      <div class="st-row spread">
        <strong v-if="data?.nodes.length"
          >已掌握 {{ data.nodes.filter((p) => p.state === 'mastered').length }} /
          {{ data.nodes.length }} 个知识点</strong
        >
        <strong v-else>{{ busy ? '正在读取本课进度…' : '暂时没有知识点进度' }}</strong>
        <router-link
          class="secondary"
          :to="{ name: 'KnowledgeGraph', params: { code: course }, query: context(route) }"
          >进入知识图谱 ›</router-link
        >
      </div>
      <div class="st-grid">
        <article class="st-panel st-stack">
          <div class="st-row spread">
            <h2>课时目录</h2>
            <router-link :to="{ name: 'CourseResources', params: { code: course }, query: context(route, { kpId: undefined }) }"
              >全部资源 →</router-link
            >
          </div>
          <small v-if="!lessons.length">{{ busy ? '正在读取课时…' : '暂未发布课时' }}</small>
          <div v-for="(item, i) in lessons" :key="item.lessonNo" class="st-line">
            <router-link
              :to="{
                name: 'LessonDetail',
                params: { lessonNo: item.lessonNo },
                query: context(route, { kpId: undefined }),
              }"
            >
              <span class="st-tag">{{ String(i + 1).padStart(2, '0') }}</span
              >　{{ item.lessonTitle || '未命名课时' }}
            </router-link>
            <div
              v-for="{ point, clip } in units.get(String(item.lessonNo))"
              :key="point.kpId"
              class="lesson-topic"
            >
              <router-link :to="pointLink(route, point.kpId)">{{ point.name }}</router-link>
              <div class="meter" aria-hidden="true"><i :style="{ width: (point.mastery || 0) + '%' }" /></div>
              <span :class="['st-tag', point.state]"
                >{{ states[point.state] }}{{ point.mastery == null ? '' : ' · ' + point.mastery + '%' }}</span
              >
              <router-link v-if="clip" :to="materialLink(route, clip.video, point.kpId)" class="lesson-clip">
                <Icon name="play" /> {{ segmentText(clip.segment) }}
              </router-link>
              <router-link v-else :to="pointLink(route, point.kpId)">查看讲解 ›</router-link>
            </div>
            <p v-if="item.description" class="muted">{{ item.description }}</p>
          </div>
        </article>
        <article class="st-panel st-stack">
          <h3><Icon name="task" />我的课程任务</h3>
          <small>已掌握的内容自动跳过，退回修改与提交记录保留。</small>
          <small v-if="!tasks.length">{{ busy ? '正在读取任务…' : '暂无可用任务' }}</small>
          <router-link
            v-for="t in pending"
            :key="t.taskNo"
            class="st-row spread"
            :to="taskLink(route, t.taskNo)"
            >{{ t.taskName || t.taskType }}
            <span :class="['st-tag', t.state]">{{ labels[t.state] }}</span></router-link
          >
          <details v-if="completed.length">
            <summary>已交与已完成 · {{ completed.length }} 项</summary>
            <router-link
              v-for="t in completed"
              :key="t.taskNo"
              class="st-row spread"
              :to="taskLink(route, t.taskNo)"
            >
              {{ t.taskName || t.taskType }} <span :class="['st-tag', t.state]">{{ labels[t.state] }}</span>
            </router-link>
          </details>
          <router-link
            class="primary"
            :to="{ name: 'TaskList', params: { courseCode: course }, query: context(route) }"
            >查看课程任务</router-link
          >
        </article>
      </div>
    </div>
  </StudyShell>
</template>
<script setup>
import { ref, onMounted, computed } from 'vue'
import { useRoute } from 'vue-router'
import { getCourseLessons } from '../../api'
import PersonalPath from './PersonalPath.vue'
import { mistakeHistory, clipFor } from './personal'
import { segmentText } from './presentation'
import {
  snapshot,
  taskList,
  pointLink,
  states,
  done,
  materialLink,
  taskLink,
  unwrap,
  labels,
  context,
} from './api'
import StudyShell from './StudyShell.vue'
import Icon from './TrailIcon.vue'
const route = useRoute()
const course = route.params.code
const data = ref(),
  history = ref({ rows: [] })
const busy = ref(false),
  error = ref(''),
  lessons = ref([]),
  tasks = ref([])
const pending = computed(() => tasks.value.filter((t) => !done(t)))
const completed = computed(() => tasks.value.filter(done))
const units = computed(() => {
  const groups = new Map()
  for (const point of data.value?.nodes || []) {
    if (point.lessonNo == null) continue
    const key = String(point.lessonNo)
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push({
      point,
      clip: clipFor(
        data.value.resources.filter((r) => r.kind === 'lesson' && r.id === key),
        point.kpId
      ),
    })
  }
  return groups
})
async function load() {
  busy.value = true
  const [a, b, h] = await Promise.allSettled([
    unwrap(getCourseLessons(course)),
    snapshot(course),
    mistakeHistory(course),
  ])
  data.value = b.value
  history.value = h.value || { rows: [], partial: true }
  lessons.value = a.value || []
  tasks.value = b.value?.tasks || []
  let taskError = ''
  if (!b.value || b.value.unavailable.includes('tasks')) {
    tasks.value = await taskList(course).catch(() => {
      taskError = '任务暂不可用'
      return []
    })
  }
  error.value = [a.reason?.message, b.reason?.message, taskError].filter(Boolean).join('。')
  busy.value = false
}
onMounted(load)
</script>

<style scoped>
.lesson-topic {
  display: grid;
  grid-template-columns: minmax(82px, 1fr) 1.4fr 130px 155px;
  align-items: center;
  gap: 14px;
  margin-top: 15px;
  padding: 15px 16px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fffcf4ae;
}
.lesson-topic .st-tag {
  justify-self: start;
}
.lesson-topic a:last-child {
  justify-self: end;
}
.lesson-clip {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}
details summary {
  cursor: pointer;
  font-weight: bold;
}
details a {
  margin-top: 12px;
}
@media (max-width: 1150px) {
  .lesson-topic {
    grid-template-columns: 1fr 1fr;
    gap: 10px;
    padding: 12px;
  }
  .lesson-topic .meter {
    width: 100%;
  }
  .lesson-topic .st-tag {
    font-size: 12px;
  }
  .lesson-clip {
    font-size: 12px;
  }
}
</style>

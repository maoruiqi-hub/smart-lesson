<template>
  <StudyShell :course="course" title="课程概览" :error="error" @retry="load">
    <div class="st-stack">
      <div class="field-banner">
        <h2>探索课程知识地图</h2>
        <p>从一个知识点开始，查看先修关系，挑选合适的材料和专项练习。</p>
        <router-link
          class="secondary"
          :to="{ name: 'KnowledgeGraph', params: { code: course }, query: context(route) }"
          >进入知识地图 <Icon name="arrow"
        /></router-link>
      </div>
      <div class="st-grid">
        <article class="st-panel st-stack">
          <div class="st-row spread">
            <h2>课时目录</h2>
            <router-link :to="{ name: 'CourseResources', params: { code: course }, query: context(route) }"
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
            <p v-if="item.description" class="muted">{{ item.description }}</p>
          </div>
        </article>
        <article class="st-panel st-stack">
          <h3><Icon name="task" />学习任务</h3>
          <small v-if="!tasks.length">{{ busy ? '正在读取任务…' : '暂无可用任务' }}</small>
          <router-link
            v-for="t in tasks"
            :key="t.taskNo"
            class="st-row spread"
            :to="taskLink(route, t.taskNo)"
            >{{ t.taskName || t.taskType }}
            <span :class="['st-tag', t.state]">{{ labels[t.state] }}</span></router-link
          >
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
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { getCourseLessons } from '../../api'
import { taskList, taskLink, unwrap, labels, context } from './api'
import StudyShell from './StudyShell.vue'
import Icon from './TrailIcon.vue'
const route = useRoute()
const course = route.params.code
const busy = ref(false),
  error = ref(''),
  lessons = ref([]),
  tasks = ref([])
async function load() {
  busy.value = true
  const [a, b] = await Promise.allSettled([unwrap(getCourseLessons(course)), taskList(course)])
  lessons.value = a.value || []
  tasks.value = b.value || []
  error.value = [a.reason?.message, b.reason?.message].filter(Boolean).join('。')
  busy.value = false
}
onMounted(load)
</script>
<style scoped>
.field-banner a {
  margin-top: 14px;
}
</style>

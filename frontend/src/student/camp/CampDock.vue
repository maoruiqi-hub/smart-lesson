<template>
  <div class="ember dock-wrap" :class="{ pinned }">
    <nav class="dock" aria-label="学生导航">
      <router-link
        v-for="([key, label], i) in links"
        :key="key"
        :class="{ active: active === key }"
        :aria-current="active === key ? 'page' : undefined"
        :to="location(key)"
      >
        <Stamp :id="i" />{{ label }}
      </router-link>
    </nav>
  </div>
</template>
<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { destination } from '../tower/navigation'
import { getCourseId } from '../../utils/authContext'
import Stamp from './Stamp.vue'
import './ember.css'
const props = defineProps({ pinned: Boolean, context: Object })
const route = useRoute(),
  courseId = computed(() => props.context?.courseId || getCourseId(route))
function location(key) {
  const ctx = ['graph', 'resources'].includes(key) ? props.context : {}
  const target = destination(key, { courseId: courseId.value, from: key, ...ctx })
  if (ctx?.kpId) target.query.kpId = ctx.kpId
  return target
}
const links = [
  ['home', '营地'],
  ['graph', '知识图谱'],
  ['tasks', '课程任务'],
  ['resources', '资源中心'],
  ['mistakes', '错题本'],
  ['progress', '成长档案'],
]
const active = computed(() => {
  if (route.name === 'DataCenter') return route.query.tab ? 'progress' : 'home'
  if (route.query.tab === 'mistakes') return 'mistakes'
  if (['TaskList', 'TaskDetail', 'TaskSubmit', 'QuizTake'].includes(route.name)) return 'tasks'
  if (['KnowledgeGraph', 'KnowledgePointDetail'].includes(route.name)) return 'graph'
  if (['LessonDetail', 'CourseResources', 'CourseResourcePreview'].includes(route.name)) return 'resources'
  return ''
})
</script>

<template>
  <div class="study">
    <header class="trail-bar">
      <div class="trail-width">
        <div class="trail-brand"><Icon name="compass" />学习向导</div>
        <nav v-if="code" aria-label="学习导航">
          <router-link v-for="item in links" :key="item.label" :class="{ active: item.active }" :to="item.to">
            <Icon :name="item.icon" />{{ item.label }}
          </router-link>
        </nav>
        <router-link v-if="code" class="tower-return" :to="{ name: 'TowerMap', query: ctx }"
          ><Icon name="tower" />{{ ctx.runId ? '回到原关' : '前往塔图' }}<Icon name="arrow"
        /></router-link>
      </div>
    </header>
    <div class="trail-width trail-body">
      <div class="trail-heading">
        <div class="st-row">
          <h1>{{ title }}</h1>
          <router-link
            v-if="code"
            :to="{ name: 'CourseDetail', params: { code }, query: ctx }"
            class="trail-course"
            ><Icon name="book" /> {{ courseName || '课程 ' + code }}</router-link
          >
        </div>
        <slot name="summary" />
      </div>
      <div v-if="error" class="st-alert" role="alert">
        {{ error }} <button @click="$emit('retry')">重新加载</button>
      </div>
      <slot />
    </div>
  </div>
</template>
<script setup>
import { computed, ref, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { getCourseByCode } from '../../api'
import { context, unwrap } from './api'
import Icon from './TrailIcon.vue'
import './study.css'
const props = defineProps({ title: String, course: String, error: String, point: String })
defineEmits(['retry'])
const route = useRoute()
const code = computed(() => props.course || context(route).courseId)
const ctx = computed(() =>
  context(route, { courseId: code.value, kpId: props.point === undefined ? route.query.kpId : props.point })
)
onMounted(() => {
  if (!route.hash && window.scrollY > 0) window.scrollTo(0, 0)
})
const courseName = ref('')
watch(
  code,
  async (c) => {
    courseName.value = ''
    if (!c) return
    try {
      const data = await unwrap(getCourseByCode(c))
      if (code.value === c) courseName.value = data?.courseName || ''
    } catch {
      /* Navigation remains available when course metadata is offline. */
    }
  },
  { immediate: true }
)
const links = computed(() => {
  const c = code.value,
    query = ctx.value,
    n = route.name
  const tasks = { name: 'TaskList', params: { courseCode: c }, query }
  return [
    {
      icon: 'map',
      label: '知识地图',
      to: { name: 'KnowledgeGraph', params: { code: c }, query },
      active: ['KnowledgeGraph', 'KnowledgePointDetail'].includes(n),
    },
    {
      icon: 'task',
      label: '课程任务',
      to: tasks,
      active:
        ['TaskList', 'TaskDetail', 'TaskSubmit', 'QuizTake'].includes(n) && route.query.tab !== 'mistakes',
    },
    {
      icon: 'box',
      label: '资源中心',
      to: { name: 'CourseResources', params: { code: c }, query },
      active: ['CourseResources', 'CourseResourcePreview', 'LessonDetail'].includes(n),
    },
    {
      icon: 'book',
      label: '错题本',
      to: { ...tasks, query: { ...query, tab: 'mistakes' } },
      active: route.query.tab === 'mistakes',
    },
    { icon: 'home', label: '学习首页', to: { name: 'DataCenter', query } },
  ]
})
</script>

<template>
  <div class="study">
    <header class="st-head">
      <div>
        <small>学习向导　/　课程 {{ code }}</small>
        <h1>{{ title }}</h1>
      </div>
      <nav v-if="code">
        <router-link v-for="link in links" :key="link.name" :to="link">{{ link.label }}</router-link>
      </nav>
    </header>
    <div v-if="error" class="st-alert" role="alert">
      {{ error }} <button @click="$emit('retry')">重新加载</button>
    </div>
    <slot />
  </div>
</template>
<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { context } from './api'
import './study.css'
const props = defineProps({ title: String, course: String, error: String })
defineEmits(['retry'])
const route = useRoute()
const code = computed(() => props.course || context(route).courseId)
const links = computed(() => {
  const c = code.value,
    query = context(route, { courseId: c, kpId: undefined })
  return [
    { name: 'KnowledgeGraph', params: { code: c }, label: '知识地图', query },
    { name: 'TaskList', params: { courseCode: c }, label: '课程任务', query },
    { name: 'CourseResources', params: { code: c }, label: '资源中心', query },
    { name: 'DataCenter', query, label: '学习首页' },
    { name: 'TowerMap', query: context(route, { courseId: c }), label: query.runId ? '回到原关' : '塔图' },
  ]
})
</script>

<template>
  <div class="study">
    <header class="trail-bar">
      <div class="trail-width">
        <button type="button" class="trail-brand" @click="studyBack(router, route, code)"><Icon name="back"/>返回</button>
      </div>
    </header>
    <div class="trail-width trail-body">
      <div class="trail-heading">
        <div class="st-row">
          <h1>{{ title }}</h1>
          <span v-if="code" class="trail-course"><Icon name="book" /> {{ courseName || '课程 ' + code }}</span>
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
import { computed, ref, watch } from 'vue'
import { studyBack } from './studyBack'
import { useRouter, useRoute } from 'vue-router'
import { getCourseByCode } from '../../api'
import { context, unwrap } from './api'
import Icon from './TrailIcon.vue'
import './study.css'
const props = defineProps({ title: String, course: String, error: String })
defineEmits(['retry'])
const route = useRoute()
const code = computed(() => props.course || context(route).courseId)
const router = useRouter()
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
</script>

<style scoped>
.study button.trail-brand { background: none; border: 0; padding: 6px 0; color: inherit; cursor: pointer }
</style>

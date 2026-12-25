<template>
  <div class="study">
    <header class="trail-bar">
      <div class="trail-width">
        <router-link class="trail-brand" :to="{name:'DataCenter',query:{courseId:code}}"><Icon name="home"/>星火营地</router-link>
        <nav v-if="code" class="trail-nav">
          <router-link :to="{name:'CourseDetail',params:{code},query:ctx}">课程内容</router-link>
          <router-link :to="{name:'Bounties',params:{code},query:{courseId:code}}"><Icon name="sword"/> 限时悬赏</router-link>
        </nav>
        <router-link v-if="code && ctx.from==='grades' && !ctx.reportId" class="tower-return" :to="{name:'DataCenter',query:{courseId:code,tab:'grades',taskNo:ctx.gradeTaskNo || route.params.taskNo}}">返回课程成绩 <Icon name="arrow"/></router-link>
        <router-link v-else-if="code && ctx.from==='ability-radar' && !ctx.reportId" class="tower-return" :to="{name:'DataCenter',query:{courseId:code,tab:'ability',abilityId:ctx.abilityId}}">返回能力雷达 <Icon name="arrow"/></router-link>
        <router-link v-else-if="code && ctx.from==='progress' && !ctx.reportId" class="tower-return" :to="{name:'DataCenter',query:{courseId:code,tab:'progress'}}">返回学习进度 <Icon name="arrow"/></router-link>
        <router-link v-else-if="code" class="tower-return" :to="{ name: 'TowerMap', query: ctx }"
          ><Icon name="tower" />{{ ctx.reportId ? '返回战报' : ctx.runId ? '回到原关' : '前往塔图' }}<Icon name="arrow"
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
  <CampDock v-if="code" :context="ctx" pinned/>
</template>
<script setup>
import { computed, ref, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { getCourseByCode } from '../../api'
import { context, unwrap } from './api'
import Icon from './TrailIcon.vue'
import CampDock from '../camp/CampDock.vue'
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
</script>

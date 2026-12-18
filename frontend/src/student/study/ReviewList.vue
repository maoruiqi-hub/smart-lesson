<template>
  <section class="st-stack">
    <div class="st-row">
      <button
        v-for="s in ['全部', '正式测验', '塔内挑战', '专项练习']"
        :key="s"
        :class="{ chosen: source === s }"
        @click="source = s"
      >
        {{ s }}
      </button>
      <input class="st-input" v-model.trim="search" placeholder="查找题干或知识点" aria-label="搜索错题" />
    </div>
    <p v-if="error" class="st-alert">{{ error }} <button @click="load">重试</button></p>
    <p v-if="loading">正在整理本课错题…</p>
    <p v-else-if="!visible.length" class="st-panel">此范围内暂无错题</p>
    <article v-for="item in visible" :key="item.key" class="st-panel">
      <div class="st-row">
        <span class="st-tag">{{ item.source }}</span
        ><small>{{ item.knowledgePointName }}　{{ item.createTime }}</small>
      </div>
      <h3>{{ item.stem || '原题已下架' }}</h3>
      <p>我的作答　{{ item.studentAnswer || '未作答' }}</p>
      <div class="st-actions" v-if="item.knowledgePointId">
        <router-link :to="pointLink(route, String(item.knowledgePointId))">查看知识点与讲解</router-link>
        <router-link :to="pointLink(route, String(item.knowledgePointId), true)">同点变式练习</router-link>
      </div>
      <small v-else>此题尚未关联知识点</small>
    </article>
  </section>
</template>
<script setup>
import { onMounted, ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import { getStudentWrongQuestions } from '../../api'
import { getStudentId } from '../../utils/authContext'
import { practiceErrors, pointLink, unwrap } from './api'
const props = defineProps({ course: String })
const current = useRoute(),
  route = { params: { courseCode: props.course }, query: { ...current.query, from: 'mistakes' } }
const items = ref([]),
  loading = ref(true),
  error = ref(''),
  source = ref('全部'),
  search = ref('')
const visible = computed(() =>
  items.value.filter(
    (r) =>
      (source.value === '全部' || r.source === source.value) &&
      [r.stem, r.knowledgePointName, r.knowledgePointId].join(' ').includes(search.value)
  )
)
async function load() {
  loading.value = true
  error.value = ''
  const [formal, practice] = await Promise.allSettled([
    unwrap(getStudentWrongQuestions(getStudentId(), { courseCode: props.course })),
    practiceErrors(props.course),
  ])
  if (formal.status === 'rejected' || practice.status === 'rejected') error.value = '部分错题暂时未能加载'
  const all = new Map()
  for (const row of [...(formal.value?.wrongList || []), ...(practice.value || [])]) {
    const category = !row.sourceType ? '正式测验' : row.sourceType === 'study_drill' ? '专项练习' : '塔内挑战'
    const key = JSON.stringify([row.questionId, row.sourceType || 'quiz', row.eventId || row.submissionId])
    all.set(key, { ...row, key, source: category })
  }
  items.value = [...all.values()].sort((a, b) => String(b.createTime).localeCompare(String(a.createTime)))
  loading.value = false
}
onMounted(load)
</script>

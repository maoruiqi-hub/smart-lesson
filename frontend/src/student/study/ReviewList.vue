<template>
  <section class="st-stack">
    <div class="field-banner">
      <h2>{{attempt?'本场错题':'本课错题回顾'}}</h2>
      <p>共 {{ scopedItems.length }} 次答错，涉及 {{ counts.size }} 个知识点。</p>
    </div>
    <div v-if="attempt" class="st-row"><strong>仅显示本场错题</strong><button class="secondary" @click="showAll">查看全部错题</button></div>
    <div class="st-row spread">
      <div class="filters">
        <button
          v-for="s in ['全部', '正式测验', '塔内挑战', '专项练习']"
          :key="s"
          :class="{ chosen: source === s }"
          @click="source = s"
        >
          {{ s }}　{{ s === '全部' ? scopedItems.length : scopedItems.filter((r) => r.source === s).length }}
        </button>
      </div>
      <div class="st-actions">
        <select v-model="focus" class="st-input" aria-label="按知识点筛选错题">
          <option value="">所有知识点</option>
          <option v-for="[id, value] in counts" :key="id" :value="id">
            {{ value.name }} · {{ value.count }} 次
          </option>
        </select>
        <input class="st-input" v-model.trim="search" placeholder="查找题干或知识点" aria-label="搜索错题" />
      </div>
    </div>
    <p v-if="error" class="st-alert">{{ error }} <button @click="load">重试</button></p>
    <p v-if="loading">正在整理本课错题…</p>
    <p v-else-if="!visible.length" class="st-panel">此范围内暂无错题</p>
    <article v-for="item in visible" :key="item.key" class="st-panel st-stack">
      <div class="st-row">
        <span
          class="st-tag"
          :class="item.source === '塔内挑战' ? 'weak' : item.source === '正式测验' ? 'learning' : 'completed'"
          >{{ item.source }}</span
        >
        <strong>{{ item.knowledgePointName }}</strong>
        <small v-if="counts.has(String(item.knowledgePointId))"
          >累计答错 {{ counts.get(String(item.knowledgePointId)).count }} 次</small
        >
        <small>{{ dateLabel(item.createTime) }}</small>
      </div>
      <h3>{{ item.stem || '原题已下架' }}</h3>
      <p>
        我的作答　<span class="st-tag weak response">{{ item.studentAnswer ?? '未作答' }}</span>
      </p>
      <p v-if="item.explanation">讲解　{{ item.explanation }}</p>
      <div class="st-actions" v-if="item.knowledgePointId">
        <router-link class="secondary" :to="pointLink(route, String(item.knowledgePointId))"
          >查看知识点与讲解</router-link
        >
        <router-link
          v-if="pointById.get(String(item.knowledgePointId))?.canDrill"
          class="primary"
          :to="pointLink(route, String(item.knowledgePointId), true)"
          >再练三题</router-link
        >
        <router-link
          v-if="videoFor(item)"
          :to="materialLink(route, videoFor(item), String(item.knowledgePointId))"
          ><Icon name="play" /> 回看视频 {{ videoFor(item).title }}</router-link
        >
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
import Icon from './TrailIcon.vue'
import { dateLabel } from './presentation'
import { practiceErrors, pointLink, unwrap, snapshot, materialLink } from './api'
const props = defineProps({ course: String })
const current = useRoute(),
  route = { params: { courseCode: props.course }, query: { ...current.query, from: 'mistakes' } }
const items = ref([]),
  loading = ref(true),
  error = ref(''),
  source = ref('全部'),
  search = ref('')
const attempt = ref(current.query.attempt || '')
const focus = ref(current.query.reviewPoint || ''),
  pointById = ref(new Map()),
  videos = ref([])
const scopedItems = computed(() => attempt.value ? items.value.filter(r =>
  [attempt.value, current.query.practice].filter(Boolean).includes(r.eventId)) : items.value)
function showAll(){attempt.value='';focus.value='';source.value='全部';search.value=''}
const counts = computed(() => {
  const map = new Map()
  for (const item of scopedItems.value) {
    if (!item.knowledgePointId) continue
    const id = String(item.knowledgePointId)
    map.set(id, { name: item.knowledgePointName, count: (map.get(id)?.count || 0) + 1 })
  }
  return map
})
const videoFor = (item) => videos.value.find((r) => r.kpIds.includes(String(item.knowledgePointId)))
const visible = computed(() =>
  scopedItems.value.filter(
    (r) =>
      (!focus.value || String(r.knowledgePointId) === focus.value) &&
      (source.value === '全部' || r.source === source.value) &&
      [r.stem, r.knowledgePointName, r.knowledgePointId].join(' ').includes(search.value)
  )
)
async function load() {
  loading.value = true
  error.value = ''
  const [formal, practice, courseData] = await Promise.allSettled([
    unwrap(getStudentWrongQuestions(getStudentId(), { courseCode: props.course })),
    practiceErrors(props.course),
    snapshot(props.course),
  ])
  if (formal.status === 'rejected' || practice.status === 'rejected') error.value = '部分错题暂时未能加载'
  pointById.value = new Map((courseData.value?.nodes || []).map((p) => [p.kpId, p]))
  videos.value = (courseData.value?.resources || []).filter((r) => r.canOpen && r.media === 'video')
  const all = new Map()
  for (const row of [...(formal.value?.wrongList || []), ...(practice.value || [])]) {
    const category = !row.sourceType ? '正式测验' : ['study_drill', 'tower_drill'].includes(row.sourceType) ? '专项练习' : '塔内挑战'
    const key = JSON.stringify([row.questionId, row.sourceType || 'quiz', row.eventId || row.submissionId])
    all.set(key, {
      ...row,
      key,
      source: category,
      knowledgePointName:
        row.knowledgePointName || pointById.value.get(String(row.knowledgePointId))?.name || '',
    })
  }
  items.value = [...all.values()].sort((a, b) => String(b.createTime).localeCompare(String(a.createTime)))
  if (!counts.value.has(focus.value)) focus.value = ''
  loading.value = false
}
onMounted(load)
</script>
<style scoped>
.response {
  white-space: pre-wrap;
  max-width: 100%;
}
</style>

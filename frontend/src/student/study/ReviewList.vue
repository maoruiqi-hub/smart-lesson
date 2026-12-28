<template>
  <section class="st-stack">
    <div class="field-banner">
      <h2>{{ attempt ? '本场错题' : '本课错题回顾' }}</h2>
      <p>共 {{ scopedItems.length }} 次答错，涉及 {{ counts.size }} 个知识点。</p>
      <div v-if="!loading && review" class="review-tip">
        <h3>建议先复习「{{ review.point.name }}」</h3>
        <p>{{ review.reason }}</p>
        <router-link
          v-if="review.clip"
          class="secondary"
          :to="materialLink(route, review.clip.video, review.point.kpId)"
        >
          <Icon name="play" /> 回看错题切片 {{ segmentText(review.clip.segment) }}
        </router-link>
        <router-link v-else class="secondary" :to="pointLink(route, review.point.kpId)"
          >查看知识点</router-link
        >
      </div>
      <p v-else-if="!loading && visible.length">当前没有需要优先复习的关联知识点，历史错题仍可查阅。</p>
    </div>
    <div v-if="attempt" class="st-row">
      <strong>仅显示本场错题</strong><button class="secondary" @click="showAll">查看全部错题</button>
    </div>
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
        <span
          v-if="pointById.has(String(item.knowledgePointId))"
          :class="['st-tag', pointById.get(String(item.knowledgePointId)).state]"
          >{{ states[pointById.get(String(item.knowledgePointId)).state] }}</span
        >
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
          v-if="
            pointById.get(String(item.knowledgePointId))?.canDrill &&
            pointById.get(String(item.knowledgePointId)).state !== 'mastered'
          "
          class="primary"
          :to="pointLink(route, String(item.knowledgePointId), true)"
          >再练三题</router-link
        >
        <router-link
          v-if="videoFor(item)"
          :to="materialLink(route, videoFor(item).video, String(item.knowledgePointId))"
          ><Icon name="play" /> 回看切片 {{ segmentText(videoFor(item).segment) }} ·
          {{ videoFor(item).video.title }}</router-link
        >
        <small v-else>暂无匹配的视频切片</small>
      </div>
      <small v-else>此题尚未关联知识点</small>
    </article>
  </section>
</template>
<script setup>
import { onMounted, ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { mistakeHistory, clipFor, recommendations } from './personal'
import Icon from './TrailIcon.vue'
import { dateLabel, segmentText } from './presentation'
import { pointLink, snapshot, materialLink, states } from './api'
const props = defineProps({ course: String })
const router = useRouter()
const current = useRoute(),
  route = { params: { courseCode: props.course }, query: { ...current.query, from: 'mistakes' } }
const items = ref([]),
  loading = ref(true),
  error = ref(''),
  source = ref(current.query.reviewSource || '全部'),
  search = ref(current.query.reviewSearch || '')
const attempt = ref(current.query.attempt || '')
const focus = ref(current.query.reviewPoint || ''),
  pointById = ref(new Map()),
  data = ref()
const scopedItems = computed(() =>
  attempt.value
    ? items.value.filter((r) => [attempt.value, current.query.practice].filter(Boolean).includes(r.eventId))
    : items.value
)
watch([source, search, focus, attempt], () => {
  router.replace({ query: {
    ...current.query,
    reviewSource: source.value === '全部' ? undefined : source.value,
    reviewSearch: search.value || undefined,
    reviewPoint: focus.value || undefined,
    attempt: attempt.value || undefined
  } })
})
function showAll() {
  attempt.value = ''
  focus.value = ''
  source.value = '全部'
  search.value = ''
}
const counts = computed(() => {
  const map = new Map()
  for (const item of scopedItems.value) {
    if (!item.knowledgePointId) continue
    const id = String(item.knowledgePointId)
    map.set(id, { name: item.knowledgePointName, count: (map.get(id)?.count || 0) + 1 })
  }
  return map
})
const videoFor = (item) => clipFor(data.value?.resources, item.knowledgePointId)
const review = computed(() => recommendations(data.value, visible.value).find((x) => x.count))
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
  const [history, courseData] = await Promise.all([
    mistakeHistory(props.course),
    snapshot(props.course).catch(() => null),
  ])
  data.value = courseData
  if (history.partial) error.value = '部分错题暂时未能加载'
  else if (!courseData || courseData.unavailable.some((k) => ['graph', 'resources'].includes(k)))
    error.value = '部分课程资料暂时无法读取'
  pointById.value = new Map((courseData?.nodes || []).map((p) => [p.kpId, p]))
  items.value = history.rows.map((row) => ({
    ...row,
    knowledgePointName:
      row.knowledgePointName || pointById.value.get(String(row.knowledgePointId))?.name || '',
  }))
  if (!counts.value.has(focus.value)) focus.value = ''
  loading.value = false
}
onMounted(load)
</script>
<style scoped>
.study .review-tip h3 {
  margin-top: 12px;
  color: #ffe3a4;
}
.review-tip a {
  margin-top: 10px;
}
.response {
  white-space: pre-wrap;
  max-width: 100%;
}
</style>

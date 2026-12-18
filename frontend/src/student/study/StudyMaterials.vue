<template>
  <StudyShell title="资源中心" :error="error" @retry="load">
    <div class="st-stack">
      <div class="st-row">
        <select class="st-input" v-model="kp" aria-label="选择知识点">
          <option value="">全部知识点</option>
          <option v-for="p in data.nodes" :key="p.kpId" :value="p.kpId">{{ p.name }}</option>
        </select>
        <select class="st-input" v-model="media" aria-label="选择资源类型">
          <option value="">全部类型</option>
          <option v-for="m in types" :key="m">{{ mediaName(m) }}</option>
        </select>
        <select class="st-input" v-model="filter" aria-label="学习记录">
          <option value="">全部资源</option>
          <option value="recent">最近看过</option>
          <option value="resume">继续学习</option>
        </select>
      </div>
      <p v-if="loading">正在读取课程材料…</p>
      <p v-else-if="!visible.length" class="st-panel">没有符合条件的资源</p>
      <div class="st-cards">
        <article v-for="r in visible" :key="r.kind + r.id" class="st-panel">
          <small
            >{{ r.kind === 'lesson' ? '课时' : '上传资源' }} · {{ mediaName(r.media) }}　{{
              r.chapter
            }}</small
          >
          <h2>{{ r.title }}</h2>
          <p class="muted">
            {{
              data.nodes
                .filter((n) => r.kpIds.includes(n.kpId))
                .map((n) => n.name)
                .join('、') || '未关联知识点'
            }}
          </p>
          <p v-if="r.lastAt">
            <small
              >{{ new Date(r.lastAt).toLocaleString() }}　{{
                r.media === 'video' ? '已覆盖 ' + Math.round(r.uniqueSec) + ' 秒' : ''
              }}</small
            >
          </p>
          <div class="st-actions" v-if="r.canOpen">
            <router-link :to="materialLink(route, r, kp)">{{
              r.segments?.some((s) => s.kpId === kp) ? '定位片段' : '打开材料'
            }}</router-link>
            <router-link v-if="r.lastSec > 0" :to="materialLink(route, r, kp, true)"
              >从 {{ Math.floor(r.lastSec) }} 秒继续</router-link
            >
          </div>
          <small v-else>材料暂时不可用</small>
        </article>
      </div>
    </div>
  </StudyShell>
</template>
<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import StudyShell from './StudyShell.vue'
import { materialLink, snapshot } from './api'
const route = useRoute(),
  kp = ref(route.query.kpId || ''),
  media = ref(''),
  filter = ref(''),
  error = ref(''),
  loading = ref(true)
const data = ref({ nodes: [], resources: [] })
const mediaName = (m) =>
  ({ video: '视频', text: '文本', image: '图片', pdf: 'PDF', ppt: '幻灯片', word: '文档' }[m] || m)
const types = computed(() => [...new Set(data.value.resources.map((r) => r.media))])
const visible = computed(() =>
  data.value.resources
    .filter(
      (r) =>
        (!kp.value || r.kpIds.includes(kp.value)) &&
        (!media.value || r.media === media.value) &&
        (!filter.value || r.lastAt) &&
        (filter.value !== 'resume' || (r.lastSec > 0 && (!r.durationSec || r.lastSec < r.durationSec)))
    )
    .sort((a, b) => (b.lastAt || 0) - (a.lastAt || 0))
)
async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await snapshot(route.params.code)
    if (data.value.unavailable.includes('resources')) error.value = '课程资源服务暂不可用'
    if (data.value.unavailable.includes('graph')) kp.value = ''
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

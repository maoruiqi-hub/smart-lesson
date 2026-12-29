<template>
  <section class="honor-wall" aria-label="课程勋章墙">
    <div class="honor-summary">
      <span>{{ courseName }}<template v-if="title">　·　{{ title }}</template></span>
      <span v-if="items.length" class="tally">已点亮 <b>{{ earned }}</b> / {{ items.length }}</span>
      <router-link v-if="points != null" class="to-board" :to="{ name:'Bounties', params:{code:courseId}, query:report ? {...report,from:'report'} : {courseId,from:'home'} }">
        累计 {{ points }} 星火　限时悬赏 ›
      </router-link>
    </div>
    <div class="filigree" aria-hidden="true"><i :style="{transform:`scaleX(${earned / (items.length || 1)})`}" /></div>
    <p v-if="loading" role="status">正在翻阅勋章册…</p>
    <p v-else-if="incomplete" role="alert">部分勋章暂时无法读取。<button @click="load">重新加载</button></p>
    <AchievementCollection v-if="items.length" :items="items" />
    <p v-else-if="!loading && !incomplete">本课程尚未设置成就。</p>
  </section>
</template>
<script setup>
import { computed, ref, watch } from 'vue'
import { getTitle } from '../../api/profile'
import AchievementCollection from '../achievements/AchievementCollection.vue'
import { readCollection } from '../achievements/collection'
const props = defineProps({ student: String, courseId: String, courseName: String, report: Object })
const items = ref([]), title = ref(''), points = ref(null), loading = ref(true), incomplete = ref(false)
const earned = computed(() => items.value.filter(row => row.earned).length)
let revision = 0
async function load() {
  const ticket = ++revision
  const { student, courseId } = props
  items.value = []
  points.value = null
  title.value = ''
  loading.value = true
  getTitle(student, courseId)?.then(({data}) => {
    if (ticket === revision && data.code === 200) title.value = data.data
  }).catch(() => {})
  try {
    const result = await readCollection(student, courseId)
    if (ticket !== revision) return
    items.value = result.groups.filter(Boolean).flat()
    points.value = result.points
    incomplete.value = result.incomplete
  } catch { if (ticket === revision) incomplete.value = true }
  finally { if (ticket === revision) loading.value = false }
}
watch([() => props.student, () => props.courseId], load, { immediate:true })
</script>
<style scoped>
.honor-wall {color:#f2e2c8;min-width:0}
.honor-summary {display:flex;gap:10px 24px;align-items:baseline;flex-wrap:wrap;color:#d5bd96;font-size:14px}
.honor-summary .tally {color:#fbe6be;font-size:15px}
.honor-summary .tally b {font: bold 26px Georgia, serif;color:#ffdd8f}
.to-board {margin-left:auto;text-decoration:none;color:#f7cd86}
.to-board:hover {text-decoration:underline}
.filigree {height:3px;margin:12px 0 20px;background:#6e533655}
.filigree i {display:block;height:100%;transform-origin:left;background:linear-gradient(90deg,#b06a2e,#ffdf90);box-shadow:0 0 8px #e2a75266}
</style>

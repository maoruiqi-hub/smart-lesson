<template>
  <p v-if="loading" role="status">正在读取本课程成就…</p>
  <p v-else-if="error" role="alert">勋章暂时无法读取。<button class="link" @click="load">重新加载</button></p>
  <template v-else>
    <p>{{ courseName }} · 已获得 {{ badges.filter(b=>b.earned).length }} / {{ badges.length }} <span v-if="title"> · {{ title }}</span></p>
    <ul>
      <li v-for="badge in badges" :key="badge.code" :class="{earned:badge.earned}">
        <img v-if="asset(badge.icon)" :src="asset(badge.icon)" alt="">
        <span v-else aria-hidden="true">{{ badge.earned ? '✦' : '◇' }}</span>
        <b>{{ badge.name }}</b>
        <small>{{ badge.earned ? '已获得' : '未解锁' }} · {{ badge.description }}</small>
      </li>
    </ul>
  </template>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import { getAchievements, getTitle } from '../../api/profile'
import { asset, hall } from './assets'
import { badgeList } from './badges'
const props = defineProps({student:String,courseId:String,courseName:String})
const badges = ref([]), title = ref(''), loading = ref(true), error = ref(false)
async function load() {
  loading.value = true
  error.value = false
  const {student,courseId} = props
  getTitle(student,courseId).then(({data}) => {
    if (data.code === 200) title.value = data.data
  }).catch(() => {})
  try {
    const {data} = await getAchievements(student,courseId)
    if (data.code !== 200 || !Array.isArray(data.data)) throw new Error()
    badges.value = badgeList(data.data,hall?.badges,student,courseId)
  } catch { error.value = true }
  finally { loading.value = false }
}
onMounted(load)
</script>
<style scoped>
ul {padding:0;margin:0;display:grid;grid-template-columns:repeat(4,1fr);gap:12px}
li {display:flex;flex-direction:column;align-items:center;text-align:center;gap:6px;padding:12px;background:#ffffff0a;border:1px solid #ffffff20;border-radius:12px;color:var(--dim)}
.earned {color:var(--gold);border-color:var(--line);background:radial-gradient(ellipse at top,#ffce7029,transparent)}
li>span,img {width:clamp(56px,11vh,96px);flex:none;font-size:32px}
@media(max-width:720px){ul{grid-template-columns:repeat(2,1fr)}}
</style>

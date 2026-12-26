<template>
  <section class="honor-wall" aria-label="课程勋章墙">
    <div class="categories" role="group" aria-label="勋章分类">
      <button v-for="(label, key) in groups" :key="key" type="button" :aria-pressed="selected === key" @click="selected = key">{{ label }}</button>
    </div>
    <AchievementCollection v-if="selected === 'journey'" :student-no="student" :course-code="courseId" />
    <p v-else-if="loading" role="status">正在读取本课勋章…</p>
    <p v-else-if="error" role="alert">勋章暂时无法读取。<button class="retry" @click="load">重新加载</button></p>
    <template v-else-if="selected === 'bounty' && board">
      <BountyCollection :board="board" />
      <router-link class="to-board" :to="{ name:'Bounties', params:{code:courseId}, query:report ? {...report,from:'report'} : {courseId,from:'home'} }">
        累计 {{ board.points }} 星火　前往限时悬赏 ›
      </router-link>
    </template>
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
  </section>
</template>
<script setup>
import { ref, watch } from 'vue'
import { getAchievements, getTitle } from '../../api/profile'
import AchievementCollection from '../achievements/AchievementCollection.vue'
import BountyCollection from '../study/BountyCollection.vue'
import { bounties } from '../study/api'
import { asset, hall } from './assets'
import { badgeList } from './badges'
const props = defineProps({student:String,courseId:String,courseName:String,report:Object})
const groups = {journey:'登塔与学习', bounty:'悬赏与竞赛', legacy:'历史徽章'}
const selected = ref('journey'), board = ref(null)
const badges = ref([]), title = ref(''), loading = ref(false), error = ref(false)
let revision = 0
// Each source loads only on demand. A slow reply from a previous group or course cannot replace the new one.
async function load() {
  const id = ++revision
  const {student,courseId} = props
  board.value = null
  badges.value = []
  title.value = ''
  error.value = false
  loading.value = selected.value !== 'journey'
  if (!loading.value) return
  try {
    if (selected.value === 'bounty') {
      const data = await bounties(courseId)
      if (!Array.isArray(data?.badges)) throw new Error()
      if (id === revision) board.value = data
    } else {
      getTitle(student,courseId).then(({data}) => {
        if (id === revision && data.code === 200) title.value = data.data
      }).catch(() => {})
      const {data} = await getAchievements(student,courseId)
      if (data.code !== 200 || !Array.isArray(data.data)) throw new Error()
      if (id === revision) badges.value = badgeList(data.data,hall?.badges,student,courseId)
    }
  } catch { if (id === revision) error.value = true }
  finally { if (id === revision) loading.value = false }
}
watch([selected, () => props.student, () => props.courseId], load)
</script>
<style scoped>
.honor-wall { color: #f5e8d0; min-width: 0; }
.categories { display: flex; gap: 8px; margin: 4px 0 16px; border-bottom: 1px solid #b898603d; }
.categories button, .retry, .to-board { font: inherit; background: none; border: 0; cursor: pointer; padding: 10px; color: #c7c8bd; }
.categories button[aria-pressed=true] { color: #ffda95; box-shadow: inset 0 -2px #d7ac64; }
.honor-wall button:hover, .to-board:hover { color: #ffefcf; }
.to-board { display: inline-block; padding-left: 0; margin-top: 15px; text-decoration: none; color: #f4cc8e; }
@media(max-width:540px){.categories{gap:3px;justify-content:space-between}.categories button{padding:10px 2px;font-size:13px}}
ul {padding:0;margin:0;display:grid;grid-template-columns:repeat(4,1fr);gap:12px}
li {display:flex;flex-direction:column;align-items:center;text-align:center;gap:6px;padding:12px;background:#ffffff0a;border:1px solid #ffffff20;border-radius:12px;color:var(--dim,#d1c8b7)}
.earned {color:var(--gold,#fbd38a);border-color:var(--line,#9e8057);background:radial-gradient(ellipse at top,#ffce7029,transparent)}
li>span,img {width:clamp(56px,11vh,96px);flex:none;font-size:32px}
@media(max-width:720px){ul{grid-template-columns:repeat(2,1fr)}}
</style>

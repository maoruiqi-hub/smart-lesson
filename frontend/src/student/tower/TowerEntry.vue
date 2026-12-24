<template>
  <template v-if="legacy">
    <button class="legacy-back" @click="setLegacy(false)">返回试炼入口</button>
    <LegacyMap :initial-node="run.selected?.nodeId" />
  </template>
  <GameLayout v-else>
    <BattleRoom v-if="!loading && !error && run?.battle && run.battle.phase !== 'map' && !overview"
      :run="run" @refresh="load" @close="showOverview" />
    <RouteMap v-else-if="!loading && !error && active && run.rulesVersion"
      :run="run" :course-name="courseName" :notice="notice" @refresh="load" />
    <main v-else class="archive">
      <article class="panel">
        <small class="eyebrow">{{ courseName }}　/　学院试炼</small>
        <h1 aria-live="polite">{{ loading ? '正在读取进度…' : error ? '无法读取进度' : !run ? '开始新的试炼' : active ? '继续旧版试炼' : run.status==='failed' ? '生命值已耗尽' : '本局已结束' }}</h1>
        <p v-if="error" class="message" role="alert">{{ error }}</p>
        <template v-else-if="!loading">
          <p v-if="notice" class="message" role="status">{{ notice }}</p>
          <template v-if="run">
            <p v-if="run.status==='failed' && run.rulesVersion">从第一关重新开始，金币、护盾和恢复道具清零，保留学习与错题记录。</p>
            <GameStatus v-if="run.battle" :life="run.battle.life" :coins="run.battle.coins" />
            <p v-if="run.rulesVersion">必经战已完成 {{ progress.cleared }} / {{ progress.required.length }}</p>
            <p v-else>已完成 {{ run.nodes.filter(n => n.status === 'cleared').length }} / {{ run.nodes.length }} 个节点</p>
            <template v-if="!run.rulesVersion">
              <div v-if="run.selected" class="focus">
                <small>{{ run.selected.nodeId }} · {{ rooms[run.selected.roomType] || '试炼' }}</small>
                <h2>{{ run.selected.kpName || run.selected.kpId || '旧局节点' }}</h2>
                {{ states[run.selected.status] || '暂不可用' }}
              </div>
              <p v-if="active">{{ run.nodes.length ? '旧版存档保留关卡进度，未提交的作答无法恢复。' : '这份存档缺少节点，请返回平台或联系教师。' }}</p>
              <section v-for="reward in run.pendingRewards" :key="reward.nodeId">
                <button :disabled="busy" @click="openReward(reward.nodeId)">查看待领奖励 · {{ reward.nodeId }}</button>
              </section>
              <div v-if="rewardPanel">
                <p>选择一项旧局奖励</p>
                <button v-for="option in rewardPanel.options" :key="option.optionId" :disabled="busy" @click="claim(option)">
                  {{ option.title }} · {{ option.description }}
                </button>
              </div>
            </template>
          </template>
          <p v-else>在地图上选择路线，挑战沿途的知识点。每次出牌后，试炼进度会自动保存。</p>
        </template>
        <div class="actions">
          <button v-if="error" class="primary" @click="load">重新读取</button>
          <button v-else-if="!loading && active && !run.rulesVersion && run.nodes.length" class="primary" :disabled="busy" @click="setLegacy(true)">打开旧局地图</button>
          <button v-else-if="!loading && !active && !run?.pendingRewards.length" class="primary" :disabled="busy" @click="start">{{ busy ? '正在开启…' : run?.status==='failed' ? '从第一关重开' : '确认开启试炼' }}</button>
          <router-link v-if="!busy" class="exit" :to="{name:'DataCenter',query:{courseId:course}}">返回平台</router-link>
          <router-link v-if="error" class="exit" :to="{name:'CourseList'}">切换课程</router-link>
        </div>
      </article>
    </main>
  </GameLayout>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, defineAsyncComponent } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import GameLayout from './GameLayout.vue'
import GameStatus from './GameStatus.vue'
import { courseLabel, getCourseId, getStudentId, clearIdentity } from '../../utils/authContext'
import BattleRoom from './BattleRoom.vue'
import RouteMap from './RouteMap.vue'
import { latestRun, startRoute, getTowerNodeOptions, chooseTowerNodeOption } from './api'
import { readRun, battleProgress } from './model'

const LegacyMap = defineAsyncComponent(() => import('../../views/TowerMap.vue'))
const rooms = { elite:'精英', battle:'普通战', boss:'首领', diagnosis:'诊断', rest:'休息', shop:'商店' }
const states = { locked:'前置关卡尚未完成', available:'可进入', failed:'可重试', cleared:'已通关', disabled:'暂不可用' }
const route = useRoute()
const router = useRouter()
const student = getStudentId()
const course = getCourseId(route)
const courseName = courseLabel(course)
const run = ref(null)
const active = computed(() => run.value?.status === 'active')
const legacy = computed(() => route.query.legacy === '1' && active.value && !run.value.rulesVersion && run.value.nodes.length > 0)
function setLegacy(open) {
  const query = { ...route.query }
  if (open) query.legacy = '1'
  else delete query.legacy
  router.replace({ name:'TowerMap', query })
}
const progress = computed(() => battleProgress(run.value.nodes))
const overview = computed(() => !active.value && route.query.overview === run.value?.runId)
function showOverview() {
  router.push({ name:'TowerMap', query:{ courseId:course, overview:run.value.runId } })
}
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const rewardPanel = ref(null)

let disposed = false
onUnmounted(() => { disposed = true })

async function load() {
  loading.value = true
  error.value = ''
  rewardPanel.value = null
  try {
    const {data} = await latestRun(student, course)
    if (data.code !== 200) throw new Error(data.msg || '查档失败')
    run.value = readRun(data.data, course, route.query)
    if (run.value?.rulesVersion && run.value.status === 'active') notice.value = ''
    if (run.value && ((route.query.runId && route.query.runId !== run.value?.runId) ||
        (route.query.nodeId && route.query.nodeId !== run.value?.selected?.nodeId) ||
        (route.query.kpId && route.query.kpId !== run.value?.selected?.kpId))) {
      notice.value = '原目标不可用，已按当前课程进度定位。'
    }
  } catch (e) {
    if (!disposed && e.response?.status === 401 && student === getStudentId() && course === getCourseId(router.currentRoute.value)) {
      clearIdentity()
      return router.replace({name:'Login',query:{redirect:route.fullPath}})
    }
    error.value = e.response?.status === 404 ? '课程不存在，请重新选课。' : '读取失败，请检查网络或重新选择课程。'
  } finally { loading.value = false }
}

async function act(request) {
  if (busy.value || student !== getStudentId()) return
  busy.value = true
  try {
    const {data} = await request()
    if (disposed) return
    if (data.code !== 200) throw new Error(data.msg || '操作失败')
    if (data.data?.options && !data.data.resolved) {
      rewardPanel.value = data.data
    } else {
      if (data.data?.profile) notice.value = '奖励已领取'
      await load()
    }
  } catch (e) {
    notice.value = e.isAxiosError ? '未收到确认，请核对存档后重试。' : e.message
    await load()
  } finally { busy.value = false }
}


const start = () => act(async () => {
  const response = await startRoute(student, course, route.query.kpId)
  if (response.data.code === 200 && route.query.overview) {
    await router.replace({ name:'TowerMap', query:{ courseId:course } })
  }
  return response
})
const openReward = id => act(() => getTowerNodeOptions(student, run.value.runId, id))
function claim(option) {
  const { runId, nodeId } = rewardPanel.value
  return act(() => chooseTowerNodeOption(student, runId, nodeId, option.optionId, 'legacy-' + option.optionId))
}
onMounted(load)
</script>

<style scoped>
.legacy-back {width:100%;padding:12px;cursor:pointer;color:#145274;background:white;border:0}
.archive {height:100%;display:grid;place-items:center;padding:4vh 5vw;background:linear-gradient(#16345710,#16345742),url(./art/terrace.webp) center/cover}
article {width:min(100%,530px);max-height:92dvh}
article::before {content:'';display:block;width:48px;height:5px;background:var(--blue);border-radius:5px;margin-bottom:18px}
.focus {background:#edf7ff;border-radius:14px;padding:18px}
p {line-height:1.7;color:#466880}
h1,h2 {margin:8px 0}
.primary {flex:1}
@media(max-height:420px){article::before{display:none}h1{font-size:24px}p{margin:6px 0}}
</style>

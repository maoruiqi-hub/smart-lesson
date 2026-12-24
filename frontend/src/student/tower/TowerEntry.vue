<template>
  <LegacyMap v-if="legacy" :initial-node="run.selected?.nodeId" />
  <RouteMap v-else-if="!loading && !error && active && run.rulesVersion" :run="run" :course-name="courseName" :notice="notice" @refresh="load" />
  <section v-else class="archive">
    <article>
      <small>{{ courseName }} · 试炼地图</small>
      <h1>{{ loading ? '正在读取进度' : error ? '无法读取进度' : !run ? '开始新的试炼' : active ? '继续试炼' : '本局已结束' }}</h1>
      <template v-if="error">
        <p role="alert">{{ error }}</p><button @click="load">重新读取</button>
      </template>
      <template v-else-if="!loading">
        <p v-if="notice" role="status">{{ notice }}</p>
        <template v-if="run">
          <p>已完成 {{ run.nodes.filter(n => n.status === 'cleared').length }} / {{ run.nodes.length }} 个节点</p>
          <div v-if="run.selected" class="focus">
            <small>{{ run.selected.nodeId }} · {{ rooms[run.selected.roomType] || '试炼' }}</small>
            <h2>{{ run.selected.kpName || run.selected.kpId || '旧局节点' }}</h2>
            {{ states[run.selected.status] || '暂不可用' }}
          </div>
          <p v-if="active">旧版存档保留关卡进度，进入地图后可选择节点。未保存的作答无法恢复。</p>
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
        <p v-else>本课程还没有试炼进度。确认后才会创建路线。</p>
        <button v-if="active && run.nodes.length" :disabled="busy" @click="legacy=true">打开旧局地图</button>
        <button v-if="!active && !run?.pendingRewards.length" :disabled="busy" @click="start">确认开启试炼</button>
        <p v-if="active && !run.nodes.length">这份存档缺少节点，请返回营地或联系教师。</p>
      </template>
      <router-link :to="{name:'DataCenter',query:{courseId:course}}">营地</router-link>
      <router-link :to="{name:'CourseResources',params:{code:course}}">学习资源</router-link>
      <router-link :to="{name:'KnowledgeGraph',params:{code:course}}">知识地图</router-link>
      <router-link :to="{name:'CourseList'}">切换课程</router-link>
    </article>
  </section>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, defineAsyncComponent } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCourseId, getStudentId, clearIdentity } from '../../utils/authContext'
import RouteMap from './RouteMap.vue'
import { latestRun, startRoute, getTowerNodeOptions, chooseTowerNodeOption } from './api'
import { readRun } from './model'

const LegacyMap = defineAsyncComponent(() => import('../../views/TowerMap.vue'))
const rooms = { elite:'精英', battle:'普通战', boss:'首领', diagnosis:'诊断', rest:'休息', shop:'商店' }
const states = { locked:'前置关卡尚未完成', available:'可进入', failed:'可重试', cleared:'已通关', disabled:'暂不可用' }
const route = useRoute()
const router = useRouter()
const student = getStudentId()
const course = getCourseId(route)
const courseName = localStorage.getItem('courseId') === course && localStorage.getItem('courseName') || '课程 ' + course
const run = ref(null)
const active = computed(() => run.value?.status === 'active')
const legacy = ref(false)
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
    if (run.value?.status === 'active') notice.value = ''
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
    if (data.code !== 200) throw new Error(data.msg || '操作失败')
    if (data.data?.options && !data.data.resolved) {
      rewardPanel.value = data.data
    } else {
      if (data.data?.profile) ElMessage.success('奖励已领取')
      await load()
    }
  } catch (e) {
    notice.value = e.isAxiosError ? '未收到确认，正在核对存档' : e.message
    await load()
  } finally { busy.value = false }
}


const start = () => act(() => startRoute(student, course, route.query.kpId))
const openReward = id => act(() => getTowerNodeOptions(student, run.value.runId, id))
function claim(option) {
  const { runId, nodeId } = rewardPanel.value
  return act(() => chooseTowerNodeOption(student, runId, nodeId, option.optionId, 'legacy-' + option.optionId))
}
onMounted(load)
</script>

<style scoped>
.archive { min-height:calc(100dvh - 58px); display:grid; place-items:center; padding:24px; color:#20445a; background:linear-gradient(150deg,#e0f5ff,#f5fbff 55%,#ddf4ee); }
article { width:min(100%,560px); border-radius:22px; background:white; padding:clamp(20px,4vw,44px); box-shadow:0 12px 44px #1d689414; }
.focus { background:#edf7ff; border-radius:14px; padding:18px; }
small,p { color:#506e81; line-height:1.7 }
h1,h2 { margin:8px 0 }
button,a { display:inline-block; margin:14px 12px 0 0; padding:12px 18px; border-radius:12px; border:none; color:#145680; background:#e4f4fa; font:inherit; cursor:pointer; text-decoration:none }
article>button {background:#16699b;color:white}
button:disabled {opacity:.5}
</style>

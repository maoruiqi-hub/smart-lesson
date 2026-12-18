<template>
  <StudyShell :title="detail ? '知识点学习' : '知识地图'" :course="course" :error="error" @retry="load">
    <div v-if="stale" class="st-alert">
      课程服务暂不可用。仅供查阅上次的地图（{{ stale }}），暂不开放学习操作。
    </div>
    <div v-if="loading" role="status">正在读取课程和学习记录…</div>
    <template v-else-if="data">
      <div v-if="detail" class="st-row" style="margin-bottom: 14px">
        <router-link :to="graphLink(local, focus)">← 全课地图</router-link>
        <router-link
          v-if="route.query.from === 'mistakes'"
          :to="{
            name: 'TaskList',
            params: { courseCode: course },
            query: context(local, { tab: 'mistakes' }),
          }"
          >返回错题本</router-link
        >
      </div>
      <div :class="detail ? 'st-stack' : 'st-grid'">
        <article v-if="!detail" class="st-panel st-stack">
          <div class="st-row">
            <select class="st-input" aria-label="筛选章节" v-model="chapter">
              <option value="">全课</option>
              <option v-for="name in chapters" :key="name" :value="name">{{ name }}</option>
            </select>
            <label><input type="checkbox" v-model="weak" /> 只看薄弱</label>
            <input
              class="st-input"
              v-model.trim="search"
              placeholder="搜索知识点、章节或说明"
              aria-label="搜索知识点"
            />
          </div>
          <div class="st-row">
            <span v-for="(value, key) in states" :key="key" :class="['st-tag', key]"
              >{{ value }} · {{ data.nodes.filter((p) => p.state === key).length }}</span
            >
          </div>
          <div
            v-if="visible.length"
            ref="canvas"
            class="graph-canvas"
            aria-label="课程关系图，下方提供可键盘操作的列表"
          ></div>
          <p v-else>{{ data.nodes.length ? '没有符合条件的知识点' : '课程暂未配置知识点' }}</p>
          <small>箭头从先修指向后继，虚线表示其他关系。筛选时保留先修路径。</small>
          <div class="point-list">
            <button
              v-for="p in visible"
              :key="p.kpId"
              :aria-pressed="focus === p.kpId"
              @click="choose(p.kpId)"
            >
              {{ p.name }} <span :class="['st-tag', p.state]">{{ states[p.state] }}</span>
            </button>
          </div>
        </article>
        <section v-if="selected" class="st-panel st-stack point-detail" :key="focus">
          <div>
            <div class="st-row spread">
              <small>{{ selected.chapter || '课程知识点' }}</small>
              <span :class="['st-tag', selected.state]"
                >{{ states[selected.state] }}
                {{ selected.mastery == null ? '' : selected.mastery + '%' }}</span
              >
            </div>
            <h2>{{ selected.name }}</h2>
            <p>{{ selected.description || '暂无知识点说明' }}</p>
            <small>{{
              selected.mastery == null
                ? '尚无作答记录，可先练习了解掌握情况。'
                : '依据个人掌握记录 · ' +
                  (selected.source === 'assessment' ? '作答评估' : selected.source || '课程记录')
            }}</small>
          </div>
          <div v-if="prerequisites.length" class="st-row st-line">
            <b>先修</b>
            <button v-for="p in prerequisites" :key="p.kpId" @click="choose(p.kpId)">
              {{ p.name }} · {{ states[p.state] }}
            </button>
          </div>
          <template v-if="!stale">
            <div class="st-line">
              <h3>推荐资源</h3>
              <p v-for="r in materials" :key="r.kind + r.id">
                <router-link v-if="r.canOpen" :to="materialLink(local, r, focus)"
                  >{{ r.title }} {{ segmentLabel(r) }}</router-link
                >
                <small v-else>{{ r.title }} 暂不可用</small>
              </p>
              <small v-if="!materials.length">{{
                data.unavailable?.includes('resources')
                  ? '资源服务暂不可用'
                  : '尚未关联材料，可直接练习或查看任务。'
              }}</small>
            </div>
            <DrillPanel v-if="practice" :point="selected" :course="course" @finished="refreshMastery" />
            <div v-else class="st-actions">
              <router-link v-if="selected.canDrill" class="primary" :to="pointLink(local, focus, true)"
                >三题专项</router-link
              >
              <small v-else>{{
                data.unavailable.includes('drills')
                  ? '专项服务暂不可用'
                  : '可练习题不足三道，先复习材料或直接挑战。'
              }}</small>
              <button @click="tutor = true">向 AI 提问</button>
              <router-link v-if="!detail" :to="pointLink(local, focus)">完整详情</router-link>
            </div>
            <div v-if="evidence.length">
              <h3>最近的错题</h3>
              <p v-for="(e, i) in evidence.slice(0, 3)" :key="i">{{ e.stem || '原题已下架' }}</p>
            </div>
            <div class="st-line">
              <h3>相关任务</h3>
              <p v-for="t in relatedTasks" :key="t.taskNo">
                <router-link :to="taskLink(local, t.taskNo)"
                  >{{ t.taskName || t.taskType }} · {{ labels[t.state] }}</router-link
                >
              </p>
              <small v-if="!relatedTasks.length">暂无关联任务</small>
            </div>
            <div class="st-actions">
              <router-link v-if="target" :to="backToRun(local, target)">{{
                target.kpId === focus ? '定位本局关卡' : '先补前置关卡'
              }}</router-link>
              <router-link
                v-else
                :to="{ name: 'TowerMap', query: context(local, { kpId: focus, from: 'graph' }) }"
                >在塔图查看目标</router-link
              >
              <small v-if="!run">未获取到当前塔局，仍可独立学习。</small>
            </div>
            <AiTutorPanel
              v-model="tutor"
              :knowledge-point-id="focus"
              :knowledge-point-name="selected.name"
              :course-id="course"
            />
          </template>
        </section>
        <div v-else-if="detail" class="st-alert">此知识点不存在或已迁移，请返回课程地图。</div>
      </div>
    </template>
  </StudyShell>
</template>
<script setup>
import { computed, nextTick, ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { echarts } from '../../utils/echarts'
import { getStudentId } from '../../utils/authContext'
import { getKnowledgePointDetail, getStudentWrongQuestions } from '../../api'
import AiTutorPanel from '../../components/AiTutorPanel.vue'
import StudyShell from './StudyShell.vue'
import DrillPanel from './DrillPanel.vue'
import {
  snapshot,
  latestRun,
  practiceErrors,
  unwrap,
  context,
  taskLink,
  pointLink,
  graphLink,
  materialLink,
  backToRun,
  states,
  labels,
  stored,
} from './api'
const props = defineProps({ detail: Boolean })
const route = useRoute(),
  router = useRouter(),
  student = getStudentId()
const course = ref(context(route).courseId)
const local = computed(() => ({ params: { code: course.value }, query: route.query }))
const data = ref(null),
  stale = ref(''),
  error = ref(''),
  loading = ref(true),
  run = ref(null),
  mistakes = ref([])
const weak = ref(false),
  search = ref(''),
  chapter = ref(''),
  tutor = ref(false),
  canvas = ref()
const practice = computed(() => props.detail && route.query.mode === 'drill')
const byId = computed(() => new Map((data.value?.nodes || []).map((n) => [n.kpId, n])))
const chapters = computed(() => [...new Set(data.value?.nodes.map((p) => p.chapter).filter(Boolean))])
const visible = computed(() => {
  const nodes = data.value?.nodes || [],
    edges = data.value?.edges || []
  const filtered = nodes.filter(
    (p) =>
      (!chapter.value || chapter.value === p.chapter) &&
      (!weak.value || p.state === 'weak') &&
      [p.name, p.chapter, p.description].join(' ').toLowerCase().includes(search.value.toLowerCase())
  )
  const ids = new Set(filtered.map((p) => p.kpId))
  const adjacent = new Set()
  if (chapter.value && !weak.value && !search.value) {
    for (const e of edges) {
      if (ids.has(e.from)) adjacent.add(e.to)
      if (ids.has(e.to)) adjacent.add(e.from)
    }
  }
  for (const id of ids) for (const e of edges) if (e.type === 'prerequisite' && e.to === id) ids.add(e.from)
  return nodes.filter((p) => ids.has(p.kpId) || adjacent.has(p.kpId))
})
const focus = computed(() =>
  props.detail
    ? route.params.knowledgePointId
    : visible.value.find((p) => p.kpId === route.query.kpId && (!weak.value || p.state === 'weak'))?.kpId ||
      visible.value.find(
        (p) => (!weak.value || p.state === 'weak') && (!chapter.value || p.chapter === chapter.value)
      )?.kpId ||
      visible.value[0]?.kpId
)
const selected = computed(() => byId.value.get(focus.value))
const prerequisites = computed(() =>
  data.value.edges
    .filter((e) => e.to === focus.value && e.type === 'prerequisite')
    .map((e) => byId.value.get(e.from))
    .filter(Boolean)
)
const materials = computed(() => data.value.resources.filter((r) => r.kpIds.includes(focus.value)))
const relatedTasks = computed(() => data.value.tasks.filter((t) => t.kpIds.includes(focus.value)))
const evidence = computed(() => mistakes.value.filter((e) => String(e.knowledgePointId) === focus.value))
const target = computed(() => {
  const nodes = run.value?.nodes || []
  const queue = nodes.filter((n) => n.kpId === focus.value),
    seen = new Set()
  while (queue.length) {
    const n = queue.shift()
    if (seen.has(n.nodeId)) continue
    seen.add(n.nodeId)
    if (['available', 'failed'].includes(n.status))
      return { ...n, runId: run.value.runId, courseCode: course.value }
    queue.push(...nodes.filter((p) => n.requires?.includes(p.nodeId)))
  }
  return null
})
function choose(kpId) {
  if (weak.value && byId.value.get(kpId)?.state !== 'weak') weak.value = false
  if (props.detail) router.push(pointLink(local.value, kpId))
  else {
    router.replace({ ...graphLink(local.value, kpId), query: { ...route.query, kpId } })
    if (window.innerWidth <= 820)
      nextTick(() => document.querySelector('.point-detail')?.scrollIntoView({ block: 'start' }))
  }
}
const segmentLabel = (r) => {
  const seg = r.segments?.find((v) => v.kpId === focus.value)
  return seg ? ' · ' + seg.startSec + '–' + seg.endSec + ' 秒' : ''
}
let chart,
  observer,
  generation = 0
function dispose() {
  observer?.disconnect()
  chart?.dispose()
  chart = null
}
function draw() {
  if (!canvas.value || !data.value) return dispose()
  if (!chart) {
    chart = echarts.init(canvas.value)
    chart.on('click', (e) => {
      if (e.dataType === 'node') choose(e.data.id)
    })
    observer = new ResizeObserver(() => chart?.resize())
    observer.observe(canvas.value)
  }
  const colors = { mastered: '#218354', weak: '#cd661d', learning: '#3472ba', unknown: '#94a6a4' }
  const emphasized = new Set([focus.value, ...prerequisites.value.map((n) => n.kpId)])
  const ids = new Set(visible.value.map((n) => n.kpId))
  chart.setOption(
    {
      animation: false,
      tooltip: { renderMode: 'richText' },
      series: [
        {
          type: 'graph',
          layout: 'force',
          roam: true,
          draggable: true,
          force: { repulsion: 460, edgeLength: [70, 145], layoutAnimation: false },
          data: visible.value.map((p) => ({
            id: p.kpId,
            name: p.name,
            symbolSize: p.kpId === focus.value ? 39 : 27,
            itemStyle: {
              color: colors[p.state],
              borderColor: '#133b36',
              borderWidth: emphasized.has(p.kpId) ? 3 : 0,
            },
            label: {
              show: true,
              position: 'bottom',
              color: '#193733',
              formatter: () => p.name + '\n' + states[p.state],
            },
          })),
          links: data.value.edges
            .filter((e) => ids.has(e.from) && ids.has(e.to))
            .map((e) => ({
              source: e.from,
              target: e.to,
              symbol: ['none', e.type === 'prerequisite' ? 'arrow' : 'none'],
              lineStyle: {
                type: e.type === 'prerequisite' ? 'solid' : 'dashed',
                color: e.to === focus.value ? '#096e60' : '#96aaa6',
                width: e.to === focus.value ? 3 : 1.5,
              },
            })),
        },
      ],
    },
    true
  )
}
async function load() {
  const ticket = ++generation
  loading.value = true
  error.value = ''
  stale.value = ''
  dispose()
  try {
    if (props.detail && !route.query.courseId)
      course.value = (await unwrap(getKnowledgePointDetail(route.params.knowledgePointId))).courseCode
    if (!course.value) throw new Error('请先选择课程')
    const code = course.value,
      cache = JSON.stringify(['map', student, code])
    const record = await snapshot(code).catch((e) => {
      if (e.code === 401 || e.code === 403 || e.code === 404 || !stored(cache)) throw e
      return { unavailable: ['graph'] }
    })
    if (ticket !== generation || student !== getStudentId()) return
    if (record.unavailable.includes('graph')) {
      const saved = stored(cache)
      if (!saved) throw new Error('知识图谱暂不可用，可以先查看课程任务或资源。')
      stale.value = saved.time
      data.value = { ...saved, resources: [], tasks: [] }
    } else {
      data.value = record
      try {
        sessionStorage.setItem(
          cache,
          JSON.stringify({ nodes: record.nodes, edges: record.edges, time: new Date().toLocaleString() })
        )
      } catch {}
      if (!props.detail)
        latestRun(code)
          .then((r) => {
            if (ticket === generation && r?.courseCode === code) run.value = r
          })
          .catch(() => {})
      Promise.all([
        practiceErrors(code).catch(() => []),
        unwrap(getStudentWrongQuestions(student, { courseCode: code })).catch(() => null),
      ]).then(([practice, formal]) => {
        if (ticket === generation) mistakes.value = [...practice, ...(formal?.wrongList || [])]
      })
    }
    if (data.value.nodes.length > 35)
      chapter.value = (byId.value.get(route.query.kpId) || data.value.nodes[0]).chapter
  } catch (e) {
    error.value = e.message
    data.value = null
  } finally {
    loading.value = false
    await nextTick()
    draw()
  }
}
async function refreshMastery() {
  const record = await snapshot(course.value).catch(() => null)
  if (record && !record.unavailable.includes('graph')) data.value = record
}
watch([visible, focus], () => nextTick(draw))
onMounted(load)
onBeforeUnmount(() => {
  generation++
  dispose()
})
</script>
<style scoped>
.graph-canvas {
  height: clamp(310px, 46vh, 535px);
  width: 100%;
  background: radial-gradient(#ceddd7 1px, transparent 1px) 0 0/19px 19px;
}
.point-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(184px, 1fr));
  gap: 8px;
  max-height: 240px;
  overflow: auto;
}
.point-list button {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 7px;
  border: 1px solid #dce5e0;
  border-radius: 6px;
}
.point-list button[aria-pressed='true'] {
  border-color: #096e60;
  background: #f3faf7;
}
</style>

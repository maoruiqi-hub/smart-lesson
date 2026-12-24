<template>
  <StudyShell
    :class="{ 'map-view': !detail }"
    :title="practice ? '专项训练' : detail ? '知识点详情' : '知识地图'"
    :course="course"
    :point="focus"
    :error="error"
    @retry="load"
  >
    <template #summary>
      <div v-if="!detail && data?.nodes.length" class="st-stat">
        全课已掌握 <strong>{{ mastered }} / {{ data.nodes.length }}</strong>
        <div class="meter"><i :style="{ width: (mastered * 100) / data.nodes.length + '%' }" /></div>
      </div>
      <div v-else-if="detail" class="st-row">
        <router-link
          v-if="route.query.from === 'mistakes'"
          :to="{
            name: 'TaskList',
            params: { courseCode: course },
            query: context(local, { tab: 'mistakes' }),
          }"
          >返回错题本</router-link
        >
        <router-link v-if="course" :to="graphLink(local, focus)"><Icon name="back" /> 全课地图</router-link>
      </div>
    </template>
    <div v-if="stale" class="st-alert">
      课程服务暂不可用。只读地图保存于 {{ stale }}。<button @click="load">重新连接</button>
    </div>
    <p v-if="loading" role="status">正在读取知识地图…</p>
    <div
      v-else-if="data"
      class="atlas"
      :class="{ 'st-grid': open && selected && !detail, 'is-detail': detail, 'is-drill': practice }"
      @keydown.esc="closeDrawer"
    >
      <template v-if="!detail">
        <div class="atlas-filter">
          <select class="st-input" v-model="chapter" aria-label="筛选章节">
            <option value="">全部章节</option>
            <option v-for="name in chapters" :key="name">{{ name }}</option>
          </select>
          <label class="atlas-search"
            ><Icon name="search" /><input
              type="search"
              v-model.trim="search"
              placeholder="搜索知识点、章节或说明"
              aria-label="搜索知识点"
          /></label>
          <button :aria-pressed="weak" class="weak-toggle" @click="weak = !weak"><span />只看薄弱</button>
        </div>
        <div class="atlas-scene">
          <div
            v-if="visible.length"
            class="atlas-chart"
            ref="canvas"
            aria-label="课程先修关系图，可拖动或缩放，也可使用知识点索引操作"
          ></div>
          <div v-else class="atlas-empty">
            {{ data.nodes.length ? '没有匹配的知识点' : '课程暂未配置知识点' }}
            <button v-if="data.nodes.length" class="secondary" @click="resetFilters">清空筛选</button>
          </div>
          <div class="map-tools" v-if="visible.length">
            <button aria-label="放大地图" title="放大" @click="zoom(1.22)"><Icon name="plus" /></button>
            <button aria-label="缩小地图" title="缩小" @click="zoom(0.82)"><Icon name="minus" /></button>
            <button aria-label="重置视图" title="重置视图" @click="draw"><Icon name="compass" /></button>
          </div>
          <div class="map-legend">
            <span v-for="(text, state) in states" :key="state"
              ><b :style="{ background: palette[state] }">{{ text[0] }}</b
              >{{ text.slice(2) }}
              <strong>{{ data.nodes.filter((p) => p.state === state).length }}</strong></span
            >
          </div>
        </div>
        <section class="st-panel atlas-index">
          <div class="st-row spread">
            <h3><Icon name="list" />知识点索引</h3>
            <small>沿箭头向上学习，可查看先修路径</small>
          </div>
          <div class="point-list">
            <button
              v-for="p in visible"
              :key="p.kpId"
              :aria-pressed="open && focus === p.kpId"
              @click="choose(p.kpId)"
            >
              <b :style="{ background: palette[p.state] }">{{ states[p.state][0] }}</b
              >{{ p.name }}<small>{{ p.mastery == null ? '未评估' : p.mastery + '%' }}</small>
            </button>
          </div>
        </section>
      </template>
      <DrillPanel
        v-if="practice && selected && !stale"
        :point="selected"
        :course="course"
        @finished="refreshMastery"
      />
      <Transition name="drawer">
        <aside
          v-if="(open || detail) && selected"
          class="st-panel point-detail st-stack"
          aria-label="知识点详情"
          ref="drawer"
          tabindex="-1"
        >
          <div class="st-row spread">
            <small class="point-chapter"><Icon name="flag" /> {{ selected.chapter || '课程知识点' }}</small>
            <button v-if="!detail" class="drawer-close" @click="closeDrawer" aria-label="收起知识点详情">
              <Icon name="close" />
            </button>
          </div>
          <div class="point-intro">
            <div>
              <h2>{{ selected.name }}</h2>
              <span class="st-tag" :class="selected.state">{{ states[selected.state] }}</span>
            </div>
            <div
              class="mastery-dial"
              :style="{ '--tint': palette[selected.state], '--fill': (selected.mastery || 0) + '%' }"
            >
              <div>
                <strong>{{ selected.mastery == null ? '—' : selected.mastery + '%' }}</strong
                >掌握度
              </div>
            </div>
          </div>
          <div class="point-copy">
            <p>{{ selected.description || '暂未添加说明，可查看下方学习材料。' }}</p>
            <small
              >{{ selected.mastery == null ? '还没有足够的作答记录。' : '依据' + sourceName(selected.source)
              }}{{ evidence.length ? ' · 相关错题 ' + evidence.length + ' 条' : '' }}</small
            >
            <details v-if="evidence.length">
              <summary>查看最近的错题</summary>
              <p v-for="(e, i) in evidence.slice(0, 3)" :key="i">
                {{ e.stem || '原题已下架' }}<small>　我的作答 {{ e.studentAnswer || '未作答' }}</small>
              </p>
            </details>
          </div>
          <div v-if="prerequisites.length" class="st-row prior">
            <small>先修知识</small>
            <button v-for="p in prerequisites" :key="p.kpId" @click="choose(p.kpId)">
              {{ p.name }} · {{ states[p.state] }}
            </button>
          </div>
          <template v-if="!stale">
            <section class="st-line">
              <h3><Icon name="box" />推荐资源</h3>
              <div class="resource-entry" v-for="r in materials" :key="r.kind + r.id">
                <Icon :name="r.media === 'video' ? 'play' : 'note'" />
                <router-link v-if="r.canOpen" :to="materialLink(local, r, focus)">
                  <strong>{{ r.title }}</strong
                  ><small>{{ segmentLabel(r) || (r.media === 'video' ? '完整视频' : '阅读材料') }}</small
                  ><Icon name="arrow" />
                </router-link>
                <small v-else>{{ r.title }} 暂不可用</small>
              </div>
              <small v-if="!materials.length">{{
                data.unavailable?.includes('resources')
                  ? '资源服务暂不可用'
                  : '尚未关联材料，可查看其他任务。'
              }}</small>
            </section>
            <div v-if="!practice" class="point-actions">
              <router-link v-if="selected.canDrill" class="primary" :to="pointLink(local, focus, true)"
                ><Icon name="sword" />三题专项</router-link
              >
              <small v-else>{{
                data.unavailable?.includes('drills')
                  ? '专项服务暂不可用'
                  : '当前题量不足三道，可先学习其他知识点。'
              }}</small>
              <button v-if="!selected.canDrill && nextWeak" class="primary" @click="choose(nextWeak.kpId)">
                <Icon name="sword" />复习薄弱点 · {{ nextWeak.name }}
              </button>
              <button class="secondary" @click="tutor = true"><Icon name="spark" />AI 答疑</button>
            </div>
            <details v-if="!practice && relatedTasks.length" class="st-line related" :open="detail">
              <summary>
                <Icon name="task" />相关委托 <small>{{ relatedTasks.length }} 项</small>
              </summary>
              <router-link
                v-for="t in relatedTasks"
                :key="t.taskNo"
                class="linked-task"
                :to="taskLink(local, t.taskNo)"
                >{{ t.taskName || t.taskType
                }}<span class="st-tag" :class="t.state">{{ labels[t.state] }}</span></router-link
              >
            </details>
            <small class="st-line" v-else-if="!practice">{{
              data.unavailable?.includes('tasks') ? '任务服务暂不可用' : '暂无关联任务'
            }}</small>
            <div class="st-line st-stack point-links" v-if="!practice">
              <small v-if="room?.status === 'locked'"
                ><Icon name="lock" /> 本局关卡锁定，仍可学习和练习。</small
              >
              <small v-else-if="!run">当前未连接塔局，可独立学习。</small>
              <div class="st-row spread">
                <router-link v-if="target" :to="backToRun(local, target)"
                  ><Icon name="tower" />
                  {{ target.kpId === focus ? '定位本局关卡' : '先补前置关卡' }}</router-link
                >
                <router-link
                  v-else
                  :to="{ name: 'TowerMap', query: context(local, { kpId: focus, from: 'graph' }) }"
                  ><Icon name="tower" /> 在塔图查看目标</router-link
                >
                <router-link v-if="!detail" :to="pointLink(local, focus)">完整详情 →</router-link>
              </div>
            </div>
            <AiTutorPanel
              v-if="tutor"
              v-model="tutor"
              :knowledge-point-id="focus"
              :knowledge-point-name="selected.name"
              :course-id="course"
            />
          </template>
        </aside>
      </Transition>
      <div class="st-alert" v-if="detail && !selected">此知识点不存在或已迁移，请返回课程地图。</div>
    </div>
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
import Icon from './TrailIcon.vue'
import { segmentText } from './presentation'
import { nearestRoom, roomFor, trailOptions, palette } from './trailMap'
import DrillPanel from './DrillPanel.vue'
import {
  snapshot,
  readMap,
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
const matching = computed(() =>
  (data.value?.nodes || []).filter(
    (p) =>
      (!chapter.value || chapter.value === p.chapter) &&
      (!weak.value || p.state === 'weak') &&
      [p.name, p.chapter, p.description].join(' ').toLowerCase().includes(search.value.toLowerCase())
  )
)
const visible = computed(() => {
  const nodes = data.value?.nodes || [],
    edges = data.value?.edges || []
  const ids = new Set(matching.value.map((p) => p.kpId))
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
    : matching.value.find((p) => p.kpId === route.query.kpId)?.kpId || matching.value[0]?.kpId
)
const selected = computed(() => byId.value.get(focus.value))
const nextWeak = computed(() =>
  data.value?.nodes.find((n) => n.kpId !== focus.value && n.state === 'weak' && n.canDrill)
)
const prerequisites = computed(() =>
  data.value.edges
    .filter((e) => e.to === focus.value && e.type === 'prerequisite')
    .map((e) => byId.value.get(e.from))
    .filter(Boolean)
)
const materials = computed(() =>
  data.value.resources
    .filter((r) => r.kpIds.includes(focus.value))
    .sort((a, b) => Number(!!segmentLabel(b)) - Number(!!segmentLabel(a)))
)
const relatedTasks = computed(() => data.value.tasks.filter((t) => t.kpIds.includes(focus.value)))
const evidence = computed(() => mistakes.value.filter((e) => String(e.knowledgePointId) === focus.value))
const rooms = computed(() => run.value?.nodes || [])
const room = computed(() => roomFor(rooms.value, focus.value))
const target = computed(() => {
  const n = nearestRoom(rooms.value, focus.value)
  return n ? { ...n, runId: run.value.runId, courseCode: course.value } : null
})
const open = ref(true),
  drawer = ref()
const mastered = computed(() => data.value?.nodes.filter((n) => n.state === 'mastered').length || 0)
const sourceName = (s) =>
  ({ assessment: '作答评估', study_drill: '专项训练', battle_room: '塔内挑战', diagnosis_room: '诊断结果' }[
    s
  ] || '个人掌握记录')
function resetFilters() {
  weak.value = false
  chapter.value = ''
  search.value = ''
}
function closeDrawer() {
  if (props.detail || tutor.value) return
  open.value = false
  nextTick(() => document.querySelector('.point-list button')?.focus({ preventScroll: true }))
}
async function choose(kpId) {
  if (props.detail) return router.push(pointLink(local.value, kpId))
  if (!matching.value.some((p) => p.kpId === kpId)) resetFilters()
  open.value = true
  await router.replace({ ...graphLink(local.value, kpId), query: { ...route.query, kpId } })
  await nextTick()
  drawer.value?.focus({ preventScroll: true })
  if (window.innerWidth <= 940) drawer.value?.scrollIntoView({ block: 'start' })
}
function segmentLabel(r) {
  const segment = r.segments?.find((s) => s.kpId === focus.value)
  return segmentText(segment)
}
let chart,
  observer,
  generation = 0
function dispose() {
  observer?.disconnect()
  observer = null
  chart?.dispose()
  chart = null
}
function zoom(factor) {
  if (!chart) return
  chart.dispatchAction({
    type: 'graphRoam',
    seriesIndex: 0,
    zoom: factor,
    originX: chart.getWidth() / 2,
    originY: chart.getHeight() / 2,
  })
}
function draw() {
  const element = canvas.value
  if (!element || !data.value) return dispose()
  if (chart && chart.getDom() !== element) dispose()
  if (!observer && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => {
      if (element !== canvas.value || !observer) return
      if (!chart || chart.getWidth() !== element.clientWidth || chart.getHeight() !== element.clientHeight)
        draw()
    })
    observer.observe(element)
  }
  if (!element.clientWidth || !element.clientHeight) return
  if (!chart) {
    chart = echarts.init(element)
    chart.on('click', (e) => {
      if (e.dataType === 'node' && e.data.id) choose(e.data.id)
    })
  } else if (chart.getWidth() !== element.clientWidth || chart.getHeight() !== element.clientHeight) {
    chart.resize()
  }
  chart.setOption(
    trailOptions(
      visible.value,
      data.value.edges,
      focus.value,
      rooms.value,
      chart.getWidth(),
      chart.getHeight()
    ),
    true
  )
}
async function load() {
  const ticket = ++generation
  loading.value = true
  error.value = ''
  stale.value = ''
  run.value = null
  mistakes.value = []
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
    if (record.unavailable?.includes('graph')) {
      const saved = stored(cache)
      if (!saved) throw new Error('知识图谱暂不可用，可以先查看课程任务或资源。')
      const cached = readMap(saved)
      stale.value = saved.time || '上次访问时'
      data.value = { ...cached, resources: [], tasks: [] }
    } else {
      data.value = record
      try {
        sessionStorage.setItem(
          cache,
          JSON.stringify({ nodes: record.nodes, edges: record.edges, time: new Date().toLocaleString() })
        )
      } catch {}
      const linked = window.history.state?.studyRoute
      if (
        !practice.value &&
        linked?.student === student &&
        linked?.courseCode === code &&
        linked?.runId === route.query.runId &&
        Array.isArray(linked?.nodes)
      )
        run.value = linked
      if (!practice.value && record.towerLookupAvailable === true)
        latestRun(code)
          .then((r) => {
            if (
              ticket === generation &&
              r?.courseCode === code &&
              r.status === 'active' &&
              Array.isArray(r.nodes) &&
              student === getStudentId()
            )
              run.value = r
          })
          .catch(() => {})
      Promise.all([
        practiceErrors(code).catch(() => []),
        unwrap(getStudentWrongQuestions(student, { courseCode: code })).catch(() => null),
      ]).then(([practice, formal]) => {
        if (ticket === generation && student === getStudentId())
          mistakes.value = [...practice, ...(Array.isArray(formal?.wrongList) ? formal.wrongList : [])]
      })
    }
    if (data.value.nodes.length > 35)
      chapter.value = (byId.value.get(route.query.kpId) || data.value.nodes[0]).chapter
  } catch (e) {
    if (ticket !== generation) return
    error.value = e.message
    data.value = null
  } finally {
    if (ticket === generation) {
      loading.value = false
      await nextTick()
      draw()
    }
  }
}
async function refreshMastery() {
  const ticket = generation
  const record = await snapshot(course.value).catch(() => null)
  if (
    ticket === generation &&
    student === getStudentId() &&
    record &&
    !record.unavailable?.includes('graph')
  ) {
    data.value = record
    const rows = await practiceErrors(course.value).catch(() => null)
    if (ticket === generation && student === getStudentId() && rows)
      mistakes.value = [...mistakes.value.filter((e) => !e.sourceType), ...rows]
  }
}
watch([visible, focus, rooms], () => nextTick(draw))
onMounted(load)
onBeforeUnmount(() => {
  generation++
  dispose()
})
</script>
<style scoped>
.atlas.is-detail:not(.is-drill) {
  max-width: 830px;
  margin: auto;
}
.atlas.is-drill {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(310px, 30%);
  gap: 20px;
  align-items: start;
}
.atlas:not(.is-detail) {
  display: grid;
  grid-template-columns: clamp(212px, 21vw, 330px) minmax(0, 1fr) clamp(302px, 24vw, 410px);
  grid-template-rows: max-content 1fr;
  align-items: start;
  gap: 14px;
  --bronze: #916037;
  --wood: linear-gradient(150deg, #442115f7, #291712f7 49%, #120e0ff7);
}
.atlas-filter,
.atlas .atlas-index,
.atlas:not(.is-detail) .point-detail {
  background: var(--wood);
  border: 1px solid var(--bronze);
  border-radius: 11px;
  color: #fff1d7;
  box-shadow: 0 8px 32px #0006, inset 0 1px #ffc97f26;
  --muted: #e1c7a2;
  --line: #bd945b50;
  --accent: #ffce83;
  --gold: #e5ad61;
}
.atlas-filter {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 9px;
  padding: clamp(10px, 1vw, 16px);
}
.atlas-filter .st-input,
.atlas-search,
.atlas-filter .weak-toggle {
  display: flex;
  align-items: center;
  gap: 7px;
  height: 39px;
  border-radius: 7px;
  border: 1px solid #b685505e;
  background: #100b0b8c;
  color: #f6dfbd;
  padding: 7px 9px;
  font-size: 14px;
  white-space: nowrap;
  color-scheme: dark;
}
.atlas-filter option {
  background: #251712;
}
.atlas-search {
  grid-column: 1 / -1;
  grid-row: 2;
}
.atlas-search:focus-within {
  outline: 2px solid #da9e52;
}
.atlas-search input {
  color: #fff2da;
  font: inherit;
  flex: 1;
  border: none;
  outline: none;
  background: none;
}
.atlas-search input::placeholder {
  color: #ceb89c;
}
.weak-toggle span {
  width: 13px;
  height: 13px;
  border: 1px solid #bd8a58;
  border-radius: 3px;
}
.weak-toggle[aria-pressed='true'] span {
  background: #ffb952;
  box-shadow: inset 0 0 0 2px #632709;
}
.atlas-scene {
  position: relative;
  grid-column: 2;
  grid-row: 1/3;
  isolation: isolate;
}
.atlas-chart,
.atlas-empty {
  width: 100%;
  height: clamp(485px, calc(100svh - 184px), 1090px);
}
.atlas-empty {
  display: grid;
  align-content: center;
  justify-items: center;
  gap: 12px;
  font-weight: bold;
  text-shadow: 0 1px 5px #100905;
}
.map-tools,
.map-legend {
  position: absolute;
  border-radius: 8px;
  border: 1px solid #a0753c;
  background: #21140ff0;
  box-shadow: 0 4px 12px #0005;
  display: flex;
  align-items: center;
}
.map-tools {
  right: 12px;
  bottom: 70px;
  flex-direction: column;
}
.map-tools button {
  color: #ffda98;
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
}
.map-tools button + button {
  border-top: 1px solid #ad794955;
}
.map-legend {
  bottom: 10px;
  left: 50%;
  transform: translateX(-50%);
  padding: 8px 13px;
  gap: 13px;
  font-size: 13px;
  white-space: nowrap;
  pointer-events: none;
}
.map-legend b,
.point-list b {
  display: inline-grid;
  place-items: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  color: white;
  line-height: 1;
  margin-right: 4px;
}
.atlas .atlas-index {
  grid-column: 1;
  grid-row: 2;
  padding: clamp(12px, 1.1vw, 20px);
}
.atlas-index .st-row {
  gap: 4px;
}
.atlas-index .st-row small {
  font-size: 12px;
}
.point-list {
  display: grid;
  gap: 8px;
  max-height: clamp(205px, calc(100vh - 435px), 670px);
  overflow: auto;
  margin-top: 12px;
  scrollbar-color: #845332 transparent;
}
.point-list button {
  display: flex;
  gap: 5px;
  align-items: center;
  border: 1px solid transparent;
  padding: 10px 9px;
  border-radius: 7px;
  font-size: 14px;
  background: #ffffff0e;
  color: #fff1da;
}
.point-list button small {
  margin-left: auto;
  white-space: nowrap;
  font-size: 12px;
}
.point-list button[aria-pressed='true'] {
  background: linear-gradient(100deg, #783617, #452617);
  border-color: #cf8e43;
}
.atlas:not(.is-detail) :is(a:not(.primary), button:not(.secondary)):hover {
  color: #fff3c5;
  background-color: #e9b76522;
}
.atlas:not(.is-detail) .point-detail {
  grid-column: 3;
  grid-row: 1 / 3;
  gap: 10px;
  padding: clamp(14px, 1.2vw, 22px);
}
.atlas:not(.is-detail) .point-chapter {
  color: #ffbb61;
}
.atlas:not(.is-detail) .point-copy {
  color: #f3dfc0;
}
.atlas:not(.is-detail) .point-detail .prior {
  background: #fff1d712;
  padding: 6px 9px;
  gap: 5px;
}
.atlas:not(.is-detail) .point-detail .st-line {
  padding-top: 9px;
}
.atlas:not(.is-detail) .point-detail :is(.resource-entry, .linked-task) {
  margin-top: 6px;
}
.atlas:not(.is-detail) .mastery-dial {
  width: 66px;
  height: 66px;
}
.atlas:not(.is-detail) .mastery-dial > div {
  color: #664e3e;
}
.atlas:not(.is-detail) .point-detail a.secondary {
  color: #7c3918;
}
.point-actions:has(> small) {
  flex-direction: column;
  gap: 7px;
}
.point-actions .secondary {
  white-space: nowrap;
}
.point-detail {
  gap: 13px;
  position: relative;
  overflow: hidden;
  scroll-margin-top: 12px;
  outline: none;
}
.point-detail:before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 4px;
  background: linear-gradient(90deg, #b78444, #efcf8d, #a97739);
}
.point-detail:focus-visible {
  outline: none;
  box-shadow: 0 0 0 2px #be914f88;
}
.point-detail .point-chapter {
  color: #906021;
  font-weight: 600;
  letter-spacing: 0.05em;
}
.drawer-close {
  height: 24px;
}
.point-intro {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.point-intro h2 {
  font-size: 26px;
  margin-bottom: 5px;
}
.mastery-dial {
  flex: none;
  width: 75px;
  height: 75px;
  border-radius: 50%;
  background: conic-gradient(var(--tint) var(--fill), #e8e7db 0);
  padding: 5px;
}
.mastery-dial > div {
  height: 100%;
  border-radius: 50%;
  background: var(--paper);
  display: grid;
  place-content: center;
  text-align: center;
  font-size: 11px;
  color: var(--muted);
}
.mastery-dial strong {
  font: bold 21px Georgia, serif;
  color: var(--tint);
}
.point-copy {
  font-size: 14px;
  color: #59402b;
}
.point-copy small {
  display: block;
  margin-top: 5px;
}
.point-copy summary {
  cursor: pointer;
  color: var(--accent);
  font-size: 13px;
}
.point-copy details p {
  border-left: 2px solid #c89142;
  padding-left: 10px;
  margin-top: 7px;
}
.point-detail .prior {
  font-size: 13px;
  background: #f5e6c9;
  border-radius: 8px;
  padding: 8px 12px;
  gap: 10px;
}
.resource-entry,
.resource-entry a,
.linked-task {
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 14px;
  margin-top: 10px;
}
.resource-entry > a {
  flex: 1;
  margin: 0;
  flex-wrap: wrap;
  gap: 2px 6px;
}
.resource-entry > a svg {
  width: 15px;
}
.resource-entry small {
  font-size: 12px;
  margin-left: auto;
  font-variant-numeric: tabular-nums;
}
.resource-entry > svg {
  color: var(--gold);
}
.point-actions {
  display: flex;
  gap: 10px;
  margin-top: 4px;
}
.point-actions .primary {
  flex: 1.25;
}
.point-actions .secondary {
  flex: 1;
}
.point-actions > a,
.point-actions > button {
  padding: 10px 5px;
  font-size: 14px;
}
.point-detail .point-links {
  gap: 5px;
}
.related summary {
  cursor: pointer;
  color: var(--accent);
  font-weight: 600;
}
.related summary .trail-icon {
  margin: 0 7px 0 4px;
}
.related summary small {
  margin-left: 8px;
}
.linked-task {
  justify-content: space-between;
}
.drawer-enter-active {
  transition: transform 0.24s ease, opacity 0.2s;
}
.drawer-enter-from {
  transform: translateX(18px);
  opacity: 0;
}
@media (min-width: 941px) and (max-height: 820px) {
  .atlas:not(.is-detail) .point-detail {
    gap: 7px;
    padding: 13px 15px;
  }
  .atlas:not(.is-detail) .point-detail .st-line {
    padding-top: 6px;
  }
  .atlas:not(.is-detail) .point-detail .resource-entry {
    margin-top: 4px;
  }
}
@media (max-width: 940px) {
  .atlas:not(.is-detail),
  .atlas.is-drill {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto;
    gap: 10px;
  }
  .atlas:not(.is-detail) :is(.atlas-index, .atlas-scene, .point-detail) {
    grid-row: auto;
    grid-column: auto;
  }
  .atlas-filter {
    grid-template-columns: 1fr 2fr auto;
  }
  .atlas-search {
    grid-column: auto;
    grid-row: auto;
  }
  .atlas-scene {
    background: linear-gradient(#2d190d30, #0d080657), var(--atlas-image) center / 183% 100%;
    border: 1px solid var(--bronze);
    border-radius: 10px;
    overflow: hidden;
  }
  .atlas-chart,
  .atlas-empty {
    height: 490px;
  }
  .point-list {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    max-height: 200px;
  }
}
@media (max-width: 650px) {
  .atlas-filter {
    grid-template-columns: 1fr auto;
  }
  .atlas-search {
    grid-column: 1/-1;
    grid-row: 2;
  }
  .atlas-chart,
  .atlas-empty {
    height: 405px;
  }
  .map-legend {
    position: static;
    transform: none;
    border: none;
    border-radius: 0;
    justify-content: space-evenly;
    font-size: 11px;
    gap: 2px;
    padding: 10px 2px;
  }
  .map-tools {
    right: 6px;
    bottom: 46px;
  }
  .map-tools button {
    width: 30px;
    height: 30px;
  }
  .point-list button {
    font-size: 12px;
    gap: 4px;
    padding: 8px 5px;
  }
  .point-list button small {
    font-size: 11px;
  }
  .map-legend b,
  .point-list b {
    width: 15px;
    height: 15px;
    margin-right: 2px;
  }
}
</style>

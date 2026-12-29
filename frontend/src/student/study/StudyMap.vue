<template>
  <StudyShell
    class="study-atlas"
    :title="practice ? '专项训练' : detail ? '知识点详情' : '知识图谱'"
    :course="course"
    :error="error"
    @retry="load"
  >
    <template #summary>
      <button v-if="practice && selected && !stale" class="practice-tutor" @click="tutor=true"><Icon name="spark" /> AI 答疑</button>
      <div v-if="!detail && visible.length" class="st-stat">
        <button v-if="priority && priority!==focus" class="refocus" @click="choose(priority)">回到学习重点</button>
        <router-link class="goal-tower" v-if="data.goal?.recommended?.length && !stale"
          :to="{name:'TowerMap',query:context(local,{kpId:data.goal.recommended[0],from:'graph',abilityId:undefined})}">查看登塔路线 ›</router-link>
      </div>
      <div v-else-if="detail" class="st-row">
        <router-link v-if="course" :to="graphLink(local, focus)"><Icon name="back" /> 全课图谱</router-link>
      </div>
    </template>
    <div v-if="stale" class="st-alert">
      课程服务暂不可用。只读图谱保存于 {{ stale }}。<button @click="load">重新连接</button>
    </div>
    <p v-if="loading" role="status">正在读取知识图谱…</p>
    <div
      v-else-if="data"
      class="atlas"
      :class="{ 'st-grid': selected && !detail, 'network-view':!detail, expanded: expanded && !detail, 'is-detail': detail, 'is-drill': practice }"
      @keydown.esc="closeDrawer"
    >
      <section v-if="!detail" class="map-column">
        <div class="atlas-frame">
          <GoalEditor v-if="!stale" :key="course" :course="course" :goal="data.goal" @saved="applyGoal" @refresh="load"/>
          <div class="atlas-filter">
            <select class="st-input" v-model="chapter" aria-label="筛选章节">
              <option value="">全部章节</option>
              <option v-for="name in chapters" :key="name">{{ name }}</option>
            </select>
            <button class="weak-toggle" :aria-pressed="space" @click="space=!space;graphError=false">{{space?'切至平面':'切至立体'}}</button>
            <button class="weak-toggle expand-graph" :aria-pressed="expanded" @click="expanded=!expanded">{{expanded?'退出大图':'放大查看'}}</button>
            <label class="atlas-search"
              ><Icon name="search" /><input
                type="search"
                v-model.trim="search"
                placeholder="搜索知识点、章节或说明"
                aria-label="搜索知识点"
            /></label>
          </div>
          <div class="map-legend" aria-label="知识点分类">
            <button v-for="(label,key) in categories" :key="key" :aria-expanded="group===key"
              @click="group=group===key?'':key">
              <b :style="{background:tones[key]}"></b>{{label}} <strong>{{groups[key].length}}</strong>{{group===key?'▴':'▾'}}
            </button>
          </div>
          <div v-if="group || search || chapter" class="matches">
            <button v-for="p in listed" :key="p.kpId" :aria-pressed="p.kpId===focus" @click="choose(p.kpId)">
              {{p.label}} · {{p.point.chapter || p.meta}}
            </button>
            <span v-if="!listed.length">暂无匹配知识点</span>
          </div>
          <p v-if="graphError" class="st-alert">图谱暂时无法绘制，请展开上方分类选择知识点。</p>
          <div v-else class="atlas-scene">
            <KnowledgeSpace v-if="space && visible.length && selected" :graph="network" :active="activeId" :focus="focus"
              @choose="choose" @inspect="inspect"/>
            <div
              v-else-if="visible.length && !space"
              class="atlas-chart"
              ref="canvas"
              aria-label="课程先修关系图，可拖动或缩放，上方有可键盘操作的分类列表"
            ></div>
            <div v-else class="atlas-empty">
              {{ data.nodes.length ? '没有匹配的知识点' : '课程暂未配置知识点' }}
              <button v-if="data.nodes.length" class="secondary" @click="resetFilters">清空筛选</button>
            </div>
            <div class="map-tools" v-if="!space && visible.length">
              <button aria-label="放大图谱" title="放大" @click="zoom(1.22)"><Icon name="plus" /></button>
              <button aria-label="缩小图谱" title="缩小" @click="zoom(0.82)"><Icon name="minus" /></button>
              <button aria-label="重置视图" title="重置视图" @click="draw()"><Icon name="compass" /></button>
            </div>
          </div>
        </div>
      </section>
      <DrillPanel
        v-if="practice && selected && !stale"
        :point="selected"
        :course="course"
        :related-count="relatedTasks.length"
        @finished="refreshMastery"
      />
      <GraphInspector v-if="selected && !detail" ref="inspector"
        :graph="network" :active="activeId" :focus="focus" :local="local" :read-only="!!stale"
        :materials="materials" :goal="data.goal" :priority="priority" :radar-hint="radarHint"
        @choose="choose" @inspect="inspect"/>
      <Transition v-if="detail" name="drawer">
        <aside
          v-if="selected"
          class="st-panel point-detail st-stack"
          aria-label="知识点详情"
          tabindex="-1"
        >
          <div class="st-row spread">
            <small class="point-chapter"><Icon name="flag" /> {{ selected.chapter || '课程知识点' }}</small>
          </div>
          <div class="point-intro">
            <div>
              <h2>{{ selected.name }}</h2>
              <span class="st-tag" :class="selected.state">{{ network.index.get('kp:' + focus)?.meta }}</span>
            </div>

          </div>
          <div class="point-copy">
            <PointLesson :point="selected" />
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
              {{ p.name }} · {{ network.index.get('kp:' + p.kpId)?.meta }}
            </button>
          </div>
          <template v-if="!stale">
            <section class="st-line" v-if="materials.length || !practice">
              <h3><Icon name="box" />{{selected.state==='mastered'?'复习资料':'关联资源'}}</h3>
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
                ><Icon name="sword" />{{selected.state==='mastered'?'自选复习':'三题专项'}}</router-link
              >
              <small v-else>{{
                data.unavailable?.includes('drills')
                  ? '专项服务暂不可用'
                  : '练习题还不足三道，可以先看学习资料。'
              }}</small>
              <button class="secondary" @click="tutor = true"><Icon name="spark" />AI 答疑</button>
            </div>
            <div class="st-line st-stack" v-if="!practice">
              <small v-if="room?.status === 'locked'"
                ><Icon name="lock" /> 本局关卡锁定，仍可学习和练习。</small
              >
              <small v-else-if="!run">随时可以在这里学习，登塔进度会单独保存。</small>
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
              </div>
            </div>

          </template>
        </aside>
      </Transition>
      <AiTutorPanel
        v-if="detail && selected && !stale"
        v-model="tutor"
        :knowledge-point-id="focus"
        :knowledge-point-name="selected.name"
        :point-note="selected.description"
        :course-id="course"
      >
        <template #materials>
          <router-link v-for="r of materials.filter(item=>item.canOpen).slice(0,2)" :key="r.kind+r.id" :to="materialLink(local,r,focus)">{{r.title}}　{{ segmentLabel(r) }} ›</router-link>
        </template>
      </AiTutorPanel>
      <div class="st-alert" v-if="detail && !selected">此知识点不存在或已迁移，请返回课程图谱。</div>
    </div>
  </StudyShell>
</template>
<script setup>
import { computed, nextTick, ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { echarts } from '../../utils/echarts'
import { SVGRenderer } from 'echarts/renderers'
import { getStudentId } from '../../utils/authContext'
import KnowledgeSpace from './KnowledgeSpace.vue'
import GraphInspector from './GraphInspector.vue'
import GoalEditor from './GoalEditor.vue'
import PointLesson from './PointLesson.vue'
import {learningNetwork,categories,tones,corePoint} from './learningNetwork'
import './graphTheme.css'
import { mistakeHistory } from './personal'
import {getKnowledgePointDetail} from '../../api'
import AiTutorPanel from '../../components/AiTutorPanel.vue'
import StudyShell from './StudyShell.vue'
import Icon from './TrailIcon.vue'
import { segmentText, materialGroups } from './presentation'
import { nearestRoom, roomFor, trailOptions } from './trailMap'
import DrillPanel from './DrillPanel.vue'
import {
  snapshot,
  latestRun,
  practiceErrors,
  unwrap,
  context,
  pointLink,
  graphLink,
  materialLink,
  backToRun,
  stored,
  readMap,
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
const group=ref('')
// Preserve the radar's recommendation while exploring other nodes. It is not a saved tower goal.
const radarHint = computed(() => {
  const { from, abilityId, radarKpId } = route.query
  const abilities = data.value?.abilities
  if (from !== 'ability-radar' || typeof radarKpId !== 'string' || !Array.isArray(abilities)) return null
  const ability = abilities.find(a => a && String(a.abilityId) === abilityId)
  if (!Array.isArray(ability?.kpIds) || !ability.kpIds.some(id => String(id) === radarKpId)) return null
  return { kpId: radarKpId, name: ability.name }
})
const network=computed(()=>learningNetwork(data.value || {nodes:[]}, radarHint.value?.kpId))
const groups=computed(()=>Object.fromEntries(Object.keys(categories).map(key=>
  [key,network.value.nodes.filter(p=>p.category===key)])))
const visible=computed(()=>network.value.nodes.map(n=>({...n.point,category:n.category})))
const listed=computed(()=>group.value ? groups.value[group.value] : network.value.nodes.filter(({point:p})=>
  (!chapter.value || chapter.value===p.chapter) &&
  [p.name,p.chapter,p.description].join(' ').toLowerCase().includes(search.value.toLowerCase())))
const search = ref(''),
  chapter = ref(''),
  tutor = ref(false),
  canvas = ref()
const practice = computed(() => props.detail && route.query.mode === 'drill')
const byId = computed(() => new Map((data.value?.nodes || []).map((n) => [n.kpId, n])))
const chapters = computed(() => [...new Set(data.value?.nodes.map((p) => p.chapter).filter(Boolean))])
const space=ref(true),inspector=ref(),inspection=ref(''),expanded=ref(false)
const priority = computed(() => corePoint(data.value, radarHint.value?.kpId))
const focus = computed(() => props.detail ? route.params.knowledgePointId : corePoint(data.value, route.query.kpId))
const selected = computed(() => byId.value.get(focus.value))
const prerequisites = computed(() =>
  data.value.edges
    .filter((e) => e.to === focus.value && e.type === 'prerequisite')
    .map((e) => byId.value.get(e.from))
    .filter(Boolean)
)
const materials = computed(() => materialGroups(
  data.value.resources.filter(r => r.kpIds.includes(focus.value)),
  data.value.tasks,
  focus.value
).sort((a, b) => Number(!!segmentLabel(b)) - Number(!!segmentLabel(a))))
const relatedTasks = computed(() => data.value.tasks.filter((t) => t.kpIds.includes(focus.value)))
const evidence = computed(() => mistakes.value.filter((e) => String(e.knowledgePointId) === focus.value))
const activeId=computed(()=>{
  const key=inspection.value
  return key && (network.value.index.has(key)||network.value.links.some(e=>e.id===key)) ? key : 'kp:'+focus.value
})
function inspect(key){
  inspection.value=key
  if(key)inspector.value?.reveal()
}
watch([focus,space],()=>inspect(''))
watch([chapter,search],()=>{group.value=''})
const rooms = computed(() => run.value?.nodes || [])
const room = computed(() => roomFor(rooms.value, focus.value))
const target = computed(() => {
  const n = nearestRoom(rooms.value, focus.value)
  return n ? { ...n, runId: run.value.runId, courseCode: course.value } : null
})
const sourceName = (s) =>
  ({ assessment: '作答评估', study_drill: '专项练习', battle_room: '塔内挑战', diagnosis_room: '诊断结果',
    tower: '登塔挑战', tower_drill: '备战练习', tower_review: '关卡复习', elite_room:'精英战', boss_room:'首领战', quiz:'课程测验' }[
    s
  ] || '个人掌握记录')
function resetFilters() {
  chapter.value = ''
  search.value = ''
  return router.replace({query:{...route.query,filter:undefined}})
}
function closeDrawer(){
  if (props.detail || tutor.value) return
  if (expanded.value) expanded.value=false
  else inspect('')
}
async function choose(kpId, { newGoal = false } = {}) {
  if (props.detail) return router.push(pointLink(local.value, kpId))
  group.value = ''
  chapter.value = ''
  search.value = ''
  inspect('')
  const query = { ...route.query, kpId }
  delete query.filter
  if (newGoal) delete query.radarKpId
  await router.replace({ ...graphLink(local.value, kpId), query })
  await nextTick()
  if (!newGoal) inspector.value?.reveal()
  if (!space.value) draw()
}
function segmentLabel(r) {
  const segment = r.segments?.find((s) => s.kpId === focus.value)
  return segmentText(segment)
}
let chart,
  observer,
  generation = 0
let frame
const graphError = ref(false)
function dispose() {
  cancelAnimationFrame(frame)
  observer?.disconnect()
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
  cancelAnimationFrame(frame)
  frame = requestAnimationFrame(() => {
    try { renderMap() } catch {
      dispose()
      graphError.value = true
    }
  })
}
function renderMap() {
  if (!canvas.value || !data.value) return dispose()
  if (!chart) {
    echarts.use([SVGRenderer])
    chart = echarts.init(canvas.value,null,{renderer:'svg'})
    chart.on('click', (e) => {
      if (e.dataType === 'edge') {
        const link=network.value.links.find(row=>row.from==='kp:'+e.data.source && row.to==='kp:'+e.data.target)
        if(link)inspect(link.id)
      }
      if (e.dataType === 'node' && visible.value.some(p => p.kpId === e.data.id)) choose(e.data.id)
    })
    observer = new ResizeObserver(draw)
    observer.observe(canvas.value)
  }
  if (chart.getWidth() !== canvas.value.clientWidth || chart.getHeight() !== canvas.value.clientHeight) chart.resize()
  chart.setOption(
    trailOptions(
      visible.value,
      network.value.links.map(e=>({...e,from:e.from.slice(3),to:e.to.slice(3)})),
      focus.value,
      rooms.value,
      chart.getWidth(),
      chart.getHeight()
    ),
    true
  )
}
async function applyGoal(result) {
  const ticket=generation
  data.value.goal=result.goal
  const cache=JSON.stringify(['map',student,course.value])
  try {
    const saved=stored(cache)
    if(saved)sessionStorage.setItem(cache,JSON.stringify({...saved,goal:result.goal}))
    localStorage.setItem('tower.goal.changed',JSON.stringify([student,course.value,result.goal.version]))
  } catch { /* The server remains authoritative when browser storage is unavailable. */ }
  group.value=''
  chapter.value=''
  search.value=''
  run.value=null
  const first=corePoint(data.value)
  if(first) await choose(first, { newGoal: true })
  const latest=await latestRun(course.value).catch(()=>null)
  if(ticket===generation && data.value?.goal?.version===result.goal.version && latest?.status==='active' && student===getStudentId())run.value=latest
}
async function load() {
  graphError.value = false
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
      stale.value = saved.time
      data.value = { ...readMap(saved), goal:saved.goal, resources: [], tasks: [] }
    } else {
      data.value = record
      try {
        sessionStorage.setItem(
          cache,
          JSON.stringify({ nodes: record.nodes, edges: record.edges, goal:record.goal, time: new Date().toLocaleString() })
        )
      } catch {}
      const goalVersion=record.goal?.version
      if (!practice.value)
        latestRun(code)
          .then((r) => {
            if (
              ticket === generation && data.value.goal?.version===goalVersion &&
              r?.courseCode === code &&
              r.status === 'active' &&
              student === getStudentId()
            )
              run.value = r
          })
          .catch(() => {})
      if(props.detail && !practice.value) {
        const history=await mistakeHistory(code)
        if (ticket!==generation || student!==getStudentId()) return
        mistakes.value=history.rows
      }
    }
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
watch([visible, focus, rooms,space], () => nextTick(draw))
onMounted(load)
onBeforeUnmount(() => {
  generation++
  dispose()
})
</script>
<style scoped>
@media (prefers-reduced-motion:no-preference) {
  .atlas-chart :deep(path[fill="#ffd452"]) {animation:gold-light 1.7s ease-in-out infinite alternate}
}
@keyframes gold-light {from{filter:drop-shadow(0 0 2px #ffd452)}to{filter:drop-shadow(0 0 10px #ffc033)}}
.point-actions:has(>small){flex-direction:column}
.atlas.expanded {background:linear-gradient(#130c0a73,#130c0aa6),url('../../assets/game/backgrounds/generated/bg-rest-site-study-campfire.jpg') center / cover fixed #1c100d}
.atlas {
  color:var(--ink);
  --gilt: #bd8e49;
}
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
.map-column {
  display: grid;
  gap: 16px;
  min-width: 0;
}
.atlas-frame {
  box-shadow: 0 6px 22px #463d1815;
  border-radius: 16px;
  border: 1px solid #caccb7;
  overflow: hidden;
  background: var(--paper);
}
.atlas-filter {
  display: flex;
  gap: 12px;
  padding: 15px;
  align-items: center;
}
.atlas-filter select {
  width: 27%;
  max-width: 200px;
}
.atlas-search {
  display: flex;
  gap: 9px;
  align-items: center;
  flex: 1;
  background: white;
  padding: 6px 10px;
  border: 1px solid #cbd2c4;
  border-radius: 9px;
  color: #697c74;
  height: 40px;
}
.atlas-search:focus-within {
  outline: 2px solid #b17c25;
}
.atlas-search input {
  color: var(--ink);
  font: inherit;
  font-size: 14px;
  width: 100%;
  border: none;
  outline: none;
}
.atlas-filter .weak-toggle {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 14px;
  padding: 7px 11px;
  border-radius: 9px;
  color: #874919;
  background: #fcf3e4;
  border: 1px solid #e9d5b5;
  white-space: nowrap;
}
.weak-toggle span {
  width: 14px;
  height: 14px;
  border: 1px solid #bd8a58;
  border-radius: 4px;
}
.weak-toggle[aria-pressed='true'] span {
  background: #ad5016;
  box-shadow: inset 0 0 0 2px white;
}
.atlas-scene {
  background: #23150e;
  isolation: isolate;
  position: relative;
}
.atlas-chart,
.atlas-empty {
  width: 100%;
  height: clamp(440px, 55vh, 660px);
}
.atlas-empty {
  display: grid;
  place-content: center;
  gap: 12px;
  text-align: center;
  color: #17382f;
  font-weight: bold;
  background: #f6f6e7a6;
}
.map-tools,
.map-legend {
  position: absolute;
  border-radius: 10px;
  background: #fffdf1f5;
  box-shadow: 0 3px 10px #2f362631;
  display: flex;
  align-items: center;
}
.map-tools {
  right: 16px;
  bottom: 16px;
  flex-direction: column;
}
.map-tools button {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
}
.map-tools button + button {
  border-top: 1px solid var(--line);
}
.map-legend {
  bottom: 16px;
  left: 16px;
  padding: 4px 10px;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 13px;
}
.map-legend button {padding:5px 2px;border-bottom:2px solid transparent;color:#413c2f;font:inherit}
.map-legend button:hover,.map-legend button[aria-expanded='true'] {color:#1c493d;border-color:#1c493d}
.map-legend b {
  display: inline-grid;
  place-items: center;
  min-width: 17px;
  height: 17px;
  border-radius: 50%;
  color: white;
  line-height: 1;
  margin-right: 5px;
}
.matches {display:flex;flex-wrap:wrap;gap:8px;max-height:150px;overflow:auto;padding:10px 16px;background:#211913}
.matches button,.matches span {border:1px solid #846747;border-radius:16px;color:#f9dfad;padding:6px 12px}
.matches button:is(:hover,:focus-visible,[aria-pressed=true]) {background:#553b21;border-color:#e6be73}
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
.point-copy {
  font-size: 14px;
  color: #40594f;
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
  background: #f0f3e9;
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
@media (max-width: 940px) {
  .atlas.is-drill {
    grid-template-columns: minmax(0, 1fr);
  }
  .atlas-chart,
  .atlas-empty {
    height: 430px;
  }
}
@media (max-width: 650px) {
  .atlas-filter {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 8px;
    padding: 10px;
  }
  .atlas-filter select {
    width: 100%;
    max-width: none;
  }
  .atlas-search {
    grid-column: 1/-1;
    grid-row: 2;
  }
  .map-legend {
    position: static;
    border-radius: 0;
    justify-content: space-around;
    gap: 2px;
    padding: 9px 3px;
    font-size: 11px;
  }
  .map-legend b {
    margin-right: 2px;
    width: 14px;
    height: 14px;
    min-width: 14px;
  }
  .map-tools {
    right: 7px;
    bottom: 45px;
  }
  .map-tools button {
    height: 30px;
    width: 30px;
  }
}
.study .practice-tutor,.study .goal-tower {display:inline-flex;gap:8px;align-items:center;border:1px solid #cc9b53;color:#ffe3a2;border-radius:7px;padding:9px 16px;font-size:15px;background:#392415;text-decoration:none;min-height:42px}
.study .practice-tutor:hover,.study .goal-tower:hover {background:#57391d}
.study .st-stat .refocus {padding:9px;color:#f4cc85;font-size:14px}
.study .st-stat {display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.study .network-view .atlas-frame {background:#22170f;border-color:#947043;border-radius:10px}
.study .atlas-filter {background:#271b13;padding:10px 14px;gap:8px}
.study .atlas-filter :is(.weak-toggle,.st-input,.atlas-search) {background:#1c130f;color:#f4dfba;border:1px solid #7b5a38;height:38px;padding:6px 10px;border-radius:6px;font-size:14px}
.study .atlas-filter .atlas-search input {background:transparent;color:#f1e3cc;min-width:0}
.study .atlas-search input::placeholder {color:#c6b69e}
.study .atlas-filter select {color-scheme:dark}
.study .map-legend button {color:#ecddc9;min-height:36px}
.study .map-legend button:is(:hover,[aria-expanded=true]) {color:#ffda8f;border-color:#d9b16c}
.study .network-view .atlas-frame .map-legend {background:#251912;border-top:1px solid #87623b66;padding:2px 10px}
.study .atlas-frame .map-tools button {background:#271b13;color:#ffdfaa}
.study .matches button,.study .matches span {font-size:13px;color:#f9dfad}
@media(max-width:650px){.study .atlas-filter .atlas-search{grid-column:1 / -1}.study .atlas-filter .st-input{width:100%;max-width:none}.study .map-legend button{gap:4px}}
</style>

<template>
  <aside class="inspector st-panel" ref="panel" tabindex="-1" aria-label="图谱详情">
    <template v-if="layer">
      <div class="kicker">
        <span>图层详情</span><button @click="emit('inspect', '')">← 返回知识点</button>
      </div>
      <div class="intel" aria-live="polite">
        <h2>{{ layer.title }}</h2>
        <p>{{ layer.hint }}</p>
        <p>
          当前筛选下共有 {{ layerRows.length }} 个条目。{{
            layer.key === 'history' ? '练习入口和已完成记录分开标注。' : ''
          }}
        </p>
      </div>
      <div class="connections">
        <button v-for="n in layerRows" :key="n.id" @click="visit(n)">
          <span :style="{ color: ink(n) }">{{ types[n.type] }}</span>
          <b>{{ n.type === 'error' ? graph.index.get('kp:' + n.kpId).label : n.label }}</b
          ><small>{{ n.meta }} ›</small>
        </button>
        <p v-if="!layerRows.length">这个图层中还没有对应的资料或记录。</p>
      </div>
    </template>
    <template v-else>
      <div class="kicker">
        <span><i :style="{ background: color }" />{{ edge ? '关联详情' : types[subject.type] }}</span>
        <button v-if="!point" @click="emit('inspect', '')">← 返回知识点</button>
        <span v-else>{{ point.chapter || '当前课程' }}</span>
      </div>
      <div class="intel" aria-live="polite">
        <template v-if="edge">
          <h2>{{ edge.label }}</h2>
          <div class="chain">
            <button @click="visit(from)">{{ from.label }}</button>
            <span>{{ edge.type === 'prerequisite' ? '→' : '—' }}</span>
            <button @click="visit(to)">{{ to.label }}</button>
          </div>
          <p>{{ explanation }}</p>
          <p v-if="to.point">{{ to.point.description }}</p>
          <p v-else-if="to.clip">讲解片段　{{ segmentText(to.clip.segment) }}</p>
          <p v-else-if="to.entry?.description">{{ to.entry.description }}</p>
          <p v-else-if="to.evidence">{{ to.evidence[0]?.stem }}</p>
          <button class="action" @click="visit(to)">查看「{{ to.label }}」详情 →</button>
        </template>
        <template v-else-if="point">
          <div class="insight-title">
            <h2>{{ point.name }}</h2>
            <span :style="{ color }">{{ states[point.state].slice(2) }}</span>
          </div>
          <div class="measure">
            <span>掌握度</span>
            <div>
              <i :style="{ background: color, width: subject.meta === '未评估' ? '0%' : subject.meta }" />
            </div>
            <strong :style="{ color }">{{ subject.meta }}</strong>
          </div>
          <p>{{ point.description || '该知识点尚未添加说明。' }}</p>
          <div v-if="suggestion?.point.kpId === point.kpId" class="focus-advice">
            <strong>个性化建议</strong>
            <p>{{ suggestion.reason }}</p>
            <router-link v-if="suggestion.clip" :to="materialLink(local, suggestion.clip.video, point.kpId)">
              回看讲解　{{ segmentText(suggestion.clip.segment) }} ↗
            </router-link>
          </div>
          <div class="routes" v-if="!readOnly">
            <router-link class="action" :to="pointLink(local, point.kpId)">完整详情</router-link>
            <router-link v-if="point.canDrill" :to="pointLink(local, point.kpId, true)">{{
              point.state === 'mastered' ? '自选复习' : '练三题'
            }}</router-link>
            <button @click="emit('tutor')">AI 答疑</button>
          </div>
          <div v-if="!readOnly" class="minor">
            <router-link :to="tower">查看登塔关卡 ↗</router-link>
            <small v-if="point.updatedAt">更新于 {{ dateLabel(point.updatedAt) }}</small>
          </div>
        </template>
        <template v-else>
          <h2>{{ subject.label }}</h2>
          <template v-if="subject.type === 'resource'">
            <p>
              {{ subject.resource.title }} ·
              {{ subject.resource.kind === 'lesson' ? '课程课时' : '课程资料' }}
            </p>
            <p v-if="subject.clip">对应片段　{{ segmentText(subject.clip.segment) }}</p>
            <p v-if="subject.resource.durationSec">
              已观看 {{ timeLabel(subject.resource.uniqueSec || 0) }} /
              {{ timeLabel(subject.resource.durationSec) }}
            </p>
            <router-link
              v-if="subject.clip || subject.resource.canOpen"
              class="action"
              :to="materialLink(local, subject.clip?.video || subject.resource, subject.kpId)"
              >{{ subject.clip ? '播放对应切片' : '打开资料' }} ↗</router-link
            >
            <p v-else>当前资料暂不可用</p>
          </template>
          <template v-else-if="subject.type === 'error'">
            <p>{{ base.name }} · 本课累计答错 {{ subject.evidence.length }} 次</p>
            <div v-for="item in subject.evidence.slice(0, 3)" :key="item.key" class="log-row">
              <small>{{ item.source }} · {{ dateLabel(item.createTime) }}</small>
              <p>{{ item.stem || '原题已下架' }}</p>
              <p>我的作答　{{ item.studentAnswer ?? '未作答' }}</p>
              <p v-if="item.explanation">{{ item.explanation }}</p>
            </div>
            <router-link
              class="action"
              :to="{
                name: 'TaskList',
                params: { courseCode: context(local).courseId },
                query: context(local, { tab: 'mistakes', reviewPoint: subject.kpId }),
              }"
              >打开本知识点错题本 ↗</router-link
            >
          </template>
          <template v-else-if="subject.type === 'drill'">
            <p>本知识点的三题专项仅更新个人掌握记录，不计入课程成绩。</p>
            <p v-if="!subject.prior.length">近期没有该知识点的练习记录。</p>
            <div v-for="d in subject.prior.slice(0, 3)" :key="d.attemptId" class="log-row">
              <small>{{ dateLabel(d.finishedAt) }}</small>
              <p>答对 {{ d.correctCount }} / 3 题　掌握度 {{ d.masteryAfter }}%</p>
            </div>
            <router-link v-if="base.canDrill" class="action" :to="pointLink(local, subject.kpId, true)"
              >进入专项练习 →</router-link
            >
          </template>
          <template v-else-if="subject.type === 'task'">
            <p>{{ typeName(subject.entry.taskType) }} · {{ subject.meta }}</p>
            <p>{{ subject.entry.description || '查看任务详情了解要求。' }}</p>
            <p>截止时间　{{ dateLabel(subject.entry.deadline) || '不限时' }}</p>
            <p v-if="subject.entry.score">满分　{{ subject.entry.score }} 分</p>
            <router-link class="action" :to="taskLink(local, subject.entry.taskNo)"
              >查看任务与提交记录 →</router-link
            >
          </template>
          <template v-else-if="subject.type === 'skill'">
            <p>{{ subject.entry.description || '本项能力由下方关联的知识点共同支撑。' }}</p>
            <p>共映射 {{ subject.entry.kpIds.length }} 个知识点，点击下方条目查看个人掌握度。</p>
            <router-link
              class="action"
              :to="{
                name: 'DataCenter',
                query: {
                  courseId: context(local).courseId,
                  tab: 'ability',
                  abilityId: subject.entry.abilityId,
                },
              }"
              >查看能力雷达 ↗</router-link
            >
          </template>
        </template>
      </div>
      <div class="connections" v-if="!edge">
        <h3>
          直接关联 <span>{{ connections.length }}</span>
        </h3>
        <p v-if="!connections.length">当前范围内暂无直接关联。</p>
        <button v-for="row in connections" :key="row.edge.id" @click="visit(row.node)">
          <span :style="{ color: ink(row.node) }">{{ row.label }}</span>
          <b>{{ row.node.type === 'error' ? '查看错题' : row.node.label }}</b
          ><small>{{ row.node.meta }} ›</small>
        </button>
      </div>
    </template>
  </aside>
</template>
<script setup>
import { computed, ref, nextTick, watch } from 'vue'
import { context, pointLink, taskLink, materialLink, typeName, states } from './api'
import { segmentText, timeLabel, dateLabel } from './presentation'
import { types } from './learningNetwork'
import { palette } from './trailMap'
const ink = (n) =>
  n.point
    ? palette[n.point.state]
    : { skill: '#6a448c', resource: '#146478', task: '#2c5387', drill: '#166253', error: '#a3311c' }[
        n.type
      ] || '#704623'
const props = defineProps({
  graph: Object,
  layer: Object,
  active: String,
  focus: String,
  suggestion: Object,
  local: Object,
  tower: Object,
  readOnly: Boolean,
})
const emit = defineEmits(['inspect', 'choose', 'tutor'])
const panel = ref()
const layerRows = computed(() =>
  props.graph.nodes.filter(
    (n) =>
      props.layer.layers.includes(n.type) ||
      (n.type === 'knowledge' && ['all', 'path'].includes(props.layer.key))
  )
)
const edge = computed(() => props.graph.links.find((e) => e.id === props.active))
const from = computed(() => props.graph.index.get(edge.value?.from))
const to = computed(() => props.graph.index.get(edge.value?.to))
const subject = computed(
  () => props.graph.index.get(props.active) || props.graph.index.get('kp:' + props.focus)
)
const base = computed(() => props.graph.index.get('kp:' + subject.value.kpId)?.point)
const point = computed(() => !edge.value && subject.value.point)
const color = computed(() => ink(to.value || subject.value))
const connections = computed(() =>
  props.graph.neighbours.get(subject.value.id).map((edge) => {
    const incoming = edge.to === subject.value.id
    const node = props.graph.index.get(incoming ? edge.from : edge.to)
    const label = edge.type === 'prerequisite' ? (incoming ? '先修' : '后续') : types[node.type]
    return { node, edge, label }
  })
)
const explanation = computed(() => {
  if (!edge.value) return ''
  const a = '「' + from.value.label + '」',
    b = '「' + to.value.label + '」'
  return {
    prerequisite:
      a +
      '是' +
      b +
      '的先修知识。' +
      (from.value.point?.state === 'mastered' ? '你已经掌握这项基础。' : '学习后续内容前可先查看基础讲解。'),
    related: a + ' 与 ' + b + ' 在课程中直接关联。',
    skill: a + '支持课程能力' + b + '。',
    resource: b + ' 包含 ' + a + ' 的学习材料。',
    task: '任务 ' + b + ' 考查 ' + a + '，当前状态为' + to.value.meta + '。',
    error: '你在 ' + a + ' 的相关题目中累计答错 ' + (to.value.evidence?.length || 0) + ' 次。',
    drill: '这组三题专项针对 ' + a + '，成绩只用于个人学习反馈。',
    material: '课程任务 ' + a + ' 指定使用 ' + b + '。请从任务入口查看完成要求。',
  }[edge.value.type]
})
function visit(n) {
  if (n.type === 'knowledge') emit('choose', n.kpId)
  else emit('inspect', n.id)
}
function reveal() {
  nextTick(() => {
    if (!panel.value) return
    panel.value.scrollTop = 0
    panel.value.focus({ preventScroll: true })
    if (window.innerWidth <= 940) panel.value.scrollIntoView({ block: 'start' })
  })
}
watch(() => props.active, reveal)
defineExpose({ reveal })
</script>
<style scoped>
.study .inspector {
  border-top: 4px solid #b77c32;
  padding: 20px 21px;
  scrollbar-color: #bca384 #f6ead4;
  max-height: calc(clamp(430px, 52vh, 790px) + 260px);
  overflow: auto;
  color: #392519;
  outline: none;
}
.kicker,
.insight-title,
.measure,
.minor,
.routes,
.chain {
  display: flex;
  align-items: center;
  gap: 10px;
  justify-content: space-between;
}
.kicker,
.inspector small,
.connections span {
  font-size: 12px;
  color: #725c4d;
}
.kicker i {
  display: inline-block;
  width: 7px;
  height: 7px;
  background: #63c7ff;
  border-radius: 50%;
  margin-right: 8px;
}
.intel {
  display: grid;
  gap: 15px;
  margin: 19px 0;
}
.study .inspector h2 {
  font: 700 24px/1.32 'STZhongsong', SimSun, serif;
  color: #311d12;
}
.insight-title span {
  font-size: 13px;
  white-space: nowrap;
}
.inspector p {
  font-size: 14px;
  color: #493222;
  line-height: 1.85;
}
.measure {
  font-size: 13px;
  color: #84674f;
}
.measure div {
  height: 4px;
  flex: 1;
  border-radius: 5px;
  background: #dfcfb4;
}
.measure i {
  display: block;
  height: 100%;
  border-radius: 5px;
}
.measure strong {
  font: 600 16px Arial;
}
.focus-advice,
.log-row {
  padding: 13px 15px;
  background: #f5e3c5;
  border-left: 2px solid #bb7336;
  border-radius: 3px;
}
.focus-advice strong {
  font-size: 13px;
  color: #733b16;
}
.focus-advice p {
  margin: 4px 0 6px;
}
.study .inspector :is(a, button) {
  color: #8b431e;
  font-size: 13px;
}
.study .inspector :is(a, button):hover {
  color: #b2450d;
}
.routes {
  flex-wrap: wrap;
  justify-content: flex-start;
}
.study .inspector .action,
.study .routes :is(a, button) {
  border: 1px solid #bf965c;
  background: #fff9ea;
  color: #753618;
  padding: 8px 13px;
  text-align: center;
  border-radius: 5px;
}
.study .inspector .action {
  background: linear-gradient(#b45a24, #78301b);
  border-color: #de9e50;
  color: #fff4d9;
  font-weight: 600;
}
.study .inspector .action:hover {
  background: #813315;
  color: #fff4d9;
}
.study .connections h3 {
  color: #422616;
  padding: 14px 0 9px;
  border-top: 1px solid #d3b995;
  font-size: 15px;
}
.study .connections button {
  display: grid;
  grid-template-columns: 64px 1fr auto;
  gap: 7px;
  padding: 10px 0;
  width: 100%;
  align-items: center;
  color: #432710;
  border-bottom: 1px solid #dfc9a8;
}
.study .connections button:hover {
  background: #f5e3c5;
}
.connections b {
  font-weight: 400;
}
@media (max-width: 940px) {
  .study .inspector {
    max-height: none;
    padding: 18px;
  }
}
</style>

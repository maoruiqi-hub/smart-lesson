<template>
  <aside class="inspector st-panel" ref="panel" tabindex="-1" aria-label="图谱详情">
    <div class="kicker">
      <span>{{ edge ? '知识关系' : point.chapter || '课程知识点' }}</span>
      <button v-if="edge" @click="emit('inspect','')">返回知识点</button>
      <span v-else :style="{ color:subject.color }">●　{{ categories[subject.category] }}</span>
    </div>
    <div aria-live="polite">
      <template v-if="edge">
        <h2>{{ edge.label }}</h2>
        <div class="chain">
          <button @click="emit('choose',from.kpId)">{{ from.label }}</button>
          <span>{{ edge.type==='prerequisite' ? '→' : '—' }}</span>
          <button @click="emit('choose',to.kpId)">{{ to.label }}</button>
        </div>
        <p>{{ edge.type==='prerequisite' ? `学习「${to.label}」前，先理解「${from.label}」。` : '这两个知识点在课程中相互关联。' }}</p>
        <PointLesson :point="to.point" dark />
      </template>
      <template v-else>
        <h2>{{ point.name }}</h2>
        <div v-if="reason" class="reason">{{ reason }}</div>
        <PointLesson :point="point" dark />
        <section v-if="resources.length && !readOnly" class="sources">
          <h3>配套资料</h3>
          <router-link v-for="r of resources" :key="r.kind+r.id" :to="materialLink(local,r,focus)">
            <Icon :name="r.media==='video' ? 'play' : 'note'" />{{ r.title }}
            <span>{{ segmentText(r.segments?.find(s => s.kpId === focus)) }} ›</span>
          </router-link>
        </section>
        <section class="connections" v-if="links.length">
          <h3>知识脉络</h3>
          <button v-for="e in links" :key="e.id" @click="emit('choose',other(e).kpId)">
            <span>{{ e.type !== 'prerequisite' ? '关联' : e.to === subject.id ? '先修' : '后续' }}</span>
            <b>{{ other(e).label }}</b><small :style="{color:other(e).color}">{{ categories[other(e).category] }}　›</small>
          </button>
        </section>
      </template>
    </div>
    <div v-if="!edge && !readOnly" class="practice">
      <router-link v-if="point.canDrill" :to="pointLink(local, point.kpId, true)"><Icon name="sword" /> 练一练　·　3 题</router-link>
      <small v-else>该知识点暂时没有足够的可用练习题。</small>
    </div>
  </aside>
</template>
<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { pointLink, materialLink } from './api'
import { segmentText } from './presentation'
import { categories } from './learningNetwork'
import PointLesson from './PointLesson.vue'
import Icon from './TrailIcon.vue'
const props = defineProps({graph:Object,active:String,focus:String,priority:String,radarHint:Object,local:Object,readOnly:Boolean,materials:Array,goal:Object})
const emit = defineEmits(['choose','inspect'])
const panel = ref()
const subject = computed(() => props.graph.index.get('kp:'+props.focus))
const point = computed(() => subject.value.point)
const edge = computed(() => props.graph.links.find(e => e.id===props.active))
const from = computed(() => props.graph.index.get(edge.value.from))
const to = computed(() => props.graph.index.get(edge.value.to))
const other = e => props.graph.index.get(e.from===subject.value.id ? e.to : e.from)
const resources = computed(() => props.materials?.filter(item => item.canOpen) || [])
const links = computed(() => [...props.graph.neighbours.get(subject.value.id)].sort((a,b) =>
  Number(b.to === subject.value.id) - Number(a.to === subject.value.id)))
const reason = computed(() => {
  if (props.radarHint?.kpId === props.focus) {
    const action = point.value.state === 'mastered' ? '拓展练习' : '重点练习'
    return `能力雷达推荐 · ${props.radarHint.name} · ${action}`
  }
  if (subject.value.category === 'recommended' && props.goal?.recommended?.includes(props.focus)) {
    const what = point.value.state === 'mastered' ? '已掌握，按目标复习' : '按目标优先学习'
    return `${props.goal?.source === 'ai' ? 'AI 推荐' : '目标推荐'} · ${what}`
  }
  if (props.priority !== props.focus || subject.value.category === 'mastered') return ''
  return point.value.mastery == null ? '建议先从这里入门' : '根据你的作答记录，建议先巩固这一节。'
})
function reveal() {
  nextTick(() => {
    if (!panel.value) return
    panel.value.scrollTop = 0
    panel.value.focus({ preventScroll: true })
    if (window.innerWidth <= 940) panel.value.scrollIntoView({ block: 'start' })
  })
}
watch(() => props.active, () => { if (panel.value) panel.value.scrollTop = 0 })
defineExpose({ reveal })
</script>
<style scoped>
.study .network-view .inspector {background:linear-gradient(140deg,#362419,#211812 56%,#211810);border:1px solid #a37a46;box-shadow:inset 0 0 0 4px #22170faa,inset 0 0 0 5px #91684155,0 12px 32px #130b0577;border-radius:10px;min-width:0;color:#edddc5;padding:22px 24px 0;position:sticky;top:12px;max-height:calc(100dvh - 24px);overflow:auto;scrollbar-color:#936c41 #261a11;outline:none;scroll-margin-top:8px}
.inspector .kicker,.inspector .chain,.inspector .sources a,.inspector .connections button {display:flex;gap:10px;align-items:center;font-size:14px;color:#dfbf8a}
.inspector .kicker {justify-content:space-between;font-size:13px;letter-spacing:.08em}
.study .inspector h2 {font:700 30px/1.25 'STSong','SimSun',serif;color:#ffebc4;margin:12px 0 14px;border-bottom:1px solid #97704877;padding-bottom:13px;overflow-wrap:anywhere}
.inspector .reason {font-size:13px;line-height:1.7;color:#ffd479;margin-bottom:10px}
.study .inspector h3 {color:#e5bd80;font-size:14px;margin:15px 0 5px;letter-spacing:.1em}
.inspector .chain button,.inspector .kicker button {color:#ffd689;min-height:40px}
.study .inspector .sources a,.study .inspector .connections button {width:100%;border-bottom:1px solid #85603b5e;min-height:38px;padding:7px 0;text-align:left;overflow-wrap:anywhere;text-decoration:none}
.inspector .connections span,.inspector .connections small,.inspector .sources span {font-size:12px}
.inspector .connections b {font-weight:500;color:#f9e6cc;flex:1}
.inspector .sources span {margin-left:auto}
.study .inspector .sources a:hover,.study .inspector .connections button:hover {background:#e5b45213}
.inspector .practice {position:sticky;bottom:0;padding:16px 0 20px;background:linear-gradient(transparent,#251a12 15%)}
.study .inspector .practice a {display:flex;gap:10px;align-items:center;justify-content:center;min-height:45px;font-weight:700;text-decoration:none;color:#291806;border:1px solid #f8d892;border-radius:6px;box-shadow:inset 0 0 0 2px #8e551955,0 4px 12px #140a044d;background:linear-gradient(#ffe2a1,#d99b48)}
.inspector .practice a:hover {filter:brightness(1.12)}
@media(max-width:940px){.study .network-view .inspector{position:static;max-height:none;padding:18px 18px 0}.inspector .practice{position:static}}
</style>

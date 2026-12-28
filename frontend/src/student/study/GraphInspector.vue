<template>
  <aside class="inspector st-panel" ref="panel" tabindex="-1" aria-label="图谱详情">
    <div class="kicker">
      <span><i :style="{background:color}"/>{{edge?'关联详情':'知识点'}}</span>
      <button v-if="edge" @click="emit('inspect','')">返回知识点</button>
      <span v-else>{{point.chapter}}</span>
    </div>
    <div class="intel" aria-live="polite">
      <template v-if="edge">
        <h2>{{edge.label}}</h2>
        <div class="chain">
          <button @click="emit('choose',from.kpId)">{{from.label}}</button>
          <span>{{edge.type==='prerequisite'?'→':'—'}}</span>
          <button @click="emit('choose',to.kpId)">{{to.label}}</button>
        </div>
        <p>{{edge.type==='prerequisite'?'建议先理解前一知识点，再学习后一知识点。':'这两个知识点在课程中相互关联。'}}</p>
      </template>
      <template v-else>
          <div class="insight-title">
            <h2>{{ point.name }}</h2>
            <span :style="{ color }">{{ categories[subject.category] }}</span>
          </div>
          <div class="measure">
            <span>掌握度</span>
            <div>
              <i :style="{ background: color, width: subject.meta === '未评估' ? '0%' : subject.meta }" />
            </div>
            <strong :style="{ color }">{{ subject.meta }}</strong>
          </div>
          <p>{{ point.description || '该知识点尚未添加说明。' }}</p>
          <div class="routes" v-if="!readOnly">
            <router-link class="action" :to="pointLink(local, point.kpId)">完整详情</router-link>
            <router-link v-if="point.canDrill" :to="pointLink(local, point.kpId, true)">{{
              point.state === 'mastered' ? '自选复习' : '练三题'
            }}</router-link>
            <button @click="emit('tutor')">AI 答疑</button>
          </div>
          <div v-if="!readOnly" class="minor">
            <router-link :to="tower">查看登塔关卡 ↗</router-link>
          </div>
      </template>
    </div>
    <div class="connections" v-if="!edge">
      <button v-for="e in graph.neighbours.get(subject.id)" :key="e.id" @click="emit('choose',other(e).kpId)">
        <span>{{e.type==='prerequisite'?(e.to===subject.id?'先修':'后续'):'关联'}}</span>
        <b>{{other(e).label}}</b><small :style="{color:other(e).color}">{{categories[other(e).category]}} ›</small>
      </button>
    </div>
  </aside>
</template>
<script setup>
import {computed,nextTick,ref,watch} from 'vue'
import {pointLink} from './api'
import {categories} from './learningNetwork'
const props=defineProps({graph:Object,active:String,focus:String,local:Object,readOnly:Boolean,tower:Object})
const emit=defineEmits(['choose','inspect','tutor'])
const panel=ref()
const subject=computed(()=>props.graph.index.get('kp:'+props.focus))
const point=computed(()=>subject.value.point)
const color=computed(()=>subject.value.color)
const edge=computed(()=>props.graph.links.find(e=>e.id===props.active))
const from=computed(()=>props.graph.index.get(edge.value.from))
const to=computed(()=>props.graph.index.get(edge.value.to))
const other=e=>props.graph.index.get(e.from===subject.value.id?e.to:e.from)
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

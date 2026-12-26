<template>
  <p v-if="current">只调整接下来的挑战，已通过的关卡、生命、金币和背包都会保留。</p>
  <p v-else>结合首关表现安排挑战，选好难度就出发。</p>
  <div class="paths">
    <button v-for="mode in journey.options" :key="mode.key" :disabled="busy || current===mode.key || blocked(mode)"
      class="path" @click="emit('choose',mode.key)">
      <Stamp :id="icons[mode.key]"/>
      <span><b>{{ modeNames[mode.key] }}</b><small>{{ notes[mode.key] }}</small></span>
      <strong>{{ current===mode.key ? '当前' : blocked(mode) ? '不可选' : '›' }}</strong>
    </button>
  </div>
  <small v-if="current && journey.options.some(blocked)">部分难度已不适合当前进度，暂时无法切换。</small>
  <small v-else-if="!current">之后也可以在塔图中切换难度。</small>
</template>
<script setup>
import { computed } from 'vue'
import Stamp from '../camp/Stamp.vue'
import { modeNames } from './model'
const props=defineProps({journey:Object,cleared:Number,busy:Boolean})
const emit=defineEmits(['choose'])
const current=computed(()=>props.journey.difficulty)
const icons={easy:2,medium:7,hard:14}
const notes={easy:'从基础题入手，巩固常用解法',medium:'试试进阶题，练习灵活运用',hard:'挑战高难题，迎战更多精英'}
const blocked=mode=>!!current.value && mode.total<=props.cleared
</script>
<style scoped>
.paths{display:grid;gap:10px}
.ember .path{display:grid;grid-template-columns:auto 1fr auto;align-items:center;gap:15px;text-align:left;background:#131e1dd9;border:1px solid #9373479e;padding:14px 17px;border-radius:5px;color:#efd6a1;cursor:pointer}
.path span{display:grid;gap:4px}.path b{font:600 21px 'STSong','SimSun',serif}.path small{font-size:13px;color:#c2bbaa}.path strong{white-space:nowrap;font-size:15px}
.path .stamp{width:32px;height:32px}.path:disabled{opacity:.55;cursor:default}.path:hover:enabled,.path:focus-visible{background:#393222;border-color:#e3b56c}
@media(max-width:480px){.ember .path{grid-template-columns:1fr auto;gap:6px;padding:12px}.path .stamp{display:none}.path small{font-size:13px}}
</style>

<template>
  <ul class="shelf" aria-label="全部成就">
    <li v-for="item in ordered" :key="item.id" :class="{ earned:item.earned }">
      <Insignia :item="item" />
      <div class="inscription">
        <h3>{{ item.name }}</h3>
        <p>{{ item.description }}</p>
        <span v-if="item.earned" class="date">已达成　{{ date(item.earnedAt) }}</span>
        <div v-else-if="item.goal > 1" class="track">
          <progress :value="item.progress" :max="item.goal" :aria-label="item.name + '进度'" />
          {{ item.progress }} / {{ item.goal }}
        </div>
        <span v-else class="locked">
          <svg aria-hidden="true" width="12" height="14" viewBox="0 0 12 14" fill="none" stroke="currentColor" stroke-width="1.4"><rect x="1" y="6" width="10" height="7" rx="1.5"/><path d="M3 6V4a3 3 0 0 1 6 0v2M6 9v2"/></svg>未解锁
        </span>
      </div>
    </li>
  </ul>
</template>
<script setup>
import { computed } from 'vue'
import Insignia from './Insignia.vue'
const props = defineProps({ items: { type: Array, required: true } })
const time = value => value == null ? 0 : new Date(value).getTime() || 0
const date = value => time(value) ? new Date(value).toLocaleDateString('zh-CN',{year:'numeric',month:'2-digit',day:'2-digit'}) : ''
const ordered = computed(() => [...props.items].sort((a,b) =>
  Number(!!b.earned) - Number(!!a.earned) || time(b.earnedAt) - time(a.earnedAt) ||
  (b.progress / b.goal || 0) - (a.progress / a.goal || 0)))
</script>
<style scoped>
.shelf {padding:0;margin:0;display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,295px),1fr));gap:12px;list-style:none}
.shelf li {display:flex;align-items:center;gap:15px;min-width:0;padding:15px 16px;min-height:122px;border:1px solid #65513c;border-radius:8px;background:linear-gradient(115deg,#382d24a3,#241e19);position:relative;box-shadow:inset 0 1px #ffffff06;transition:border-color .2s,background-color .2s}
.shelf li:before,.shelf li:after {content:'';position:absolute;width:8px;height:8px;border-color:#aa865599;border-style:solid}
.shelf li:before {left:5px;top:5px;border-width:1px 0 0 1px}
.shelf li:after {right:5px;bottom:5px;border-width:0 1px 1px 0}
.shelf li.earned {background:radial-gradient(circle at 16% 50%,#d2944040,transparent 42%),linear-gradient(110deg,#4b301c,#2d2017);border-color:#c5964b;box-shadow:inset 0 0 0 3px #2c20159e,inset 0 0 0 4px #c6a35b33}
.shelf li.earned:before,.shelf li.earned:after {border-color:#ffe4a1}
.shelf li:hover {border-color:#f1c981;background-color:#5a442c}
.inscription {min-width:0;flex:1}
.shelf .inscription h3 {margin:0;font:700 19px/1.4 'STSong','SimSun',serif;color:#e3d6c2;letter-spacing:.05em;overflow-wrap:anywhere}
.shelf .earned h3 {color:#ffdf94}
.shelf .inscription p {font:14px/1.5 'Microsoft YaHei',sans-serif;color:#d7c6ae;margin:4px 0 9px;overflow-wrap:anywhere}
.date,.locked,.track {font-size:12px;color:#c2b39d;display:flex;align-items:center;gap:7px}
.shelf .date {color:#fac876}
.track progress {height:5px;width:60%;border:none;appearance:none}
.track progress::-webkit-progress-bar {background:#554638;border-radius:4px}
.track progress::-webkit-progress-value {background:linear-gradient(90deg,#b97730,#ffdf91);border-radius:4px}
@media(max-width:640px){.shelf li{min-height:100px;padding:12px}.shelf .insignia{width:60px}}
</style>

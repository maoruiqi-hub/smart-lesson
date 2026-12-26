<template>
  <section class="hall-guide" aria-label="大厅指引">
    <h3>大厅里的六个入口</h3>
    <p>靠近后按 <kbd>F</kbd>，或直接点按场景里的摆件。点左上角头像查看成长档案，点右上角奖杯进入限时悬赏。</p>
    <ul>
      <li v-for="item in entries" :key="item.id">
        <svg v-if="item.sprite.type==='baked'" :viewBox="bounds(item)" aria-hidden="true">
          <image :href="asset(hall.layers.themes.day.background)" :width="hall.world.width" :height="hall.world.height"/>
        </svg>
        <img v-else :src="asset(item.sprite.idle)" alt="">
        <div>
          <small>{{ locations[item.target.action] }}</small>
          <strong>{{ item.name }}</strong>
        </div>
      </li>
    </ul>
  </section>
</template>

<script setup>
import { hall, asset } from './assets'

const locations = {
  tasks:'北墙左侧 · 任务木牌',
  map:'北墙中央 · 星月大门',
  achievements:'北墙右侧 · 勋章木牌',
  graph:'左侧 · 沙盘',
  mistakes:'左下角 · 练功木桩',
  resources:'右侧 · 藏书架',
}
const entries = Object.keys(locations).map(action => hall.entities.find(item => item.target.action === action))

// The gate is part of the background. Crop it using the same anchor as the scene.
function bounds({ x, y, renderWidth:w, renderHeight:h, anchor }) {
  return [x-w*anchor.x, y-h*anchor.y, w, h].join(' ')
}
</script>

<style scoped>
.hall-guide h3,.hall-guide p {margin:0 0 10px}
.hall-guide ul {display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin:0;padding:0}
.hall-guide li {display:flex;align-items:center;gap:10px;border:1px solid var(--line);border-radius:12px;padding:12px;background:#ffffff08}
.hall-guide img,.hall-guide svg {width:54px;height:54px;object-fit:contain;flex:none}
.hall-guide small,.hall-guide strong {display:block}
.hall-guide small {color:var(--dim);font-size:13px;line-height:1.5}
.hall-guide strong {color:var(--gold);font-size:17px}
@media(max-width:810px){
  .hall-guide li {padding:7px;gap:6px}
  .hall-guide img,.hall-guide svg {width:38px;height:38px}
  .hall-guide small {font-size:12px}
  .hall-guide strong {font-size:15px}
}
@media(max-width:650px){.hall-guide ul{grid-template-columns:repeat(2,1fr)}}
@media(max-width:450px){.hall-guide li{flex-direction:column;text-align:center}}
</style>

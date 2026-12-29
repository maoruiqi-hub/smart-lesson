<template>
  <span class="insignia" :class="{ dormant: !item.earned }" :style="{ '--gem': hue }" aria-hidden="true">
    <BountyMedal v-if="medals[item.medal]" :kind="item.medal" :title="item.name" />
    <img v-else-if="item.icon && asset(item.icon)" :src="asset(item.icon)" alt="" />
    <template v-else>
      <svg viewBox="0 0 100 110" fill="none">
        <defs>
          <linearGradient :id="uid" x1=".2" y1="0" x2=".74" y2="1">
            <stop stop-color="#fff7cd"/><stop offset=".27" stop-color="#df9f42"/>
            <stop offset=".5" stop-color="#fff0ae"/><stop offset=".8" stop-color="#a45e1b"/><stop offset="1" stop-color="#ffe49b"/>
          </linearGradient>
        </defs>
        <g :stroke="gold" stroke-linejoin="round">
          <path d="M28 64 15 103 34 95 43 107 50 77 57 107 66 95 85 103 72 64" fill="var(--gem)" stroke-width="2"/>
          <path v-if="shield" d="M50 2 68 11 93 15 92 50Q90 77 50 98 10 77 8 50L7 15 32 11Z" fill="#482817" stroke-width="3"/>
          <path v-else d="M50 1 62 12 81 11 84 27 98 42 90 57 90 74 73 80 62 94 50 89 38 94 27 80 10 74 10 57 2 42 16 27 19 11 38 12Z" fill="#462916" stroke-width="2"/>
          <circle cx="50" cy="48" r="37.5" stroke-width="6" fill="var(--gem)" />
          <circle cx="50" cy="48" r="32.5" stroke-width="1.3" stroke-dasharray="1 3" />
          <path v-for="angle in [0,90,180,270]" :key="angle" :transform="`rotate(${angle} 50 48)`" d="M50 3 54 10 50 17 46 10Z" :fill="gold"/>
          <path d="M50 75 53 81 59 82 54 86 55 92 50 89 45 92 46 86 41 82 47 81Z" :fill="gold" />
        </g>
      </svg>
      <svg v-if="item.id==='atlas'" class="stars" viewBox="0 0 50 50" stroke="#ffe8a4" fill="#fff3ba">
        <path d="M7 25 23 8 42 16 31 40 7 25 42 16" stroke-width="2.2" fill="none"/>
        <circle v-for="[x,y] in [[7,25],[23,8],[42,16],[31,40],[19,31]]" :key="x" :cx="x" :cy="y" r="3.5" />
      </svg>
      <Stamp v-else :id="index" />
    </template>
  </span>
</template>
<script setup>
import { computed, useId } from 'vue'
import { asset } from '../hall/assets'
import Stamp from '../camp/Stamp.vue'
import BountyMedal, { medals } from '../study/BountyMedal.vue'
import { stamps } from './badges'
const props = defineProps({ item: { type: Object, required: true } })
const uid = useId(), gold = `url(#${uid})`
const index = computed(() => stamps[props.item.id] ?? 14)
const shield = computed(() => ['hard', 'hunter', 'scholar', 'practice', 'devotion', 'atlas'].includes(props.item.id))
const hue = computed(() => ['#793b23','#155653','#772a31','#343c80','#594278','#0e5969'][index.value % 6])
</script>
<style scoped>
.insignia {position:relative;display:block;width:74px;aspect-ratio:10/11;flex:none;filter:drop-shadow(0 4px 4px #0e060499)}
.insignia.dormant {filter:grayscale(.93) sepia(.28) brightness(.78) drop-shadow(0 3px 2px #10080699)}
.insignia :is(svg,img) {display:block;width:100%;height:100%;object-fit:contain}
.insignia .stars {position:absolute;inset:23% 27% 35%;width:46%;height:42%}
.insignia .stamp {position:absolute;inset:22% 26% 35%;width:auto;height:auto;background:linear-gradient(#ffffdc,#ffcf6e);mask:url('../../assets/game/camp-stamps.png') var(--u) var(--v)/400% 400% no-repeat}
</style>

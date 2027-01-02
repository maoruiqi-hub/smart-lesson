<script setup lang="ts">
import {heatPalette,noHeatData} from './heat'

withDefaults(defineProps<{max?:number;unit?:string}>(),{max:100,unit:'%'})
const gradient='linear-gradient(90deg,'+heatPalette.join(',')+')'
</script>

<template>
  <div class="heat-legend">
    <span v-if="max>0">0{{unit==='%'?'%':''}}<i class="scale" :style="{background:gradient}"/>{{max}}{{unit}}</span>
    <span v-else><i :style="{background:heatPalette[0]}"/>0{{unit}}</span>
    <span><i :style="{background:noHeatData}"/>无数据</span>
  </div>
</template>

<style scoped>
.heat-legend,.heat-legend span{display:inline-flex;align-items:center;gap:6px}
.heat-legend{gap:14px;color:#475569;font-size:13px;white-space:nowrap}
i{width:11px;height:11px;border-radius:2px;box-shadow:inset 0 0 0 1px rgba(51,65,85,.08)}
.scale{width:clamp(64px,10vw,132px)}
</style>

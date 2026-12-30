<script setup lang="ts">
import ContextNote from '../shared/ContextNote.vue'
import type { prerequisiteRows } from './lessonDecision'
defineProps<{rows:ReturnType<typeof prerequisiteRows>;filtered:boolean}>()
</script>
<template>
  <ContextNote v-if="rows.length" class="prior">
    <strong>直接先修 · {{ filtered?'所选考试':'全部计分考试' }}</strong>
    <p v-for="row in rows" :key="row.id">
      <b>{{row.name}}</b>{{row.timing?' · '+row.timing:''}}<br>
      {{row.exam}}{{row.practice?' · '+row.practice:''}}
    </p>
    <span>先用一道小题核对。排过课不代表已掌握，先修关系也不能证明错因。课堂复测单列。</span>
  </ContextNote>
</template>
<style scoped>
.prior{margin:8px 0;overflow-wrap:anywhere}
.prior p{margin:5px 0}
</style>

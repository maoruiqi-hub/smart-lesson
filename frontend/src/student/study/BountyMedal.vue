<template>
  <svg class="bounty-medal" viewBox="0 0 120 136" role="img" :aria-label="title || medals[kind].title">
    <defs>
      <linearGradient :id="id + 'g'" x2=".35" y2="1">
        <stop stop-color="#ffedaf" />
        <stop offset=".23" stop-color="#ca7b28" />
        <stop offset=".5" stop-color="#fff4be" />
        <stop offset=".76" stop-color="#ce8529" />
        <stop offset="1" stop-color="#793614" />
      </linearGradient>
      <radialGradient :id="id + 'j'" cx=".35" cy=".17" r=".84">
        <stop :stop-color="medals[kind].light" />
        <stop offset=".62" :stop-color="medals[kind].color" />
        <stop offset="1" stop-color="#200f18" />
      </radialGradient>
    </defs>
    <g stroke="#542913" stroke-width="1.5" :fill="gold">
      <path d="M32 74 14 130 37 120 50 135 63 83M88 74 106 130 83 120 70 135 57 83" />
      <path
        d="M37 76 20 123 38 116 48 128 58 83M83 76 100 123 82 116 72 128 62 83"
        :fill="medals[kind].color"
      />
      <path
        v-for="i in 12"
        :key="i"
        :transform="'rotate(' + i * 30 + ' 60 59)'"
        d="M46 14 60 1 74 14 60 38Z"
      />
      <circle cx="60" cy="59" r="49" />
      <circle cx="60" cy="59" r="43" fill="#4e2518" />
      <circle cx="60" cy="59" r="40" stroke="#ffcd72" stroke-dasharray="1 4" stroke-width="3" />
      <circle cx="60" cy="59" r="36" :fill="'url(#' + id + 'j)'" :stroke="gold" stroke-width="3" />
      <path
        v-if="kind === 'flame'"
        d="M59 29C77 42 62 49 73 56L79 47C91 72 71 87 60 87S25 77 45 48L48 61Q60 49 59 29Z M59 83Q48 77 62 59Q62 66 70 72Q72 79 59 83"
        fill-rule="evenodd"
      />
      <g v-else-if="kind === 'blade'">
        <path
          v-for="angle in [44, -44]"
          :key="angle"
          :transform="'rotate(' + angle + ' 60 59)'"
          d="M60 26 67 38 64 68 76 65 75 72 63 74 63 84 66 87 60 92 54 87 57 84 57 74 45 72 44 65 56 68 53 38Z"
        />
      </g>
      <g v-else-if="kind === 'cup'">
        <path d="M48 41H33Q31 63 52 62M72 41H87Q89 63 68 62" fill="none" :stroke="gold" stroke-width="5" />
        <path d="M43 36H77C76 56 73 64 64 68V76L74 80V85H46V80L56 76V68C47 64 44 56 43 36Z" />
        <path
          d="M60 40 63 47 71 48 65 53 67 61 60 57 53 61 55 53 49 48 57 47Z"
          fill="#75256a"
          stroke="#fff3b3"
        />
        <path d="M41 35H79M46 81H74" stroke="#fff0a6" stroke-width="3" stroke-linecap="round" />
      </g>
      <g v-else-if="kind === 'quill'">
        <path d="M40 79Q39 51 58 41L57 53 65 37 85 30 81 52 67 58 78 57Q69 72 49 74L41 86 35 88Z" />
        <path d="M39 84Q50 66 77 39" stroke="#763607" stroke-width="2.7" fill="none" />
        <path
          d="M39 34 41 42 49 44 41 46 39 54 37 46 29 44 37 42ZM75 67 78 74 85 77 78 80 75 87 72 80 65 77 72 74Z"
          fill="#fff5bd"
        />
      </g>
      <g v-else>
        <path d="M38 37 60 49 82 37 70 59 82 81 60 69 38 81 50 59Z" />
        <path d="M60 25 68 51 94 59 68 67 60 93 52 67 26 59 52 51Z" />
        <path d="M60 47 68 59 60 71 52 59Z" :fill="medals[kind].color" />
      </g>
      <path
        d="M52 14 60 6 68 14 60 21ZM52 104 60 96 68 104 60 112Z"
        :fill="medals[kind].light"
        stroke="#ffdf90"
      />
    </g>
  </svg>
</template>
<script>
export const medals = {
  cup: { title: '竞赛先锋', color: '#742572', light: '#fface4', goal: '竞赛报名' },
  quill: { title: '创想之羽', color: '#056683', light: '#93edff', goal: '竞赛报名' },
  flame: { title: '余烬之心', color: '#a42612', light: '#ff9050', goal: '薄弱点' },
  blade: { title: '破阵之刃', color: '#096154', light: '#73f5cd', goal: '学习中' },
  star: { title: '启明星', color: '#253d87', light: '#a6cbff', goal: '未评估' },
}
</script>
<script setup>
import { useId } from 'vue'
defineProps({ title: String, kind: { type: String, required: true } })
const id = useId()
const gold = 'url(#' + id + 'g)'
</script>
<style scoped>
.bounty-medal {
  width: 84px;
  flex: none;
  display: block;
  filter: drop-shadow(0 5px 5px #160b0788);
}
</style>

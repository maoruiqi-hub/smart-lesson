<script setup lang="ts">
import { computed, useId } from 'vue'
import { tree } from './arbor'
import { sakura, sakuraRoots, sakuraStem } from './sakura'
import SakuraFlowers from './SakuraFlowers.vue'

const props = defineProps<{
  growth: boolean
  hover: number
  selected: number
  blooms: number[]
  enabled: boolean[]
}>()
const emit = defineEmits<{ activate: [index: number]; hover: [index: number] }>()
const bankId = useId()
const flowerId = useId() + '-'
const pivot = ([x, y]: [number, number]) => x + 'px ' + y + 'px'

const branches = computed(() => {
  const shapes = props.growth ? sakura().branches : tree.branches
  return shapes.map((shape, i) => ({
    shape,
    live: props.enabled[i] === true,
    bloom: props.growth && props.enabled[i] ? props.blooms[i] ?? 0 : 0,
  }))
})
</script>

<template>
  <svg class="canopy" :class="{ growth }" viewBox="0 0 800 610" aria-hidden="true" preserveAspectRatio="none">
    <defs>
      <SakuraFlowers v-if="growth" :prefix="flowerId"/>
      <radialGradient :id="bankId">
        <stop stop-color="#468d77" stop-opacity=".36"/>
        <stop offset=".58" stop-color="#75b699" stop-opacity=".15"/>
        <stop offset="1" stop-color="#a6d5cc" stop-opacity="0"/>
      </radialGradient>
    </defs>
    <g transform="translate(0 35)">
      <g pointer-events="none">
        <ellipse cx="400" cy="522" rx="360" ry="43" :fill="'url(#'+bankId+')'"/>
        <path fill="#d2ebe2" d="M114 528 Q196 519 264 518 Q340 494 397 501 Q471 498 532 517 L694 529 Q512 523 374 535 Q242 520 114 528"/>
        <path fill="#99c5ad" d="M199 528 Q256 526 316 511 Q377 504 436 511 Q489 508 578 526 Q481 535 329 532Z"/>
        <path fill="#517762" d="M257 526 Q307 512 351 515 Q416 496 481 516 L536 526 Q464 539 369 535Z"/>
        <path v-for="(d,c) in (growth?sakuraStem:tree.trunk)" :key="c" :fill="c" :d="d"/>
        <path v-for="(d,c) in (growth?sakuraRoots:tree.flare)" :key="'root'+c" :fill="c" :d="d"/>
        <path fill="#73a78b" d="M193 534 Q259 530 302 516 Q328 517 353 510 Q345 521 315 522 Q345 526 387 518 Q415 518 435 511 Q466 523 492 519 L583 534 Q416 548 193 534Z"/>
        <path fill="#a9d1b2" d="M241 531 Q293 527 318 521 Q304 530 276 531 Q329 533 366 523 Q349 535 291 536Z M383 535 Q438 517 479 523 L612 534 Q535 533 493 530 Q434 528 383 535Z"/>
        <path v-for="(d,c) in tree.grass" :key="'grass'+c" :fill="c" :d="d"/>
        <path fill="#d7efe6" d="M165 532 Q220 533 282 529 Q270 535 243 535 Q335 538 411 528 Q359 542 239 538Z M332 544 Q431 534 444 536 Q530 527 635 536 Q526 533 453 541Z"/>
        <g v-if="growth && branches.some(s => s.bloom > 0)" aria-hidden="true" class="petal-bank">
          <path v-for="(pose,n) in sakura().falling" :key="n" :transform="pose"
            :fill="n%3===0?'#d9889b':n%3===1?'#f1aebe':'#ffe0e2'" d="M-5 0Q-1 -4 3 -2L2 -.6L5 0Q3 3 -5 0"/>
        </g>
      </g>
      <g v-for="({ shape, live, bloom }, i) in branches" :key="i"
        v-memo="[shape, live, bloom, selected === i, hover === i]"
        class="bough" :class="{ light: !live, emphasis: selected === i || hover === i, hovering: hover === i }"
        :data-bloom="growth ? (!live ? 'dormant' : bloom ? 'open' : 'bud') : undefined"
        :style="{ '--base': pivot(shape.base), '--lag': -i * .63 + 's', '--period': (5.1 + i % 3 * .48) + 's' }"
        @click="live && emit('activate', i)" @mouseenter="live && emit('hover', i)" @mouseleave="live && emit('hover', -1)">
        <path v-for="(d,c) in shape.bark" :key="c" :fill="c" :d="d"/>
        <path v-if="live && (selected === i || hover === i)" :d="shape.path" fill="none"
          :stroke="growth ? '#db8d9a' : '#64b4a8'" stroke-width="1.8" stroke-linecap="round"/>
        <g v-for="(spray,j) in shape.sprays" :key="j" class="spray"
          :class="{moving:!growth || j%3===2}"
          :style="{'--origin':pivot(spray.base),'--phase':(-i*.68-j*.25)+'s','--beat':(3.25+(i+j)%5*.27)+'s'}">
          <path v-for="(d,c) in spray.wood" :key="c" :fill="c" :d="d"/>
          <g v-if="'flowers' in spray" class="flowers">
            <use v-for="(tip,k) in spray.flowers" :key="k" :transform="tip.transform"
              :href="'#'+flowerId+(tip.threshold<bloom?'cluster'+tip.variety:'bud')"/>
          </g>
          <g v-else class="foliage">
            <path v-for="(d,c) in spray.leaves" :key="c" :fill="c" :d="d"/>
            <g class="shoot"><path v-for="(d,c) in spray.young" :key="c" :fill="c" :d="d"/></g>
          </g>
        </g>
        <g v-if="'origin' in shape && bloom > 0" class="drift" :transform="'translate('+shape.origin.join(' ')+')'"
          :style="{'--drop':shape.fall+'px','--start':-i*3.82+'s','--duration':(10+i%4*.83)+'s'}">
          <g class="fall"><path fill="#e99cb0" d="M0 0Q-5 -8 0 -10L1 -8L3 -10Q7 -3 0 0Z"/></g>
        </g>
        <path v-if="live" :d="shape.path" stroke="transparent" stroke-width="29" fill="none" class="hit"/>
      </g>
    </g>
  </svg>
</template>

<style scoped>
.canopy{position:absolute;inset:0;width:100%;height:100%;display:block;overflow:visible}
.hit{pointer-events:stroke;cursor:pointer}
.bough:not(.light){cursor:pointer}
.bough{transform-origin:var(--base)}
.spray,.foliage{transform-origin:var(--origin)}
.shoot{transform-origin:50% 50%;transform-box:fill-box}
.light{opacity:.27;pointer-events:none}
@media(prefers-reduced-motion:no-preference){
  .bough:not(.light){animation:sway var(--period) ease-in-out var(--lag) infinite}
  .bough:not(.light) .spray.moving{animation:rustle var(--beat) ease-in-out var(--phase) infinite}
  .bough:not(.light) .shoot{animation:flutter 2.65s ease-in-out var(--phase) infinite}
  .bough.hovering,.bough.hovering .spray.moving,.bough.hovering .shoot{animation-play-state:paused}
  .growth .fall{animation:descend var(--duration) var(--start) infinite linear}
  .growth .fall path{animation:tumble 2.8s var(--start) infinite ease-in-out}
  @keyframes descend{
    0%{opacity:0;transform:translate(0,0)}
    6%{opacity:.95}
    22%{transform:translate(32px,calc(.31 * var(--drop)))}
    43%{transform:translate(11px,calc(.69 * var(--drop)));opacity:.86}
    65%,100%{transform:translate(49px,var(--drop));opacity:0}
  }
  @keyframes tumble{
    0%,100%{transform:rotate(25deg) scaleX(.85)}
    46%{transform:rotate(180deg) scaleX(.31)}
    75%{transform:rotate(93deg) scaleX(-.88)}
  }
  @keyframes sway{0%,100%{transform:rotate(-.9deg)}37%{transform:rotate(1.3deg)}65%{transform:rotate(-.55deg)}76%{transform:rotate(-.3deg)}}
  @keyframes rustle{0%,100%{transform:rotate(-1.45deg)}27%{transform:rotate(.78deg)}49%{transform:rotate(.25deg)}67%{transform:rotate(2.3deg)}}
  @keyframes flutter{0%,100%{transform:rotate(-1.1deg)}40%{transform:rotate(1.6deg);opacity:.81}57%{transform:rotate(.6deg)}73%{transform:rotate(1.1deg)}}
}
.growth .light{opacity:.62}
.growth .drift{pointer-events:none;opacity:0}
@media(prefers-reduced-motion:no-preference){.growth .drift{opacity:1}}
.emphasis .foliage{filter:saturate(1.25) brightness(1.08)}
.bough:not(.light):active .foliage{filter:brightness(.84)}
</style>

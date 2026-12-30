<script setup lang="ts">
import { useId } from 'vue'

defineProps<{
  direction?: 'left' | 'right'
  urgent?: boolean
}>()

const id = useId()
const paint = (name:string) => 'url(#' + id + name + ')'
</script>

<template>
  <svg viewBox="0 0 112 120" fill="none" aria-hidden="true" class="robot" :data-direction="direction">
    <defs>
      <linearGradient :id="id+'shell'" x2=".38" y2="1">
        <stop stop-color="white"/><stop offset=".58" stop-color="#f5fffd"/>
        <stop offset=".86" stop-color="#c3ebe3"/><stop offset="1" stop-color="#8cc8be"/>
      </linearGradient>
      <linearGradient :id="id+'visor'" x1=".1" y1=".1" x2=".75" y2="1">
        <stop stop-color="#246664"/><stop offset=".45" stop-color="#0a4047"/><stop offset="1" stop-color="#102e3b"/>
      </linearGradient>
      <linearGradient :id="id+'jade'" x2=".5" y2="1">
        <stop stop-color="#75ebc7"/><stop offset=".48" stop-color="#11b39b"/><stop offset="1" stop-color="#08796d"/>
      </linearGradient>
      <radialGradient :id="id+'shadow'">
        <stop stop-color="#14695d" stop-opacity=".28"/><stop offset="1" stop-color="#0f7c6e" stop-opacity="0"/>
      </radialGradient>
    </defs>
    <ellipse cx="55" cy="112" rx="35" ry="6" :fill="paint('shadow')"/>
    <g class="float">
      <g stroke="#317d75" stroke-width="1.8">
        <rect x="38" y="95" width="14" height="12" rx="6" :fill="paint('jade')"/>
        <rect x="59" y="95" width="14" height="12" rx="6" :fill="paint('jade')"/>
        <path d="M36 73Q29 98 48 102Q55 104 65 102Q81 98 75 73Z" :fill="paint('shell')"/>
        <path d="M34 77C23 78 20 94 28 95Q35 96 38 82Z" :fill="paint('shell')"/>
        <g class="wave">
          <path d="M77 86Q93 90 94 75C95 67 86 65 83 73L76 77Z" :fill="paint('shell')"/>
          <path d="M84 73Q92 77 94 74" stroke="#149584" stroke-width="3"/>
        </g>
      </g>
      <rect x="47" y="81" width="17" height="14" rx="4" fill="#08796d"/>
      <path d="M49.8 84.5Q53 84 55 86.5V92Q52 90 49.8 90ZM61.2 84.5Q58 84 56 86.5V92Q59 90 61.2 90Z" fill="#ecfffc"/>
      <g class="head">
        <path d="M54 24Q54 16 49 12" stroke="#167e69" stroke-width="3.5" stroke-linecap="round"/>
        <path d="M54 19C40 20 34 14 34 6Q51 5 54 19Z" fill="#66d49d" stroke="#19896d" stroke-width="1.7"/>
        <path d="M54 20C52 9 64 2 78 3Q75 19 54 20Z" :fill="paint('jade')" stroke="#0b836e" stroke-width="1.6"/>
        <path d="M54 20Q61 12 70 9" stroke="#c4ffdf" stroke-width="1.6" stroke-linecap="round"/>
        <rect x="8" y="41" width="95" height="25" rx="11" :fill="paint('jade')" stroke="#19756e" stroke-width="2"/>
        <path d="M13 48V56M98 48V56" stroke="#b4f7e5" stroke-width="3" stroke-linecap="round"/>
        <rect x="17" y="22" width="77" height="56" rx="24" :fill="paint('shell')" stroke="#357d78" stroke-width="2.2"/>
        <path d="M26 37Q33 25 47 26H63" stroke="white" stroke-width="4" stroke-linecap="round"/>
        <rect x="24" y="33" width="63" height="36" rx="17" :fill="paint('visor')" stroke="#80c8bc" stroke-width="1.6"/>
        <path d="M30 45Q35 36 44 37H65" stroke="#92e2d9" stroke-opacity=".34" stroke-linecap="round" stroke-width="2.5"/>
        <g class="gaze">
          <g class="eyes" fill="#8affdf">
            <rect x="38" y="43" width="7" height="12" rx="3.5"/>
            <rect x="66" y="43" width="7" height="12" rx="3.5"/>
            <path d="M41 46V48M69 46V48" stroke="white" stroke-width="2.3" stroke-linecap="round"/>
          </g>
          <ellipse v-if="urgent && direction" cx="55.5" cy="57" rx="2.7" ry="3.1" stroke="#bafff2" stroke-width="2.2"/>
          <path v-else d="M51 55Q55.5 61 60 55" stroke="#bafff2" stroke-width="2.8" stroke-linecap="round"/>
          <path d="M34 57H39M72 57H77" stroke="#ffa991" stroke-width="3" stroke-linecap="round"/>
        </g>
      </g>
    </g>
    <path d="M99 14Q100 21 107 22Q100 23 99 31Q98 23 91 22Q98 21 99 14Z" fill="#f2b245"/>
  </svg>
</template>

<style scoped>
.robot { display:block; overflow:visible; flex:none }
.robot[data-direction="left"] { --look:-4.5px; --tilt:-10deg }
.robot[data-direction="right"] { --look:4.5px; --tilt:6deg }
.head { transform:rotate(-5deg); transform-origin:55px 70px }
.eyes { transform-origin:55px 49px }
.wave { transform-origin:77px 82px }
@media (prefers-reduced-motion:no-preference) {
  .robot[data-direction] .float { animation:hovering 4.8s ease-in-out infinite }
  .robot[data-direction] .eyes { animation:blink 5.6s ease-in-out infinite }
  .head { transition:transform 240ms cubic-bezier(.2,0,0,1) }
  .gaze { transition:transform 140ms cubic-bezier(.2,0,0,1) }
  button:is(:hover,:focus-visible) .robot[data-direction] .gaze { transform:translate(var(--look),-3px) }
  button:is(:hover,:focus-visible) .robot[data-direction] .head {
    transform:translateY(-2px) rotate(var(--tilt));
    transition-delay:40ms;
  }
  button:is(:hover,:focus-visible) .robot[data-direction] .wave { animation:greet .65s ease-in-out }
  @keyframes hovering { 50% { transform:translateY(-3px) } }
  @keyframes blink { 0%,44%,48%,100% { transform:scaleY(1) } 46% { transform:scaleY(.08) } }
  @keyframes greet { 30% { transform:rotate(-32deg) } 68% { transform:rotate(8deg) } }
}
</style>

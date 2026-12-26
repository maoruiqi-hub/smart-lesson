<template>
  <div
    class="witch-actor"
    :class="pose"
    :style="actorStyle"
    role="img"
    aria-label="白毛小魔女"
  />
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { quiet } from '../camp/display'
import idleSheet from './art/battle-witch-idle.png'
import castingSheet from './art/battle-witch-casting.png'
import guardSheet from './art/battle-witch-guard.png'
import hurtSheet from './art/battle-witch-hurt.png'
import cheerSheet from './art/battle-witch-cheer.png'

const props = defineProps({
  pose: { type: String, default: 'idle' },
  playKey: { type: [Number, String], default: 0 },
})

const CLIPS = {
  idle:    { src: idleSheet,    frames: 4, fps: 3.4, loop: true,  still: 0 },
  casting: { src: castingSheet, frames: 4, fps: 8.8, loop: false, still: 2 },
  guard:   { src: guardSheet,   frames: 4, fps: 5.2, loop: true,  still: 0 },
  hurt:    { src: hurtSheet,    frames: 4, fps: 8.4, loop: false, still: 0 },
  cheer:   { src: cheerSheet,   frames: 4, fps: 6.8, loop: true,  still: 2 },
}

const frame = ref(0)
let rafId = 0
let startTime = 0
let reducedMotion = false
let mediaQuery = null

const clip = computed(() => CLIPS[props.pose] || CLIPS.idle)

const actorStyle = computed(() => {
  const c = clip.value
  const f = (quiet.value || reducedMotion) ? c.still : frame.value
  const pct = c.frames > 1 ? (f / (c.frames - 1)) * 100 : 0
  return {
    backgroundImage: `url(${c.src})`,
    backgroundPosition: `${pct}% 100%`,
  }
})

function tick(now) {
  if (!startTime) startTime = now
  const c = clip.value
  if (quiet.value || reducedMotion) {
    frame.value = c.still
    return
  }
  const idx = Math.floor(((now - startTime) / 1000) * c.fps)
  if (c.loop) {
    frame.value = idx % c.frames
    rafId = requestAnimationFrame(tick)
  } else if (idx < c.frames - 1) {
    frame.value = idx
    rafId = requestAnimationFrame(tick)
  } else {
    frame.value = c.frames - 1
  }
}

function restart() {
  cancelAnimationFrame(rafId)
  startTime = 0
  frame.value = (quiet.value || reducedMotion) ? clip.value.still : 0
  if (!quiet.value && !reducedMotion) {
    rafId = requestAnimationFrame(tick)
  }
}

watch([() => props.pose, () => props.playKey, quiet], restart)

onMounted(() => {
  // Preload all 5 sheets once so state switches never flicker.
  Object.values(CLIPS).forEach(({ src }) => {
    const img = new Image()
    img.src = src
  })
  if (typeof window !== 'undefined' && window.matchMedia) {
    mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
    reducedMotion = mediaQuery.matches
    mediaQuery.addEventListener?.('change', onMotionChange)
  }
  restart()
})

function onMotionChange(e) {
  reducedMotion = e.matches
  restart()
}

onBeforeUnmount(() => {
  cancelAnimationFrame(rafId)
  mediaQuery?.removeEventListener?.('change', onMotionChange)
})
</script>

<style scoped>
.witch-actor {
  width: 100%;
  height: 100%;
  background-repeat: no-repeat;
  background-size: 400% 100%;
  background-position: 0% 100%;
  filter: drop-shadow(0 10px 10px rgba(8, 4, 14, 0.52));
  will-change: background-position;
}
</style>

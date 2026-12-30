<script setup lang="ts" generic="T extends string | number | boolean">
import type { Component } from 'vue'

const props = defineProps<{
  label: string
  variant?: 'task' | 'resource' | 'panel' | 'bank' | 'inline'
  options: readonly { id: T; label: string; short?: string; icon?: Component; count?: number; disabled?: boolean }[]
  disabled?: boolean
  modelValue: T | undefined
}>()
const emit = defineEmits<{ 'update:modelValue': [value: T] }>()

function move(event: KeyboardEvent, index: number) {
  const step = event.key === 'ArrowRight' ? 1 : -1
  const count = props.options.length
  let next = (index + step + count) % count
  while (next !== index && props.options[next]?.disabled) next = (next + step + count) % count
  if (next === index) return
  const option = props.options[next]
  if (!option) return
  const group = (event.currentTarget as HTMLElement).parentElement
  group?.querySelectorAll('button')[next]?.focus()
  emit('update:modelValue', option.id)
}
</script>

<template>
  <div class="segmented-control" :class="variant" role="group" :aria-label="label">
    <button v-for="(item, index) in options" :key="String(item.id)" :disabled="disabled || item.disabled" :data-value="item.id" type="button"
      class="segment-btn" :class="{ 'is-active': modelValue === item.id, compact: item.short }"
      :aria-pressed="modelValue === item.id" :aria-label="item.short ? item.label : undefined"
      @keydown.left.prevent="move($event, index)" @keydown.right.prevent="move($event, index)"
      @click="emit('update:modelValue', item.id)">
      <el-icon v-if="item.icon" aria-hidden="true"><component :is="item.icon" /></el-icon>
      <span class="label" :data-label="item.label">{{ item.label }}</span>
      <span v-if="item.short" class="short">{{ item.short }}</span>
      <em v-if="item.count != null">{{ item.count }}</em>
    </button>
  </div>
</template>

<style scoped>
.segmented-control {
  display: inline-flex; flex-wrap: wrap; max-width: 100%; width: fit-content;
  padding: 4px; border-radius: 12px; background: #f0f2f6;
}
.segment-btn {
  display: flex; align-items: center; justify-content: center; gap: 6px;
  border: none; background: transparent; padding: 8px 24px; border-radius: 8px;
  font-size: 14px; font-weight: 600; color: #4e5969; cursor: pointer;
  transition: color .3s, background-color .3s, box-shadow .3s;
}
.segment-btn em {
  min-width: 20px; padding: 1px 6px; border-radius: 999px;
  background: rgb(134 144 156 / 14%); color: #637083; font-style: normal; font-size: 12px;
}
.segment-btn:disabled { opacity:.5; cursor:not-allowed }
.segment-btn:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:-2px }
.segmented-control.inline { width:fit-content; gap:2px; padding:3px; border-radius:11px }
.inline .segment-btn { min-width:0; max-width:100%; font-size:13px; padding:5px 12px; line-height:20px; overflow-wrap:anywhere }
.inline .segment-btn:not(.is-active) { font-weight:500 }
.segment-btn:enabled:hover { color: #1d2129 }
.segment-btn.is-active {
  background: white; color: var(--el-color-primary);
  box-shadow: 0 2px 8px rgb(0 0 0 / 4%);
}
.segment-btn.is-active em { background: #e8f0ff; color: var(--el-color-primary) }
@media (min-width: 761px) {
  .segmented-control:is(.task, .resource) { flex-wrap: nowrap; min-width: 0; overflow-x: auto }
  :is(.task, .resource) .segment-btn { padding: 8px 20px }
}
.segmented-control:is(.task, .resource) { border-radius: 14px }
:is(.task, .resource) .segment-btn { white-space: nowrap; border-radius: 10px }
:is(.task, .resource) .segment-btn:not(.is-active) { font-weight: 500 }
.task .segment-btn { transition-duration: .25s }
/* 数字徽标也占宽度，优先保持整排选项可见。 */
@media (min-width: 761px) and (max-width: 1280px) {
  .task .segment-btn:has(em) { padding-inline: 14px }
}
@media (min-width: 761px) and (max-width: 1120px) {
  :is(.task, .resource) .segment-btn { padding-inline: 10px }
  .task .segment-btn:has(em) { padding-inline: 7px }
}
/* 英文资源名在切换字重后会改变宽度，预留选中时的文字宽度。 */
.segment-btn .label { display:grid }
.segment-btn .label::after {
  content:attr(data-label); font-weight:600; height:0; overflow:hidden; visibility:hidden;
}
.short { display: none }
@media (max-width: 760px) {
  .segmented-control { width: 100%; gap: 4px }
  .segment-btn { padding: 7px 10px; font-size: 13px; min-width: 0 }
  .segment-btn.compact { flex: 1 }
  .segment-btn.compact > .el-icon, .segment-btn.compact > .label { display: none }
  .short { display: inline }
}
.segmented-control.panel { width:100%; gap:2px }
.panel .segment-btn { flex:1 0 auto; font-size:13px; line-height:20px; padding:6px 5px; white-space:nowrap }
.panel .segment-btn:not(.is-active) { font-weight:500 }
.segmented-control.bank { width:100%; flex-wrap:nowrap; overflow-x:auto; gap:2px }
.bank .segment-btn { flex:1 0 auto; padding:8px 10px; white-space:nowrap }
.bank .segment-btn:not(.is-active) { font-weight:500 }
.bank em { font-variant-numeric:tabular-nums }
@container (max-width:760px) {
  .bank .segment-btn { padding:6px 4px; font-size:13px; gap:3px }
  .bank em { min-width:16px; padding:1px 4px }
}
@container (max-width:535px) {
  .segmented-control.bank { flex-wrap:wrap }
  .bank .segment-btn { flex:1 0 auto; padding-inline:2px }
  .bank em { font-size:11px; padding-inline:3px }
}
</style>

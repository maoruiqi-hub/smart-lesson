<script setup lang="ts">
import { ref, useId } from 'vue'
const props = defineProps<{ defaultOpen?: boolean }>()
const open = ref(Boolean(props.defaultOpen))
const id = useId()
</script>
<template>
  <div class="info-panel">
    <button class="info-toggle" type="button" :aria-controls="id" :aria-expanded="open" @click="open = !open">
      <span><slot name="title" /></span>
      <span class="action">{{ open ? '收起' : '查看' }}</span>
    </button>
    <div :id="id" v-show="open" class="info-content"><slot /></div>
  </div>
</template>
<style scoped>
.info-panel{min-width:0;margin-block:6px;font-size:13px;line-height:1.6;overflow-wrap:anywhere}
.info-panel .info-toggle{display:flex;align-items:center;justify-content:space-between;gap:12px;width:100%;text-align:left;background:none;color:#425b64;border:0;font:inherit;padding:5px 0;cursor:pointer}
.info-toggle .action{flex:none;color:#07695e;font-weight:600;padding:2px 10px;background:#eaf5f2;border-radius:5px}
.info-toggle:hover .action,.info-toggle[aria-expanded=true] .action{background:#d9efea}
.info-toggle:focus-visible{outline:2px solid #087769;outline-offset:2px}
.info-content{padding-block:4px}
</style>

<template>
  <div class="stage-actions" role="group" aria-label="结算操作">
    <button class="secondary" :disabled="busy" @click="emit('back')">{{ flow.back }}</button>
    <button class="continue" :disabled="busy" @click="emit('proceed')">
      {{ busy ? '请稍候…' : flow.label }}<ArrowRight aria-hidden="true"/>
    </button>
  </div>
</template>
<script setup>
import { ArrowRight } from '@element-plus/icons-vue'
defineProps({flow:{type:Object,required:true},busy:Boolean})
const emit=defineEmits(['back','proceed'])
</script>
<style scoped>
.stage-actions {display:grid;grid-template-columns:1fr 1.15fr;gap:clamp(12px,2vw,30px);margin-top:clamp(28px,6.8svh,85px);width:min(86vw,490px)}
.stage-actions button {
  min-height:clamp(50px,7svh,64px);padding:6px;white-space:nowrap;font:650 clamp(17px,1.45vw,23px) var(--serif);
  letter-spacing:.06em;border:1px solid #b39b70;border-radius:5px;background:#191b1aeb;color:#f5e8d3;
  box-shadow:0 4px 14px #0003,inset 0 0 0 3px #191b1a,inset 0 0 0 4px #b39b7042;
}
.stage-actions .continue {
  border-color:#fce7b4;color:#34220c;background:linear-gradient(#ffe3ab,#e7b971);
  box-shadow:0 4px 14px #0004,inset 0 0 0 3px #f5cf90,inset 0 0 0 4px #b58443;
}
.stage-actions .continue:hover:enabled {color:#2c1b09}
.continue svg {width:.9em;height:.9em;stroke:currentColor;stroke-width:36}
@media(max-height:540px){.stage-actions {margin-top:16px;width:min(58vw,435px)}.stage-actions button {min-height:42px;font-size:16px}}
</style>

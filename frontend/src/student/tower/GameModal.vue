<template>
  <dialog class="panel" ref="element" :aria-label="title" @close="emit('close')" @cancel="onCancel">
    <h2>{{ title }}</h2>
    <slot />
    <div class="actions"><slot name="actions" /></div>
  </dialog>
</template>

<script setup>
import { ref } from 'vue'
const props = defineProps({title:{type:String,required:true}, busy:Boolean})
const emit = defineEmits(['close'])
const element = ref(null)
function onCancel(event) {
  if (props.busy) event.preventDefault()
}
defineExpose({open:()=>element.value.showModal(),close:()=>element.value.close()})
</script>

<style scoped>
dialog {width:min(500px,90vw);max-height:90dvh;font:16px/1.5 system-ui}
dialog::backdrop {background:#12365470}
h2 {margin:0 0 10px;font-size:22px}
.actions :deep(button) {flex:auto}
@media(max-height:450px){dialog.panel{padding:10px 20px;max-height:96dvh;font-size:14px}h2{margin-bottom:4px;font-size:18px}dialog .actions{margin-top:6px}}
</style>

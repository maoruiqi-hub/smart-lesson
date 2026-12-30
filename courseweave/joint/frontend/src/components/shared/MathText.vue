<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
const props=defineProps<{ text:string }>()
const block=ref<HTMLElement>()
let run=0
async function render(){
  const token=++run, target=block.value
  if(!target)return
  target.textContent=props.text
  if(!/(\$[^$\n]+\$|\\\(|\\\[)/.test(props.text))return
  const [{default:auto}]=await Promise.all([import('katex/contrib/auto-render'),import('katex/dist/katex.min.css')])
  if(token===run)auto(target,{throwOnError:false,trust:false,maxExpand:300,maxSize:20,delimiters:[
    {left:'$$',right:'$$',display:true},{left:'\\[',right:'\\]',display:true},
    {left:'\\(',right:'\\)',display:false},{left:'$',right:'$',display:false}
  ]})
}
onMounted(render)
watch(()=>props.text,render)
</script>
<template><div ref="block" class="math-text" /></template>
<style scoped>
.math-text :deep(.katex-display) { overflow:auto; white-space:nowrap; padding:6px 0; }
</style>

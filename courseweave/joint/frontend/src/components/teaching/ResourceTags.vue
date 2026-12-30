<script setup lang="ts">
import {ref,watch,computed} from 'vue'
import {inspect,type Match} from '../../api/teaching'
const props=defineProps<{file:File}>()
const chosen=ref<Record<number,number>>({})
const sources=(hit:Match)=>[hit.evidence,...(hit.alternatives||[])]
defineExpose({matches:()=>hits.value.map(hit=>({id:hit.id,name:hit.name,evidence:sources(hit)[chosen.value[hit.id]??0]}))})
const selected=defineModel<number[]>({required:true})
const video=computed(()=>/\.(mkv|mp4|webm|mov|m4v|avi)$/i.test(props.file.name))
const hits=ref<Match[]>([]),loading=ref(false),message=ref('')
let generation=0
async function find(file?:File){
  const ticket=++generation
  chosen.value={};hits.value=[];message.value='';loading.value=false
  if(!file||!/\.(pdf|pptx|docx|txt|md|py|csv|srt|vtt)$/i.test(file.name))return
  loading.value=true
  try{
    const result=await inspect(file)
    if(ticket!==generation)return
    hits.value=result.matches
    if(!hits.value.length)message.value='未匹配到已确认知识点，可手动选择'
  }catch{if(ticket===generation)message.value='无法提取正文，可手动选择'}
  finally{if(ticket===generation)loading.value=false}
}
watch(()=>props.file,()=>find(props.file),{immediate:true})
function toggle(id:number){selected.value=selected.value.includes(id)?selected.value.filter(k=>k!==id):[...selected.value,id]}
</script>
<template>
  <div v-if="video||hits.length||loading||message" class="tag-results">
    <el-upload v-if="video" accept=".vtt,.srt" :auto-upload="false" :show-file-list="false" :on-change="(f:{raw?:File})=>find(f.raw)">
      <el-button>选择配套字幕推荐知识点</el-button>
      <template #tip>　SRT / VTT</template>
    </el-upload>
    <span v-if="loading">正在分析正文…</span><span v-else-if="message">{{message}}</span>
    <b v-else-if="hits.length">推荐知识点 · {{hits.length}}</b>
    <div v-for="hit in hits" :key="hit.id">
      <el-check-tag :checked="selected.includes(hit.id)" @change="toggle(hit.id)">{{hit.name}}</el-check-tag>
      <el-select v-if="hit.alternatives?.length" :model-value="chosen[hit.id]??0" :aria-label="hit.name+'引用位置'" style="width:min(220px,100%)" @change="chosen[hit.id]=$event">
        <el-option v-for="(source,index) in sources(hit)" :key="index" :label="source.location+' · '+source.text.slice(0,30)" :value="index"/>
      </el-select>
      <span v-if="hit.alternatives?.length">　{{sources(hit)[chosen[hit.id]??0]?.text}}</span>
      <span v-else>　{{hit.evidence.location}}　{{hit.evidence.text}}</span>
    </div>
  </div>
</template>
<style scoped>.tag-results{padding:12px;display:grid;gap:10px;margin-top:12px;background:#f1f8f7;max-height:210px;overflow:auto;border-radius:8px;line-height:1.6;color:#436365;overflow-wrap:anywhere}</style>

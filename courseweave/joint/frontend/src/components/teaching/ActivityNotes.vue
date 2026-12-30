<script setup lang="ts">
import {Calendar,Connection,Share,ChatDotRound,Document,Key,TrendCharts,ArrowRight} from '@element-plus/icons-vue'
import { ref, useId } from 'vue'

defineProps<{ title:string; hints:(string|undefined)[] }>()
const emit=defineEmits<{ choose:[index:number] }>()
const board=ref<HTMLElement>()
const id=useId()
const notes=[
  { title:'安排课次',stage:'课前准备',icon:Calendar },
  { title:'从课件构图',stage:'AI 备课',icon:Connection },
  { title:'探索知识球',stage:'课堂展示',icon:Share },
  { title:'发起课堂练习',stage:'当堂反馈',icon:ChatDotRound },
  { title:'AI 组卷',stage:'课后练习',icon:Document },
  { title:'接入 Agent',stage:'外部助手',icon:Key },
  { title:'分析学生学情',stage:'AI 学习建议',icon:TrendCharts },
]

function focusNote(index:number){
  const buttons=board.value?.querySelectorAll('button')
  buttons?.[Math.max(0,Math.min(index,buttons.length-1))]?.focus()
}
defineExpose({focusNote})
</script>

<template>
  <section ref="board" class="slips" aria-label="选择课堂活动">
    <h2>{{title || '备课工具'}}</h2>
    <div class="papers">
      <div v-for="(note,i) in notes" :key="note.title" class="activity">
        <button type="button" :aria-label="note.title" :aria-describedby="hints[i]?id+'-'+i:undefined"
          @click="emit('choose',i)" @keydown.left.prevent="focusNote(i-1)" @keydown.right.prevent="focusNote(i+1)"
          @keydown.home.prevent="focusNote(0)" @keydown.end.prevent="focusNote(notes.length-1)">
          <el-icon class="tool-icon"><component :is="note.icon"/></el-icon>
          <el-icon class="go"><ArrowRight/></el-icon>
          <strong>{{note.title}}</strong>
          <small v-if="hints[i]" :id="id+'-'+i">{{hints[i]}}</small>
        </button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.slips{padding:20px;background:white;border:1px solid #e4ebef;border-radius:16px}
h2{font-size:16px;margin:0 0 14px}
.papers{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,250px),1fr));gap:12px}
button{width:100%;height:100%;display:grid;grid-template-columns:auto 1fr auto;align-items:center;gap:4px 12px;text-align:left;padding:15px;border-radius:12px;border:1px solid transparent;background:#f6f8f9;font:inherit;cursor:pointer;color:#213d44}
button:hover,button:focus-visible{background:#eff8f6;border-color:#92cac0}
.tool-icon,.go{grid-row:1/3;color:var(--el-color-primary)}
.tool-icon{width:36px;height:36px;background:#dff2ee;border-radius:11px;font-size:18px}
.go{grid-column:3}
strong,small{grid-column:2}
small{font-size:12px;color:#536c78}
</style>

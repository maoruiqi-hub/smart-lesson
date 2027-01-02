<script setup lang="ts">
import {computed,onMounted,onUnmounted,ref} from 'vue'
import {ElMessage} from 'element-plus'
import {Refresh} from '@element-plus/icons-vue'
import {get,post} from '../../api/teaching'
interface Card {
  id:string;classId:number;title:string;node:string;stage:'FIRST'|'SUPPORT'|'RETEST'|'DONE'|'CLOSED'
  type:'JOIN'|'POSITIVE'|'SUM'|'UNIQUE'|'PAIR'|'LIST'|'DICT';inputs?:number[];matches?:number[];question?:string;hint?:string;review?:string;feedback?:string;firstCorrect?:boolean;supportCorrect?:boolean;retestCorrect?:boolean
}
const props=defineProps<{room:number}>()
const labels={FIRST:'首次作答',SUPPORT:'提示后再试',RETEST:'独立复测',DONE:'已完成',CLOSED:'已结束 · 未完成复测'}
const api='/api/student/checks'
const cards=ref<Card[]>([]),current=ref<Card>(),busy=ref(false),failed=ref(false)
const instructions={
  PAIR:'正数是下单，负数是退款。逐步记录累计匹配笔数。',
  LIST:'每步只填操作后的末项，空列表填 0。',
  DICT:'只填当前键更新后的值，换键时保留字典。',
  JOIN:'按左表顺序填写每行产生的输出行数，再填合计。',
  SUM:'按顺序填写每轮结束时 s 的值，最后一格就是最终答案。',
  POSITIVE:'按顺序填写每轮结束时 count 的值，最后一格就是最终答案。',
  UNIQUE:'从空集合开始逐个加入元素，填写每次加入后的集合大小，最后一格就是最终答案。'
}
const rows=ref<string[]>([])
const example=ref(false),value=ref(''),confidence=ref(''),visible=ref(false)
const answers=computed(()=>[ ['首次作答',current.value?.firstCorrect], ['提示后再试',current.value?.supportCorrect], ['独立复测',current.value?.retestCorrect] ] as const)
function finished(c?:Card){return c?.stage==='DONE'||c?.stage==='CLOSED'}
function event(n:number){
  const key=Math.abs(n)
  return (key>=2000?'乙店':'甲店')+(key%1000)+(n>0?'下单':'退款')
}
const remaining=computed(()=>cards.value.filter(c=>!finished(c)).length)
function show(c:Card){
  rows.value=(c.matches??c.inputs)?.map(()=>'')??[]
  example.value=false;value.value='';confidence.value='';current.value=c;visible.value=true
}
async function load(){
  busy.value=true
  try{cards.value=await get<Card[]>(api+'?classId='+props.room);failed.value=false}
  catch{failed.value=true}finally{busy.value=false}
}
function refresh(){if(!visible.value&&!busy.value)void load()}
onMounted(()=>{refresh();window.addEventListener('focus',refresh)})
onUnmounted(()=>window.removeEventListener('focus',refresh))
defineExpose({refresh:async()=>{
  if(visible.value||busy.value)return
  await load()
  if(!failed.value)ElMessage.info(cards.value.length?'课堂练习已刷新':'本班暂无课堂练习')
}})
async function send(){
  const c=current.value
  if(!c||busy.value)return
  if(c.inputs){
    if(rows.value.some(n=>!/^-?\d{1,3}$/.test(n.trim())))return ElMessage.warning('每一步请填写 -999 至 999 的整数')
    value.value=rows.value[rows.value.length-1]!
  }
  if(!/^-?\d{1,6}$/.test(value.value.trim())||Math.abs(Number(value.value))>100000||!confidence.value)return ElMessage.warning('请填写 -100000 到 100000 之间的整数，并选择把握程度')
  if(c.matches&&rows.value.some(n=>!/^\d{1,2}$/.test(n.trim())))return ElMessage.warning('请逐行填写 0 至 99 的整数')
  busy.value=true
  try{
    const next=await post<Card>(api+'/'+c.id+'/answers',{classId:props.room,stage:c.stage,steps:c.inputs?rows.value.map(Number):undefined,outputRows:c.matches?rows.value.map(Number):undefined,value:Number(value.value),confidence:confidence.value,example:example.value})
    cards.value=cards.value.map(r=>r.id===c.id?next:r)
    show(next)
  }catch{visible.value=false;await load()}finally{busy.value=false}
}
</script>
<template>
  <section v-if="cards.length||failed" class="practice">
    <div class="line"><h2>课堂练习 <small>{{remaining?'待完成 '+remaining+' 项':'暂无待做'}} · 不计入成绩</small></h2>
      <el-button link :icon="Refresh" :loading="busy" @click="load">刷新</el-button></div>
    <p v-if="failed">课堂练习读取失败，请刷新重试</p>
    <div class="line item" v-for="c in cards" :key="c.id">
      <div><strong>{{c.title}}</strong><small>{{c.node}} · {{labels[c.stage]}}</small></div>
      <el-button type="primary" :disabled="busy" :plain="finished(c)" @click="show(c)">{{finished(c)?'查看解析':c.stage==='FIRST'?'开始练习':'继续练习'}}</el-button>
    </div>
    <el-dialog v-model="visible" width="min(520px,94vw)" append-to-body :title="current?labels[current.stage]:'课堂练习'" :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
      <div v-if="current" :key="current.id+current.stage" class="answer" aria-live="polite">
        <small>{{current.title}} · {{current.node}}</small>
        <template v-if="finished(current)">
          <div class="line" v-for="[stage,result] in answers" :key="stage">
            <span>{{stage}}</span><b :class="{wrong:result===false,correct:result===true}">{{result==null?'未使用':result?'正确':'错误'}}</b>
          </div>
          <section class="review" v-if="current.review">
            <p v-for="line in current.review.split('\n')" :key="line"><b>{{line.match(/^(首题|复测)/)?.[0]}}</b>{{line.replace(/^(首题|复测)/,'')}}</p>
          </section>
          <p v-if="current.feedback" class="explain"><b>教师讲评</b><br>{{current.feedback}}</p>
        </template>
        <template v-else>
          <p v-if="current.hint" class="explain">{{current.firstCorrect?'首答正确。再核对一次思路。':'再想一想。'}}{{current.hint}}</p>
          <p v-else-if="current.stage==='RETEST'">上一轮已记录。请独立完成新题，本轮不提供提示。</p>
          <h3>{{current.question}}</h3>
          <template v-if="current.matches||current.inputs">
            <p>{{instructions[current.type]}}</p>
            <div class="outputs">
              <label v-for="(n,i) in (current.matches??current.inputs)" :key="i">
                {{current.matches?'第 '+(i+1)+' 行 · 匹配 '+n+' 次':'第 '+(i+1)+' 步 · '+(current.type==='PAIR'?event(n):'输入 '+n)}}
                <el-input v-model="rows[i]" :inputmode="current.matches?'numeric':'text'" :maxlength="current.matches?2:4" :aria-label="'第'+(i+1)+(current.matches?'行输出':'步结果')" :disabled="busy"/>
              </label>
            </div>
          </template>
          <b v-if="current.matches">合计输出行数</b>
          <el-input v-if="!current.inputs" v-model="value" maxlength="7" aria-label="整数答案" :placeholder="current.matches?'合计输出行数':'输入整数答案'" :disabled="busy"/>
          <el-radio-group v-model="confidence" aria-label="把握程度" :disabled="busy">
            <el-radio value="SURE">有把握</el-radio><el-radio value="UNSURE">还不确定</el-radio>
          </el-radio-group>
          <div><el-checkbox v-model="example" :disabled="busy">想请老师再举一个例子</el-checkbox></div>
        </template>
      </div>
      <template #footer><el-button :disabled="busy" @click="visible=false">关闭</el-button>
        <el-button v-if="!finished(current)" :loading="busy" type="primary" @click="send">提交本轮</el-button>
      </template>
    </el-dialog>
  </section>
</template>
<style scoped>
.outputs{display:grid;grid-template-columns:repeat(auto-fit,minmax(112px,1fr));gap:10px;margin-bottom:12px;font-size:13px}
.practice{padding:16px 20px;border:1px solid #dce5ff;border-radius:10px;background:white;margin-bottom:16px}
.line{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap}
.item{border-top:1px solid #e2e8f0;margin-top:12px;padding-top:12px}
h2{font-size:17px;margin:0}small{color:#53686e;font-size:13px;font-weight:400}
.item small{display:block;margin-top:5px}
h3{font-size:17px;color:#19363e;line-height:1.65;margin:10px 0}
.answer{line-height:1.8;max-height:58vh;overflow:auto}.answer .line{padding:8px 0;border-bottom:1px solid #e8edf4}
.answer,.item{overflow-wrap:anywhere}
.wrong{color:#a74c21}.correct{color:var(--el-color-primary)}
.review b{margin-right:10px;color:#1e386b}
.explain{white-space:pre-line;background:var(--el-color-primary-light-9);color:#253f74;padding:12px 14px;border-radius:6px}
.el-radio-group{margin-top:10px}
</style>

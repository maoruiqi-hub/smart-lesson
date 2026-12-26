<template>
  <section class="sceneTalk" :class="choosing ? 'encounter' : 'fight'">
    <div v-if="!choosing" class="battleTop">
      <div class="battleHud">
        <div class="meter"><strong>{{ user.name || user.username }}</strong><span>体力 {{ b.stamina }} / 30</span></div>
        <div class="rail"><i :style="{ width: (b.stamina / 30) * 100 + '%' }" /></div>
        <small>生命 {{ b.life }}　·　{{ drill ? '备战不扣体力' : `连击 ${b.combo}` }}</small>
      </div>
      <div class="roundName">
        <b>{{ b.review ? '复习 · ' : drill ? '备战 · ' : '' }}{{ b.title }}</b>
        <small>{{ run.journey ? `第 ${battleNumber(run)} 关　·　` : '' }}第 {{ feed?.turnIndex || b.turnIndex }} / {{ drill ? 3 : b.total }} 题</small>
      </div>
      <div class="battleHud foe">
        <div class="meter"><strong>{{ who }}</strong><span>{{ drill ? `答对 ${drillCount} / 3` : `生命 ${b.enemyHp} / ${b.maxEnemyHp}` }}</span></div>
        <div class="rail enemy"><i :style="{width:(drill ? drillCount/3 : b.enemyHp/Math.max(1,b.maxEnemyHp))*100+'%'}" /></div>
        <small>{{b.placement ? '首关答错不扣体力' : drill ? '三题全对，直接过关' : !b.enemyHp ? '已击败' : feed ? '本题已结算' : b.shields?.[shield]>=12 ? '护盾可挡下本次攻击' : `答错扣 ${12 - (b.shields?.[shield] || 0)} 体力`}}</small>
      </div>
      <button class="pauser" :disabled="busy" @click="emit('pause')">Ⅱ　暂停</button>
    </div>
    <div v-else class="screenTop">
      <button class="link" @click="emit('back')">‹ 返回塔图</button><b>{{ run.journey ? `第 ${battleNumber(run)} 关 · ` : '' }}{{ node.kpName }}　·　精英备战</b>
      <button class="smallAction" @click="emit('help')">玩法说明</button>
    </div>
    <div class="actors" :class="[node.roomType==='boss'?'warden':node.roomType==='battle'?'grimoire':'professor', {defeated: !choosing && !drill && b.enemyHp===0, hit:feed?.damageDealt, hurt:feed?.damageTaken}]" aria-hidden="true">
      <div class="player" :class="{casting:feed?.correct || choosing,defending:shield && !feed}" />
      <div class="rival" />
    </div>
    <div class="talkBase" :key="`${b.revision}-${!!feed}`">
      <section class="speech" aria-live="polite">
        <div class="speaker"><h1>{{ who }}</h1><span>{{choosing ? '教室守卫' : feed ? '本题结果' : b.question.type==='multi' ? '多选' : '单选'}}</span></div>
        <template v-if="choosing">
          <p class="words">翻到「{{node.kpName}}」这一页。<br/>{{node.total>=3?'先练三题，还是直接和我比一场？':'准备好了吗？这次我们直接比一场。'}}</p>
          <p class="minor">确认后，本关不能更换打法。看资料不影响选择。</p>
        </template>
        <template v-else-if="feed">
          <div class="words resultText" :class="{red:!feed.correct}">{{ feedbackTitle }}</div>
          <p class="explain">{{ feed.stem }}</p>
          <p class="minor">你的答案　{{ feed.answer.join('、') }}{{feed.shieldAbsorbed ? `　护盾抵挡 ${feed.shieldAbsorbed} 点伤害` : ''}}</p>
        </template>
        <template v-else>
          <div class="words">{{ b.question.stem }}</div>
          <p class="minor">{{instruction}}</p>
          <div v-if="guards.length" class="gear">
            <button v-for="g in guards" :key="g.id" class="smallAction" :aria-pressed="g.id===shield" :disabled="busy" @click="equip(g.id)">
              {{shield===g.id?'撤下':''}}{{g.label}} × {{g.count}}</button>
            <small v-if="shield">本题消耗一张，答对也消耗。</small>
          </div>
        </template>
        <p v-if="notice" class="minor red" role="alert">{{notice}}</p>
      </section>
      <section class="responses">
        <template v-if="choosing">
          <button v-for="[key,title,detail,id] in paths" :key="key" class="reply story" :disabled="busy" @click="emit('path',key)"><Stamp :id="id"/><span><b>{{title}}</b><small>{{detail}}</small></span>›</button>
        </template>
        <template v-else-if="feed">
          <div class="battleNote"><small>正确答案</small><b v-for="id in feed.correctOptionIds" :key="id">{{id}}　{{feed.options?.[id]}}</b>
            <small v-if="afterPractice">{{ b.drillScore===2 ? '答对两题，已获得一张本场可用的备战盾。' : '已完成备战，下一题开始正式迎战。' }}</small>
          </div>
          <button class="sendAnswer" :disabled="busy" @click="emit('next')">{{afterPractice?'开始精英战':'下一题'}}　›</button>
        </template>
        <template v-else-if="invalid">
          <button class="sendAnswer" :disabled="busy" @click="emit('repair')">更换题目</button>
          <button class="link" @click="emit('pause')">稍后继续</button>
        </template>
        <template v-else>
          <button v-for="(label,id) in b.question.options" :key="id" class="reply" :class="{selected:picks.includes(id)}" :aria-pressed="picks.includes(id)" :disabled="busy" @click="choose(id)">
            <span class="opt">{{id}}</span><span>{{label}}</span><span class="pickmark">{{picks.includes(id)?'✓':''}}</span>
          </button>
          <button class="sendAnswer" :disabled="!picks.length || busy" @click="submit">{{busy?'正在确认…':drill?'确认答案':'确认出招'}}　›</button>
        </template>
      </section>
    </div>
  </section>
</template>
<script setup>
import { computed, ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { getCurrentUser, getStudentId } from '../../utils/authContext'
import Stamp from '../camp/Stamp.vue'
import { battleNumber } from './model'
import { draftFor, loadoutFor } from './turnDraft'
const props=defineProps({node:Object,run:Object,busy:Boolean,modal:String,feed:Object,choosing:Boolean,notice:String})
const emit=defineEmits(['back','path','pause','turn','help','next','repair'])
const user=getCurrentUser(), picks=ref([]),shield=ref(null), b=computed(()=>props.run.battle)
const afterPractice=computed(()=>!!(props.feed && b.value.practiceId && !b.value.answeredCount))
const drill=computed(()=>b.value.phase==='drill' || afterPractice.value || b.value.outcome==='skipped')
const drillCount=computed(()=>afterPractice.value ? b.value.drillScore : b.value.correctCount)
const who=computed(()=>({boss:'守关骑士',battle:'书页精灵'}[props.node.roomType] || '守书鸮'))
const invalid=computed(()=>/题目已变更|替换失效题|替补题/.test(props.notice))
const instruction=computed(()=>{
  if(b.value.placement) return '首关试炼，答完所有题就能选择登塔难度。'
  if(drill.value) return '全对直接过关，答对两题可得一张备战盾。'
  if(b.value.review) return '复习只更新掌握度，生命和金币保持不变。'
  if(!b.value.enemyHp) return '追击答对可恢复 5 点生命，答错不受伤。'
  return b.value.roomType==='boss'?'答完所有题目，击败守关骑士。':'答完所有题目，体力大于零即可过关。'
})
const feedbackTitle=computed(()=>{
  const f=props.feed
  if(drill.value) return f.correct?'答对了':'再看一眼正确答案'
  if(!f.correct) return f.damageTaken?`回答有误，体力 −${f.damageTaken}`:'回答有误，未扣体力'
  if(f.damageDealt) return `命中！造成 ${f.damageDealt} 点伤害`
  return f.lifeRecovered ? `追击命中，生命 +${f.lifeRecovered}` : '追击命中！'
})
const guards=computed(()=>{
  if(b.value.phase!=='answering'||b.value.review) return []
  const result=new Map()
  for(const [id,power] of Object.entries(b.value.shields||{})) {
    const label=id===b.value.practiceShield?'备战盾':power===8?'轻盾':'强盾'
    if(!result.has(label)) result.set(label,{id,label,count:0})
    result.get(label).count++
  }
  return [...result.values()]
})
const paths=computed(()=>[
  ['learn','先看例题','回看课内资料，稍后再来',3],
  ...(props.node.total>=3?[['prepare','先练三题','全对过关得 15 金，答对两题得护盾',10]]:[]),
  ['direct','直接迎战',props.node.total>=3?'放弃备战奖励，通关多得 10 金':'备战题不足三道，可直接迎战',7],
])
const draft=computed(()=>draftFor(getStudentId(),props.run,b.value))
watch([()=>b.value.revision,()=>!!props.feed],()=>{
  const data=draft.value.read()
  picks.value=data.selected
  shield.value=guards.value.some(g=>g.id===data.shield)?data.shield:null
  if (!props.feed && !shield.value && !props.choosing) {
    shield.value=loadoutFor(getStudentId(),props.run).take(b.value)
    if(shield.value) draft.value.save(picks.value,shield.value)
  }
},{immediate:true})
function choose(id){
  if(props.busy||props.feed||!b.value.question||!Object.hasOwn(b.value.question.options,id))return
  picks.value=b.value.question.type==='multi' ? picks.value.includes(id)?picks.value.filter(v=>v!==id):[...picks.value,id]:[id]
  draft.value.save(picks.value,shield.value)
}
function equip(id){shield.value=shield.value===id?null:id;draft.value.save(picks.value,shield.value)}
function submit(){
  if (!props.busy && !invalid.value && picks.value.length) emit('turn',{studentAnswer:b.value.question.type==='multi'?[...picks.value]:picks.value[0],shieldItemId:shield.value})
}
function keydown(e){
  if(props.modal||props.busy||e.ctrlKey||e.metaKey||e.altKey||e.repeat||e.isComposing)return
  if(e.key==='Escape'){e.preventDefault();emit(props.choosing?'back':'pause');return}
  if(props.choosing)return
  if(e.key==='Enter' && (!e.target.closest?.('button:focus-visible') || (picks.value.length && e.target.closest?.('.gear, .reply')))){e.preventDefault();if(props.feed)emit('next');else submit();return}
  if(!props.feed && /^[a-z1-9]$/i.test(e.key)){
    const key=Number(e.key)?Object.keys(b.value.question.options)[Number(e.key)-1]:e.key.toUpperCase()
    if (Object.hasOwn(b.value.question.options,key)) {e.target.blur?.(); choose(key)}
  }
}
onMounted(()=>window.addEventListener('keydown',keydown))
onBeforeUnmount(()=>window.removeEventListener('keydown',keydown))
</script>

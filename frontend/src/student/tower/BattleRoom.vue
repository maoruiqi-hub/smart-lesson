<template>
  <main class="arena" :class="{settlement:!question}">
    <header>
      <GameStatus :life="b.life" />
      <strong>{{ b.title }}　·　{{ b.review ? '独立复习' : drill ? '专项练习' : labels[b.roomType] }}　{{ b.turnIndex || b.answeredCount }} / {{ b.total }}</strong>
      <button v-if="question" :disabled="busy" @click="pause.open()">Ⅱ　暂停</button>
      <GameStatus v-else :coins="b.coins" />
    </header>
    <template v-if="question">
      <section class="field" :class="{practice:drill, casting:feedback?.damageDealt, attacking:feedback?.damageTaken || feedback?.shieldAbsorbed}">
        <figure :class="{hit: feedback?.damageTaken}">
          <div v-if="!drill" class="meter">
            <i :style="{width:b.stamina/30*100+'%'}"></i><b>体力值 {{ b.stamina }} / 30</b>
          </div>
          <div class="sprite hero">
            <img v-for="(src,pose) in poses" :key="pose" :src="src" :class="[pose,{visible:heroPose===pose}]" alt="" />
          </div>
          <figcaption>{{ drill ? '专项不消耗体力' : '连击 × '+(feedback && !feedback.correct ? 0 : b.combo) }}</figcaption>
        </figure>
        <i v-if="feedback && !drill" class="spark" aria-hidden="true"></i>
        <div class="signal" aria-live="polite">
          <template v-if="feedback">
            <strong>{{ feedbackLabel }}</strong>
            <span v-if="feedback.damageDealt">伤害 {{ feedback.damageDealt }}{{ feedback.damageDealt>10 ? "（+"+(feedback.damageDealt-10)+"）" : "" }}</span>
            <span v-if="feedback.shieldAbsorbed || feedback.damageTaken">{{ feedback.shieldAbsorbed ? '护盾抵消 '+feedback.shieldAbsorbed+' · ' : '' }}{{ feedback.damageTaken ? '体力 −'+feedback.damageTaken : '体力不变' }}</span>
            <span v-else-if="shield">已消耗护盾</span>
            <span v-if="feedback.lifeRecovered">生命 +{{ feedback.lifeRecovered }}</span>
            <span v-if="!feedback.correct">正确答案 {{ feedback.correctOptionIds.join('、') }}</span>
          </template>
          <template v-else-if="drill"><strong>知识试炼</strong>全对跳关 · 两题得盾</template>
          <template v-else-if="b.phase==='bonus'"><strong>已击败</strong>{{ b.review ? '继续完成复习' : '继续答题，答对恢复生命' }}</template>
          <template v-else-if="b.drillScore>=0 && b.turnIndex===1"><strong>专项 {{ b.drillScore }} / 3</strong>{{ b.drillScore===2?'获得护盾 × 1':'进入挑战' }}</template>
          <template v-else><strong>{{ b.review?'独立复习':b.rush?'直接挑战':'学院试炼' }}</strong>第 {{ b.turnIndex }} 回合</template>
        </div>
        <figure :class="{faded:b.phase==='bonus',hit:feedback?.damageDealt}">
          <div v-if="!drill" class="meter enemy">
            <i :style="{width:b.enemyHp/b.maxEnemyHp*100+'%'}"></i><b>{{ enemy.name }} {{ b.enemyHp }} / {{ b.maxEnemyHp }}</b>
          </div>
          <div class="sprite foe" :class="b.roomType">
            <img :src="enemy.src" :alt="enemy.name" />
          </div>
          <figcaption>{{ drill?enemy.name:b.phase==='bonus'?'已击败':'答错伤害 '+question.intentDamage }}</figcaption>
        </figure>
      </section>
      <section class="stem" :key="b.packId+b.turnIndex">
        <b>{{ multi?'多选':'单选' }}</b><span>{{ question.stem }}</span>
      </section>
      <section class="hand" :key="b.revision">
        <button v-if="!b.review && !drill" class="shield" :disabled="!shieldIds.length || busy || b.phase!=='answering'" :aria-pressed="!!shield" @click="pickShield">
          <svg viewBox="0 0 40 44" aria-hidden="true"><path d="M20 2 37 8v11Q37 33 20 42 3 33 3 19V8Z" fill="#23619a" stroke="#f2cd80" stroke-width="3"/><path d="m20 8 3 10 9 2-9 3-3 12-3-12-9-3 9-2z" fill="#fff0b6"/></svg><span>护盾 × {{ shieldIds.length }}</span><small>{{ shield?'抵消 '+b.shields[shield]:'未使用' }}</small>
        </button>
        <div class="cards">
          <button v-for="(label,id,index) in question.options" :style="{'--order':index}" :class="{played:feedback && selected.includes(id)}" :key="id" class="card" :aria-pressed="selected.includes(id)" :disabled="busy" @click="choose(id)">
            <b>{{ id }}</b><span>{{ label }}</span>
          </button>
        </div>
        <button class="play" :disabled="busy || !selected.length" @click="submit">{{ busy?'判定中':'出牌' }}</button>
      </section>
      <GameModal ref="shieldMenu" title="选择护盾">
        <p>每题最多使用一张，答对也会消耗。</p>
        <template #actions>
          <button v-for="power in powers" :key="power" :class="{primary:b.shields[shield]===power}" @click="selectShield(power)">
            抵消 {{ power }} × {{ shieldIds.filter(id=>b.shields[id]===power).length }}
          </button>
          <button @click="selectShield(null)">不使用</button>
        </template>
      </GameModal>
      <GameModal ref="pause" title="试炼暂停">
        <p>进度已保存。返回平台后，可从塔图继续本题。</p>
        <template #actions>
          <button class="primary" @click="pause.close()">继续答题</button>
          <button @click="camp">返回平台</button>
          <button v-if="b.phase==='answering'" class="danger" @click="pause.close();confirmLeave.open()">{{ b.review?'结束复习':'放弃挑战' }}</button>
        </template>
      </GameModal>
      <GameModal ref="confirmLeave" :title="b.review?'结束复习？':'确认放弃？'">
        <p v-if="b.review">已提交的答题记录将保留，主线进度不变。</p><p v-else>本次挑战将失败，扣除 25 点生命值。</p>
        <template #actions>
          <button @click="confirmLeave.close()">取消</button>
          <button class="danger" @click="confirmLeave.close();send('abandon')">{{ b.review?'确认结束':'确认放弃' }}</button>
        </template>
      </GameModal>
    </template>
    <article v-else class="summary panel">
      <small class="eyebrow">{{ b.title }}　·　第 {{ run.version }} 局</small>
      <h1>{{ b.review ? '复习结束' : outcome }}</h1>
      <p v-if="b.reason">{{ reasons[b.reason] }}</p>
      <p v-if="b.outcome==='skipped'">专项满分，已跳过对应精英关。</p>
      <p v-if="b.outcome==='skipped' && !b.total">专项 3 / 3</p>
      <p v-else>答对 {{ b.correctCount }}　答错 {{ b.answeredCount-b.correctCount }}　已答 {{ b.answeredCount }}/{{ b.total }}　正确率 {{ b.correctRate==null?'暂无数据':Math.round(b.correctRate*100)+'%' }}　最高连击 {{ b.maxCombo }}</p>
      <p v-if="b.review">已保存学习记录。生命、金币、护盾和连胜不变。</p>
      <p v-else>生命 {{ b.lifeDelta>=0?'+':'' }}{{ b.lifeDelta }}　·　金币 +{{ b.gold.base+b.gold.kill+b.gold.rush }}（基础 {{ b.gold.base }} · 击败 {{ b.gold.kill }} · 直攻 {{ b.gold.rush }}）</p>
      <details v-for="a in b.answers.filter(item=>!item.correct)" :key="a.turnIndex">
        <summary>第 {{ a.turnIndex }} 题 · {{ a.stem }}</summary>你的答案 {{ a.answer.join('、') }}　正确答案 {{ a.correctOptionIds.join('、') }}
      </details>
      <p class="mastery" v-if="Object.keys(b.masteryChanges || {}).length">掌握度变化
        <span v-for="(delta,name) in b.masteryChanges" :key="name">　{{ name }} {{ delta>0?'+':'' }}{{ delta }}</span>
      </p>
      <BattleReport v-if="b.answeredCount" :run="run" :evaluation-id="b.evaluationId" />
      <p v-if="!b.life">本局生命耗尽。重开将清空金币、护盾和地图进度。</p>
      <button class="primary" :disabled="busy" @click="dismiss">{{ ended?'查看整局进度':'返回地图' }}</button>
    </article>
    <aside class="panel message" v-if="error" role="alert">{{ error }} <button v-if="error.includes('替换失效题')" :disabled="busy" @click="send('repair')">替换失效题</button><button @click="emit('refresh')">恢复进度</button><button @click="camp">返回平台</button></aside>
  </main>
</template>

<script setup>
import BattleReport from './BattleReport.vue'
import { draftFor } from './turnDraft'
import GameModal from './GameModal.vue'
import GameStatus from './GameStatus.vue'
import { ref, computed, onUnmounted } from 'vue'
import { useRouter, onBeforeRouteLeave } from 'vue-router'
import idle from './art/idle.webp'
import guard from './art/guard.webp'
import casting from './art/casting.webp'
import { monsters } from './monsters'
import { getStudentId } from '../../utils/authContext'
import { battleAction, newActionId } from './api'
import { destination } from './navigation'

const props = defineProps({run:Object})
const emit = defineEmits(['refresh','close'])
const router = useRouter()
const student = getStudentId()
const b = ref(props.run.battle)
const labels = {battle:'普通战',elite:'精英',boss:'最终 Boss'}
const reasons = {abandoned:'已主动撤退',stamina_depleted:'体力耗尽，角色倒下',boss_alive:'题目已答完，最终 Boss 仍未被击败'}
const ended = computed(()=>b.value.life===0 || b.value.roomType==='boss' && b.value.outcome==='defeated')
const outcome = computed(()=> b.value.life===0?'本局失败':ended.value?'试炼通关':
  ({skipped:'专项通过',survived:'存活通关',defeated:'击败通关',failed:'挑战失败'})[b.value.outcome])
const drill = computed(()=>b.value.phase==='drill')
const question = computed(()=>b.value.question)
const feedbackLabel = computed(()=>{
  if (!feedback.value?.correct) return !drill.value && b.value.combo ? '连击中断' : '回答错误'
  return !drill.value && b.value.combo ? (b.value.combo+1)+' 连击' : '回答正确'
})
const multi = computed(()=>question.value?.type==='multi')
const pause=ref(null), confirmLeave=ref(null)
const draft = () => draftFor(student, props.run, b.value)
const restored = draft().read()
const selected=ref(restored.selected), shield=ref(restored.shield)
const saveDraft = () => draft().save(selected.value, shield.value)
const feedback=ref(null), busy=ref(false), error=ref('')
const poses={idle,guard,casting}
const heroPose=computed(()=>feedback.value?.damageDealt ? 'casting' : shield.value ? 'guard' : 'idle')
const enemy=computed(()=>monsters[b.value.roomType] || monsters.battle)
const shieldIds=computed(()=>Object.keys(b.value.shields))
const camp=()=>router.push(destination('home',{courseId:props.run.courseCode}))
const dismiss=()=>ended.value ? emit('close') : send('dismiss')
const powers=computed(()=>[...new Set(Object.values(b.value.shields))])
const shieldMenu=ref(null)
function pickShield() {
  if (powers.value.length>1) shieldMenu.value.open()
  else selectShield(shield.value ? null : powers.value[0])
}
function selectShield(power) {
  shield.value=shieldIds.value.find(id=>b.value.shields[id]===power) || null
  shieldMenu.value.close()
  saveDraft()
}
function choose(id) {
  if (!multi.value) selected.value=[id]
  else if (selected.value.includes(id)) selected.value=selected.value.filter(v=>v!==id)
  else selected.value.push(id)
  saveDraft()
}
function submit() {
  if (!selected.value.length) return
  send('turns',{turnIndex:b.value.turnIndex,questionId:question.value.questionId,
    studentAnswer:multi.value?[...selected.value]:selected.value[0],shieldItemId:shield.value})
}
let retry=null, disposed=false
onUnmounted(()=>{disposed=true})
onBeforeRouteLeave(()=>!busy.value)
async function send(op,extra={}) {
  if (busy.value || disposed || student!==getStudentId()) return
  busy.value=true
  error.value=''
  const state=b.value
  const body={nodeId:state.nodeId,evaluationId:state.evaluationId,packId:state.packId,revision:state.revision,...extra}
  const key=op+JSON.stringify(body)
  if (retry?.key!==key) retry={key,id:newActionId()}
  try {
    const {data}=await battleAction(student,props.run,op,{...body,actionId:retry.id})
    if (data.code!==200) { error.value=data.msg; return }
    if (disposed || student!==getStudentId()) return
    if (op==='dismiss') { emit('refresh'); return }
    const next=data.data
    if (op==='turns' && (next.evaluationId===state.evaluationId || next.lastDrillAnswer)) {
      feedback.value=next.lastDrillAnswer || next.answers.at(-1)
      await new Promise(resolve=>setTimeout(resolve,feedback.value.correct?680:1150))
    }
    draft().save([],null)
    selected.value=[]
    shield.value=null
    feedback.value=null
    retry=null
    b.value=next
  } catch (e) {
    if (disposed || student!==getStudentId()) return
    if (e.progressChanged) { emit('refresh'); return }
    error.value=e.response?.status===409?'进度已更新，请恢复当前回合。':'未能确认提交，请恢复进度或重试。'
  } finally { busy.value=false }
}
</script>
<style scoped src="./battle.css"></style>

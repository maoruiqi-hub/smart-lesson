<template>
  <section class="walkthrough">
    <div class="spread"><small>演练 {{step+1}} / 3　不消耗道具，不计入成绩</small><button class="link" @click="emit('finish')">跳过</button></div>
    <template v-if="step===0">
      <h3>从首关出发</h3>
      <p>通过首关后，点「下一关」选择难度。之后可直接挑战下一关，也能返回塔图补给。试着点一点第二关。</p>
      <div class="sample-path">
        <button class="btn" :class="{trail:target==='boss'}" @click="target='first'"><Stamp :id="7"/> 第一关</button>
        <span>━━</span>
        <button class="btn" @click="target='boss'"><Stamp :id="13"/> 第二关</button>
      </div>
      <p role="status">{{ target==='boss'?'通过第一关并选好难度，第二关才会开放。点亮的地方就是前置关卡。':target==='first'?'找到了！选中关卡只会查看信息，点确认才会开战。':'不登塔也能看视频、做练习、交作业。' }}</p>
    </template>
    <template v-else-if="step===1">
      <h3>试着挡住一次攻击</h3>
      <p>你有 30 点体力。对手下次攻击造成 12 点伤害。选一张盾，看看会怎样。</p>
      <div class="sample-path">
        <button v-for="(power,label) of shields" :key="power" class="btn" :aria-pressed="defense===power" @click="defense=power">{{label}}</button>
      </div>
      <div class="forecast" role="status">答错后还剩 <b>{{18+defense}}</b> / 30 体力</div>
      <p>一张强盾能挡几次攻击？</p>
      <div class="sample-path"><button class="btn" @click="answer=1">A　一次</button><button class="btn" @click="answer=2">B　两次</button></div>
      <p role="status" v-if="answer">{{answer===1?'答对了！命中对手，造成 10 点伤害。':`一张盾只能用一次。这次挡下 ${defense} 点伤害，剩下 ${18+defense} 点体力。`}}</p>
      <small>选中的盾会随本题消耗，即使答对也一样。</small>
    </template>
    <template v-else>
      <h3>打完之后，去哪儿看？</h3>
      <p>答完后自动结算。点题号看答案，点「查看错题」可以回到知识点再练一次。</p>
      <p>暂停后回营地，下次从原题继续。想找更早的战报，就打开「成长档案」。</p>
    </template>
    <div class="spread">
      <button v-if="step" class="link" @click="step--">上一步</button>
      <button v-else class="link" @click="emit('finish')">自己逛逛</button>
      <button class="primary" @click="step<2 ? step++ : emit('finish')">{{['试试护盾','看看战报','知道了'][step]}}</button>
    </div>
  </section>
</template>
<script setup>
import {ref} from 'vue'
import Stamp from './Stamp.vue'
const emit=defineEmits(['finish'])
const step=ref(0), target=ref(''), defense=ref(0),answer=ref(0)
const shields={'不用盾':0,'轻盾':8,'强盾':12}
</script>
<style scoped>
.walkthrough{display:grid;gap:14px;line-height:1.65}
.walkthrough .sample-path {display:flex;align-items:center;justify-content:space-between;gap:8px;color:var(--gold)}
.walkthrough .btn,.walkthrough .primary{min-width:0;width:auto;flex:1;padding:10px 7px;font-size:15px;white-space:nowrap}
.walkthrough .primary{max-width:58%}
.walkthrough .btn[aria-pressed=true],.walkthrough .trail {border-color:var(--gold);background:#d4a0542b;color:#ffdfa1}
.walkthrough .forecast{padding:9px 0;border-block:1px solid var(--line);text-align:center;color:var(--dim)}
.forecast b{color:var(--sea);font-size:21px}
</style>

<template>
  <div class="hall-status">
    <div class="identity">
      <button class="portrait avatar" aria-label="个人资料" title="个人资料与退出登录" @click="emit('show','study')" />
      <div class="account">
        <button class="student" title="个人资料与退出登录" @click="emit('show','study')">
          <b>{{ user.name || user.username }}</b><Stamp :id="15" />
        </button>
        <button class="subject" title="切换课程" @click="router.push({name:'CourseList'})">
          <span>{{ courseName }}</span>⌄
        </button>
      </div>
      <div v-if="game" class="values">
        <span aria-label="本局生命"><Stamp :id="8" />{{ game.hp ?? '—' }} / 100</span>
        <span aria-label="本局金币"><Stamp :id="9" />{{ game.gold ?? '—' }}</span>
      </div>
    </div>
    <div class="tools">
      <router-link class="bounty-link" :to="bountyRoute" aria-label="限时悬赏" title="限时悬赏 · 竞赛报名和每日挑战">
        <BountyMedal kind="cup"/><span>限时悬赏</span>
      </router-link>
      <button class="round" aria-label="背包" title="背包" @click="emit('show','bag')"><Stamp :id="6" /></button>
      <button class="round" aria-label="玩法手册" title="大厅指引与玩法手册" @click="emit('show','help')">?</button>
    </div>
  </div>
</template>
<script setup>
import { useRouter } from 'vue-router'
import { getCurrentUser } from '../../utils/authContext'
import Stamp from '../camp/Stamp.vue'
import BountyMedal from '../study/BountyMedal.vue'
defineProps({ game:Object, courseName:String, bountyRoute:Object })
const emit = defineEmits(['show'])
const user = getCurrentUser(), router = useRouter()
</script>
<style scoped>
.hall-status {
  --size:46px;position:absolute;inset:12px 16px auto;z-index:2;
  display:flex;align-items:start;justify-content:space-between;pointer-events:none;
}
.identity,.tools,.values span {display:flex;align-items:center;gap:10px}
.identity,.tools button {pointer-events:auto}
.identity {
  padding:4px 18px 4px 4px;border-radius:40px 15px 15px 40px;
  background:linear-gradient(110deg,#142335f7,#1e3749e8);color:#fff8e6;
  border:1px solid #ffe8b8aa;box-shadow:0 3px 10px #10173142;
}
.hall-status .portrait {width:var(--size);height:var(--size);min-height:0;border:2px solid #ffe0a0;background-color:#425872}
.account,.values {display:grid;justify-items:start;gap:1px}
.hall-status .account button {min-height:0;line-height:1.35;gap:5px;font-size:16px}
.account b,.subject span {max-width:24vw;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.hall-status .account .subject {font-size:13px;color:#ffe5b4}
.hall-status .student .ic {font-size:11px;color:#ffe3a4}
.values {padding-left:10px;border-left:1px solid #ffe6aa52;font-size:13px}
.values span {gap:5px}
.values .ic {color:#ffd880}
.values span:first-child .ic {color:#ffaca4}
.hall-status .round {
  width:var(--size);height:var(--size);min-height:0;border-radius:50%;
  background:linear-gradient(#345266,#142435);color:#ffe7b4;
  border:2px solid #ffe4aa;box-shadow:inset 0 0 0 2px #132335,0 3px 7px #12203263;
  font:bold 25px Georgia,serif;
}
.hall-status .round .ic {width:59%;height:59%}
.bounty-link {pointer-events:auto;display:flex;align-items:center;gap:6px;padding:0 16px 0 8px;color:#ffebbb;text-decoration:none;font-size:16px;font-weight:600;
  height:var(--size);border-radius:30px;border:2px solid #ffe4aa;background:linear-gradient(#744423,#422213);box-shadow:inset 0 0 0 2px #321d17,0 3px 7px #12203263}
.bounty-link svg {width:calc(var(--size) * .69);height:auto}
.bounty-link:hover {filter:brightness(1.15)}
@media(max-width:620px){.bounty-link{width:var(--size);justify-content:center;padding:0}.bounty-link span{display:none}}
@media(max-height:540px),(max-width:760px) {
  .hall-status {--size:36px;inset:5px 8px auto}
  .identity {gap:6px;padding:2px 10px 2px 2px}
  .hall-status .account button {font-size:13px}
  .hall-status .account .subject,.values {font-size:11px}
  .hall-status .round {font-size:20px}
  .tools {gap:7px}
}
@media(max-width:430px){.values{display:none}}
</style>

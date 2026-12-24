<template>
  <section class="sceneTalk" :class="fight ? 'fight' : 'encounter'">
    <div v-if="fight" class="battleTop">
      <div class="battleHud">
        <div class="meter">
          <strong>{{ user.name || user.username }}</strong
          ><span>体力 {{ fight.stamina }} / 30</span>
        </div>
        <div class="rail"><i :style="{ width: (fight.stamina / 30) * 100 + '%' }" /></div>
        <small>本局生命 {{ game.hp }}　·　连击 {{ fight.combo }}</small>
      </div>
      <div class="roundName">
        <b>{{ fight.review ? '复习 · ' : '' }}{{ node.roomType === 'boss' ? '章节首领' : node.kpName }}</b
        ><small>第 {{ fight.index + 1 }} 题　/　共 {{ fight.total }} 题</small>
      </div>
      <div class="battleHud foe">
        <div class="meter">
          <strong>{{ who }}</strong
          ><span>生命 {{ fight.enemy }} / {{ fight.maxEnemy }}</span>
        </div>
        <div class="rail enemy"><i :style="{ width: (fight.enemy / fight.maxEnemy) * 100 + '%' }" /></div>
        <small>{{
          !fight.enemy
            ? '已击败，继续追击'
            : feed
            ? '本题已结算'
            : `答错扣 ${shield ? (shield === 'light' ? 4 : 0) : 12} 体力`
        }}</small>
      </div>
      <button class="pauser" @click="emit('pause')">Ⅱ　暂停</button>
    </div>
    <div v-else class="screenTop">
      <button class="link" @click="emit('back')">‹ 返回塔图</button><b>{{ node.kpName }}　·　精英事件</b
      ><button class="smallAction" @click="emit('help')">玩法说明</button>
    </div>
    <div
      class="actors"
      :class="[
        node.roomType === 'boss' ? 'warden' : node.roomType === 'battle' ? 'grimoire' : 'professor',
        { defeated: fight?.enemy === 0 },
      ]"
      aria-hidden="true"
    >
      <div class="player" :class="{ casting: feed?.correct || !fight, defending: shield && !feed }" />
      <div class="rival" />
    </div>
    <div class="talkBase">
      <section class="speech" aria-live="polite">
        <div class="speaker">
          <h1>{{ who }}</h1>
          <span>{{ fight ? (fight.question.type === 'multi' ? '多选' : '单选') : '教室守卫' }}</span>
        </div>
        <template v-if="!fight"
          ><p class="words">翻到「{{ node.kpName }}」这一页。<br />先练三道题，还是直接和我比一场？</p>
          <p class="minor">答错一次会损失 12 点体力。确认打法后，本关不能更换。</p></template
        >
        <template v-else-if="feed"
          ><div class="words resultText">
            {{
              feed.correct
                ? feed.damage
                  ? `命中！造成 ${feed.damage} 点伤害`
                  : `追击成功，生命 +${feed.healed}`
                : feed.lost
                ? `回答有误，体力 −${feed.lost}`
                : '回答有误，未扣体力'
            }}
          </div>
          <p class="explain">{{ feed.question.stem }}</p>
          <p class="minor">
            你的答案　{{ String(feed.answer) }}　{{ feed.shield ? '已消耗' + items[feed.shield] : '' }}
          </p></template
        >
        <template v-else
          ><div class="words">{{ fight.question.stem }}</div>
          <p class="minor">
            {{
              fight.review
                ? '复习只更新学习记录，不改变本局资产。'
                : !fight.enemy
                ? '答对最多恢复 5 生命，答错无伤。'
                : node.roomType === 'boss'
                ? '答完题目并击败首领。'
                : '答完全部题目且体力大于 0 即可通过。'
            }}
          </p>
          <div v-if="guards.length && fight.enemy && !fight.review" class="gear">
            <button
              v-for="[key, count] in guards"
              :key="key"
              class="smallAction"
              :aria-pressed="key === shield"
              :disabled="busy"
              @click="shield = key === shield ? null : key"
            >
              {{ shield === key ? '撤下' : '' }}{{ items[key] }} × {{ count }}</button
            ><small v-if="shield">出招消耗一张，答对也消耗。</small>
          </div>
        </template>
      </section>
      <section class="responses">
        <template v-if="!fight"
          ><button
            v-for="[key, title, detail, id] in paths"
            :key="key"
            class="reply story"
            @click="emit('path', key)"
          >
            <Stamp :id="id" /><span
              ><b>{{ title }}</b
              ><small>{{ detail }}</small></span
            >›
          </button></template
        >
        <template v-else-if="feed"
          ><div class="battleNote">
            <small>正确答案</small
            ><b>{{ feed.solution }}　{{ choices[feed.solution.charCodeAt(0) - 65] || '' }}</b>
          </div>
          <button class="sendAnswer" :disabled="busy" @click="emit('act', 'advance')">
            {{ fight.enemy ? '下一题' : '继续追击' }}　›
          </button></template
        >
        <template v-else
          ><button
            v-for="(option, i) in choices"
            :key="i"
            class="reply"
            :class="{ selected: picks.includes(letter(i)) }"
            :aria-pressed="picks.includes(letter(i))"
            :disabled="busy"
            @click="choose(i)"
          >
            <span class="opt">{{ letter(i) }}</span
            ><span>{{ option }}</span
            ><span class="pickmark">{{ picks.includes(letter(i)) ? '✓' : '' }}</span>
          </button>
          <button
            class="sendAnswer"
            :disabled="!picks.length || busy"
            @click="
              emit('act', 'turn', {
                questionId: fight.question.questionId,
                answer: fight.question.type === 'multi' ? picks : picks[0],
                item: shield,
              })
            "
          >
            确认出招　›
          </button></template
        >
      </section>
    </div>
  </section>
</template>
<script setup>
import { computed, ref, onMounted, onUnmounted, watch } from 'vue'
import { getCurrentUser } from '../../utils/authContext'
import { parseQuestionOptions } from '../../utils/answerMatcher'
import Stamp from '../camp/Stamp.vue'
import { letter, items } from './rooms'
const props = defineProps({ node: Object, game: Object, busy: Boolean, modal: String })
const emit = defineEmits(['back', 'path', 'pause', 'act', 'help'])
const user = getCurrentUser(),
  picks = ref([]),
  shield = ref(null)
const fight = computed(() => props.game.fight),
  feed = computed(() => fight.value?.feedback)
const choices = computed(() => parseQuestionOptions(fight.value?.question.options))
const who = computed(() => ({ boss: '守关骑士', battle: '书页精灵' }[props.node.roomType] || '守书鸮'))
const guards = computed(() =>
  Object.entries({
    ...props.game.inventory,
    special: props.game.shields.includes(props.node.nodeId) ? 1 : 0,
  }).filter(([k, n]) => k !== 'potion' && n > 0)
)
const paths = [
  ['learn', '先看例题', '回看课程资料，不影响之后的选择', 3],
  ['prepare', '先练三题', '全对过关得 15 金，答对两题获得护盾', 10],
  ['direct', '直接迎战', '放弃专项奖励，通关多得 10 金', 7],
]
watch(
  () => fight.value?.question.questionId,
  () => {
    picks.value = []
    shield.value = null
  }
)
function choose(i) {
  if (props.busy || feed.value || !fight.value || i < 0 || i >= choices.value.length) return
  const v = letter(i)
  picks.value =
    fight.value.question.type === 'multi'
      ? picks.value.includes(v)
        ? picks.value.filter((a) => a !== v)
        : [...picks.value, v]
      : [v]
}
function keydown(e) {
  if (props.modal || e.ctrlKey || e.metaKey || e.altKey || e.repeat) return
  if (e.key === 'Escape') {
    e.preventDefault()
    emit(fight.value ? 'pause' : 'back')
  } else if (/^[a-z1-9]$/i.test(e.key))
    choose(Number(e.key) ? Number(e.key) - 1 : e.key.toUpperCase().charCodeAt(0) - 65)
}
onMounted(() => window.addEventListener('keydown', keydown))
onUnmounted(() => window.removeEventListener('keydown', keydown))
</script>

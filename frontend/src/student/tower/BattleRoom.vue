<template>
  <section class="battleArena" :class="{ encounter: choosing, fighting: !choosing, practice: drill }">
    <!-- Top Bar: Strictly single-fight context (NO run-wide life/100 in battle!) -->
    <div v-if="!choosing" class="arenaTop">
      <div class="roundBadge">
        <span class="phaseTag">{{ b.review ? '独立复习' : drill ? '三题备战' : roomLabel }}</span>
        <strong>{{ run.journey ? `第 ${battleNumber(run)} 关 · ` : '' }}{{ b.title }}</strong>
        <small>第 {{ feed?.turnIndex || b.turnIndex }} / {{ drill ? 3 : b.total }} 题</small>
      </div>
      <div class="topRight">
        <span v-if="!drill && !b.review && b.combo > 0" class="comboChip">✦ {{ b.combo }} 连击</span>
        <button class="pauser" :disabled="busy" @click="emit('pause')">Ⅱ　暂停</button>
      </div>
    </div>
    <div v-else class="screenTop">
      <button class="link" @click="emit('back')">‹ 返回塔图</button>
      <b>{{ run.journey ? `第 ${battleNumber(run)} 关 · ` : '' }}精英备战 · {{ node.kpName }}</b>
      <button class="smallAction" @click="emit('help')">玩法说明</button>
    </div>

    <!-- Main Battle Stage: 5-State White-Haired Witch vs Monster + Live FX -->
    <section
      class="arenaField"
      :class="[
        foeClass,
        {
          castingFx: !!feed?.correct && !drill,
          attackFx: !!feed && !feed.correct && !drill,
          shieldFx: !!feed?.shieldAbsorbed,
          defeated: !choosing && !drill && b.enemyHp === 0,
        },
      ]"
    >
      <!-- Hero Side -->
      <figure class="actorSide heroSide" :class="{ hurtShake: !!feed?.damageTaken }">
        <div v-if="!choosing && !drill" class="meterBox">
          <div class="meterLabel">
            <span>{{ user.name || user.username }}</span>
            <b>体力 {{ b.stamina }} / 30</b>
          </div>
          <div class="barTrack"><i class="staminaFill" :style="{ width: (b.stamina / 30) * 100 + '%' }" /></div>
        </div>
        <div class="actorStage witchStage">
          <WitchActor :pose="witchPose" :play-key="poseKey" />
        </div>
        <figcaption class="actorPill">
          <template v-if="choosing">准备迎战</template>
          <template v-else-if="drill">备战不扣体力</template>
          <template v-else-if="shield && !feed">星月魔盾已就绪（抵消 {{ shieldPower }}）</template>
          <template v-else-if="b.phase === 'bonus'">追击连击中</template>
          <template v-else>连击 × {{ feed && !feed.correct ? 0 : b.combo }}</template>
        </figcaption>
      </figure>

      <!-- Magic Projectile FX -->
      <i v-if="feed && !drill" class="starBolt" aria-hidden="true" />

      <!-- Center Signal / Combo Breakdown Banner -->
      <div v-if="!choosing" class="signalBanner" :class="{ hit: !!feed?.correct, miss: !!feed && !feed.correct }" aria-live="polite">
        <template v-if="feed">
          <strong>{{ feedbackHeadline }}</strong>
          <span v-if="feed.damageDealt" class="dmgLine">
            伤害 {{ feed.damageDealt }}<em v-if="feed.damageDealt > 10">（连击 +{{ feed.damageDealt - 10 }}）</em>
          </span>
          <span v-if="feed.shieldAbsorbed || feed.damageTaken" class="defLine">
            {{ feed.shieldAbsorbed ? `护盾抵消 ${feed.shieldAbsorbed}` : '' }}{{ feed.shieldAbsorbed && feed.damageTaken ? ' · ' : '' }}{{ feed.damageTaken ? `体力 −${feed.damageTaken}` : '体力未损' }}
          </span>
          <span v-else-if="feed.correct && usedShieldOnTurn" class="defLine">已消耗本场护盾</span>
          <span v-if="feed.lifeRecovered" class="healLine">追击回血 · 整局生命 +{{ feed.lifeRecovered }}</span>
          <span v-if="drill && feed.correct" class="dmgLine">备战答对 {{ drillCount }} / 3</span>
          <span v-if="drill && !feed.correct" class="defLine">备战不扣体力</span>
        </template>
        <template v-else-if="drill">
          <strong>三题专项备战</strong>
          <span>全对直接跳关 · 答对 2 题获通用强盾</span>
        </template>
        <template v-else-if="b.phase === 'bonus'">
          <strong>对手已击败</strong>
          <span>{{ b.review ? '继续答完本轮复习' : '继续追击答题，每对 1 题恢复 5 生命' }}</span>
        </template>
        <template v-else-if="b.drillScore >= 0 && b.turnIndex === 1">
          <strong>备战 {{ b.drillScore }} / 3</strong>
          <span>{{ b.drillScore === 2 ? '已获得强盾奖励 · 迎战守书鸮' : '进入精英正式挑战' }}</span>
        </template>
        <template v-else>
          <strong>{{ b.review ? '独立复习' : b.rush ? '直攻挑战' : roomLabel }}</strong>
          <span>第 {{ b.turnIndex }} 回合 · {{ b.combo > 0 ? `当前 ${b.combo} 连击` : '连击越高伤害越高' }}</span>
        </template>
      </div>

      <!-- Enemy Side -->
      <figure class="actorSide foeSide" :class="{ foeHit: !!feed?.damageDealt, foeDown: !choosing && !drill && b.enemyHp === 0 }">
        <div v-if="!choosing" class="meterBox foeMeter">
          <div class="meterLabel">
            <span>{{ who }}</span>
            <b>{{ drill ? `答对 ${drillCount} / 3` : `${b.enemyHp} / ${b.maxEnemyHp}` }}</b>
          </div>
          <div class="barTrack enemyTrack">
            <i class="enemyFill" :style="{ width: (drill ? drillCount / 3 : b.enemyHp / Math.max(1, b.maxEnemyHp)) * 100 + '%' }" />
          </div>
        </div>
        <div class="actorStage foeStage">
          <div class="rivalSprite" :class="foeClass" />
        </div>
        <figcaption class="actorPill foePill">
          <template v-if="choosing">{{ who }} · 教室守卫</template>
          <template v-else-if="drill">三题全对即可跳过精英战</template>
          <template v-else-if="b.placement">首关答错不扣体力</template>
          <template v-else-if="b.enemyHp === 0">已被击败</template>
          <template v-else>答错伤害 {{ b.question?.intentDamage ?? 12 }}</template>
        </figcaption>
      </figure>
    </section>

    <!-- Event Room Strategy Selection -->
    <section v-if="choosing" class="eventDeck">
      <div class="eventPrompt">
        <span class="speakerBadge">{{ who }}</span>
        <p>翻到「<strong>{{ node.kpName }}</strong>」这一页。{{ node.total >= 3 ? '先练三题稳妥备战，还是直接迎战赢取额外金币？' : '备战题不足三道，准备好了就直接迎战吧。' }}</p>
        <small>选定「先练三题」或「直接迎战」后本关将锁定策略；先看资料不锁定。</small>
      </div>
      <div class="eventCards">
        <button
          v-for="[key, title, detail, id] in paths"
          :key="key"
          class="choiceCard"
          :class="key"
          :disabled="busy"
          @click="emit('path', key)"
        >
          <span class="choiceIcon"><Stamp :id="id" /></span>
          <b>{{ title }}</b>
          <small>{{ detail }}</small>
        </button>
      </div>
      <p v-if="notice" class="arenaNotice" role="alert">{{ notice }}</p>
    </section>

    <!-- Combat Question & Horizontal Card Hand -->
    <template v-else>
      <section class="stemBanner" :key="`${b.packId}-${feed?.turnIndex || b.turnIndex}`">
        <span class="qBadge">{{ (feed ? (feed.correctOptionIds?.length || 0) > 1 : b.question?.type === 'multi') ? '多选' : '单选' }}</span>
        <p class="stemText">{{ feed ? feed.stem : b.question?.stem }}</p>
        <span v-if="!feed && !invalid" class="stemTip">{{ instruction }}</span>
      </section>

      <p v-if="notice" class="arenaNotice" role="alert">{{ notice }}</p>

      <!-- Invalid Question Self-Heal -->
      <section v-if="invalid && !feed" class="reviewDock">
        <div class="reviewSummary">
          <b>本题已在题库中被修改或保留为考试题</b>
          <small>本次未扣除体力或护盾，请更换一道替补题继续挑战。</small>
        </div>
        <div class="reviewActions">
          <button class="playBtn" :disabled="busy" @click="emit('repair')">更换题目</button>
          <button class="link" @click="emit('pause')">稍后继续</button>
        </div>
      </section>

      <!-- Wrong Answer Review OR Drill→Elite Transition (Pause until player continues) -->
      <section v-else-if="feed && (!feed.correct || afterPractice)" class="reviewDock" :class="{ ok: feed.correct }">
        <div class="reviewSummary">
          <div class="answerRow">
            <span class="ansTag">正确答案</span>
            <b v-for="id in feed.correctOptionIds" :key="id">{{ id }}. {{ feed.options?.[id] }}</b>
          </div>
          <small>
            你的选择：{{ feed.answer.join('、') }}
            <template v-if="feed.shieldAbsorbed"> · 护盾抵挡 {{ feed.shieldAbsorbed }} 点伤害</template>
            <template v-if="afterPractice">
              · {{ b.drillScore === 2 ? '备战 2/3，已获强盾奖励（满 4 盾则自动升级或折算 +10 金），即将迎战精英！' : '备战结束，即将进入精英挑战！' }}
            </template>
          </small>
        </div>
        <button class="playBtn" :disabled="busy" @click="advanceNow">
          {{ afterPractice ? '开始精英战' : '继续下一题' }}　›
        </button>
      </section>

      <!-- Horizontal Card Hand (Stable layout: never remounts mid-turn and never clips cards!) -->
      <section v-else class="handDock">
        <!-- Single-Shield-Per-Battle Card Slot -->
        <div v-if="!b.review && !drill && !b.placement" class="shieldSlot">
          <button
            class="shieldBtn"
            :class="{ equipped: !!shield, spent: !!b.shieldUsed }"
            :disabled="busy || !!feed || b.phase !== 'answering' || !!b.shieldUsed || !guards.length"
            :aria-pressed="!!shield"
            @click="cycleShield"
          >
            <span class="shieldIcon"><Stamp :id="10" /></span>
            <b>
              <template v-if="b.shieldUsed">本场已用盾</template>
              <template v-else-if="shield">{{ shieldLabel }}</template>
              <template v-else-if="guards.length">护盾 × {{ totalShields }}</template>
              <template v-else>暂无护盾</template>
            </b>
            <small>
              <template v-if="b.shieldUsed">每场限用 1 张</template>
              <template v-else-if="shield">抵消 {{ shieldPower }} · 再点切换</template>
              <template v-else-if="guards.length">点击开盾（限 1 次）</template>
              <template v-else>商店/备战可得</template>
            </small>
          </button>
        </div>

        <!-- Horizontal Option Cards -->
        <div class="cardRow">
          <button
            v-for="(label, id) in displayOptions"
            :key="id"
            class="optionCard"
            :class="{
              selected: !feed && picks.includes(id),
              played: !!feed?.correct && feed.answer.includes(id),
            }"
            :aria-pressed="!feed && picks.includes(id)"
            :disabled="busy || !!feed"
            @click="choose(id)"
          >
            <span class="cardHead">
              <b class="cardKey">{{ id }}</b>
              <span class="cardMark">
                <template v-if="feed?.correct && feed.answer.includes(id)">✓ 命中</template>
                <template v-else-if="!feed && picks.includes(id)">✓</template>
                <template v-else>✦</template>
              </span>
            </span>
            <span class="cardBody">{{ label }}</span>
          </button>
        </div>

        <!-- Primary Play CTA -->
        <button
          class="playBtn"
          :disabled="busy || (!feed && !picks.length)"
          @click="feed ? advanceNow() : submit()"
        >
          <template v-if="feed">下一题</template>
          <template v-else>{{ busy ? '判定中' : drill ? '确认' : '出牌' }}</template>
        </button>
      </section>
    </template>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getCurrentUser, getStudentId } from '../../utils/authContext'
import Stamp from '../camp/Stamp.vue'
import WitchActor from './WitchActor.vue'
import { draftFor, loadoutFor } from './turnDraft'
import { battleNumber } from './model'

const props = defineProps({
  node: Object,
  run: Object,
  busy: Boolean,
  modal: String,
  feed: Object,
  choosing: Boolean,
  notice: String,
})
const emit = defineEmits(['back', 'path', 'pause', 'turn', 'help', 'next', 'repair'])

const user = getCurrentUser()
const picks = ref([])
const shield = ref(null)
const poseKey = ref(0)
const usedShieldOnTurn = ref(false)
let autoNextTimer = null

const b = computed(() => props.run.battle)
const afterPractice = computed(() => !!(props.feed && b.value.practiceId && !b.value.answeredCount))
const drill = computed(() => b.value.phase === 'drill' || afterPractice.value || b.value.outcome === 'skipped')
const drillCount = computed(() => (afterPractice.value ? b.value.drillScore : b.value.correctCount))
const who = computed(() => ({ boss: '守关骑士', battle: '书页精灵' }[props.node.roomType] || '守书鸮'))
const roomLabel = computed(() => b.value.placement ? '首关试炼' : ({ boss: '首领房', elite: '精英房', battle: '普通房' }[b.value.roomType] || '普通房'))
const foeClass = computed(() => (props.node.roomType === 'boss' ? 'warden' : props.node.roomType === 'battle' ? 'grimoire' : 'professor'))
const invalid = computed(() => /题目已变更|替换失效题|替补题/.test(props.notice))

const displayOptions = computed(() => (props.feed?.options ? props.feed.options : b.value.question?.options || {}))

const guards = computed(() => {
  if (b.value.phase !== 'answering' || b.value.placement || b.value.review || b.value.shieldUsed) return []
  const result = new Map()
  for (const [id, power] of Object.entries(b.value.shields || {})) {
    const label = power >= 12 ? '强盾' : '轻盾'
    if (!result.has(label)) result.set(label, { id, label, power, count: 0 })
    result.get(label).count++
  }
  return [...result.values()].sort((a, c) => c.power - a.power)
})
const totalShields = computed(() => Object.keys(b.value.shields || {}).length)
const shieldPower = computed(() => (shield.value ? b.value.shields?.[shield.value] || 0 : 0))
const shieldLabel = computed(() => (shieldPower.value >= 12 ? '已装强盾' : '已装轻盾'))

const witchPose = computed(() => {
  if (props.choosing) return 'cheer'
  if (props.feed) {
    if (!props.feed.correct) {
      if (props.feed.damageTaken > 0) return 'hurt'
      if (props.feed.shieldAbsorbed > 0) return 'guard'
      return 'hurt'
    }
    if (props.feed.damageDealt > 0) return 'casting'
    return 'cheer'
  }
  if (shield.value) return 'guard'
  if (b.value.phase === 'bonus') return 'cheer'
  return 'idle'
})

const instruction = computed(() => {
  if (drill.value) return '全对跳关，对 2 题获强盾'
  if (b.value.placement) return '答完后选择登塔难度'
  if (b.value.review) return '复习不扣生命、不消耗护盾'
  if (!b.value.enemyHp) return '追击每对 1 题生命 +5'
  return b.value.roomType === 'boss' ? '必须击败守关骑士' : '答完且体力 > 0 过关'
})

const feedbackHeadline = computed(() => {
  const f = props.feed
  if (!f) return ''
  if (drill.value) return f.correct ? '回答正确！' : '再看一眼正确答案'
  if (!f.correct) {
    if (f.shieldAbsorbed && !f.damageTaken) return '星月魔盾完全格挡！'
    return b.value.combo === 0 && !f.correct ? '回答有误' : '连击中断'
  }
  if (f.lifeRecovered) return '追击命中！'
  if (b.value.combo >= 2) return `${b.value.combo} 连击！`
  return '施法命中！'
})

const paths = computed(() => [
  ['learn', '先看例题', '回看课内资料，稍后再来选择', 3],
  ...(props.node.total >= 3 ? [['prepare', '先练三题', '不扣体力 · 全对跳关得 15 金，对两题获通用强盾', 10]] : []),
  ['direct', '直接迎战', props.node.total >= 3 ? '跳过备战，过关额外得 +10 直攻金（本关锁定直攻）' : '备战题不足三道，可直接迎战', 7],
])

const draft = computed(() => draftFor(getStudentId(), props.run, b.value))

function clearAutoNext() {
  if (autoNextTimer) {
    clearTimeout(autoNextTimer)
    autoNextTimer = null
  }
}

function advanceNow() {
  clearAutoNext()
  if (!props.busy) emit('next')
}

watch(
  [() => b.value.revision, () => !!props.feed, () => props.modal],
  () => {
    clearAutoNext()
    poseKey.value += 1
    if (props.feed) {
      // Auto-advance smoothly after correct answer animation (~0.86s),
      // while wrong answers and drill->elite transitions stay paused for review.
      if (props.feed.correct && !props.modal && !afterPractice.value) {
        autoNextTimer = setTimeout(() => {
          if (props.feed?.correct && !afterPractice.value && !props.busy) emit('next')
        }, 860)
      }
      return
    }
    if (props.modal) return
    usedShieldOnTurn.value = false
    const data = draft.value.read()
    picks.value = data.selected
    shield.value = !b.value.shieldUsed && guards.value.some((g) => g.id === data.shield) ? data.shield : null
    if (!shield.value && !props.choosing && !b.value.placement && !b.value.shieldUsed) {
      shield.value = loadoutFor(getStudentId(), props.run).take(b.value)
      if (shield.value) draft.value.save(picks.value, shield.value)
    }
  },
  { immediate: true }
)

function choose(id) {
  if (props.busy || props.feed || !b.value.question || !Object.hasOwn(b.value.question.options, id)) return
  picks.value =
    b.value.question.type === 'multi'
      ? picks.value.includes(id)
        ? picks.value.filter((v) => v !== id)
        : [...picks.value, id]
      : [id]
  draft.value.save(picks.value, shield.value)
}

function cycleShield() {
  if (props.busy || props.feed || b.value.shieldUsed || !guards.value.length) return
  const order = [...guards.value.map((g) => g.id), null]
  const cur = order.indexOf(shield.value)
  shield.value = order[(cur + 1) % order.length]
  draft.value.save(picks.value, shield.value)
}

function submit() {
  if (!props.busy && !invalid.value && picks.value.length) {
    usedShieldOnTurn.value = !!shield.value
    emit('turn', {
      studentAnswer: b.value.question.type === 'multi' ? [...picks.value] : picks.value[0],
      shieldItemId: shield.value,
    })
  }
}

function keydown(e) {
  if (props.modal || props.busy || e.ctrlKey || e.metaKey || e.altKey || e.repeat || e.isComposing) return
  if (e.key === 'Escape') {
    e.preventDefault()
    emit(props.choosing ? 'back' : 'pause')
    return
  }
  if (props.choosing) return
  if (e.key === 'Enter' && (!e.target.closest?.('button:focus-visible') || (picks.value.length && e.target.closest?.('.shieldBtn, .optionCard')))) {
    e.preventDefault()
    if (props.feed) advanceNow()
    else submit()
    return
  }
  if (!props.feed && /^[a-z1-9]$/i.test(e.key)) {
    const key = Number(e.key) ? Object.keys(b.value.question.options)[Number(e.key) - 1] : e.key.toUpperCase()
    if (Object.hasOwn(b.value.question.options, key)) {
      e.target.blur?.()
      choose(key)
    }
  }
}

onMounted(() => window.addEventListener('keydown', keydown))
onBeforeUnmount(() => {
  clearAutoNext()
  window.removeEventListener('keydown', keydown)
})
</script>

<style scoped>
.battleArena {
  height: 100dvh;
  min-height: 0;
  display: grid;
  grid-template-rows: auto minmax(180px, 1fr) auto auto;
  gap: 8px;
  padding: 10px clamp(12px, 3vw, 34px) 14px;
  color: #f8eed8;
  grid-template-columns: minmax(0, 1fr);
  overflow-y: auto;
  overflow-x: hidden;
  box-sizing: border-box;
}
.battleArena * {
  box-sizing: border-box;
}
.battleArena.encounter {
  grid-template-rows: auto minmax(200px, 1fr) auto;
}

.arenaTop,
.screenTop {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 44px;
}
.roundBadge {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  background: rgba(20, 17, 26, 0.78);
  border: 1px solid rgba(235, 198, 126, 0.42);
  border-radius: 999px;
  padding: 6px 16px 6px 8px;
}
.phaseTag {
  background: linear-gradient(135deg, #f3ce7f, #d39c44);
  color: #291a0d;
  font-weight: 700;
  font-size: 12px;
  padding: 2px 10px;
  border-radius: 999px;
  white-space: nowrap;
}
.roundBadge strong {
  font-size: clamp(14px, 1.3vw, 18px);
  color: #fff6e0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.roundBadge small {
  color: #dcc9a5;
  white-space: nowrap;
}
.topRight {
  display: flex;
  align-items: center;
  gap: 10px;
}
.comboChip {
  background: linear-gradient(135deg, rgba(247, 194, 84, 0.25), rgba(217, 122, 43, 0.28));
  border: 1px solid #f7ca6c;
  color: #ffe7a8;
  font-weight: 700;
  font-size: 13px;
  padding: 5px 12px;
  border-radius: 999px;
  white-space: nowrap;
}

/* Main Stage */
.arenaField {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr);
  align-items: end;
  gap: clamp(8px, 2vw, 24px);
  padding: 4px clamp(6px, 2vw, 28px) 6px;
  min-height: 0;
  isolation: isolate;
}
.actorSide {
  margin: 0;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
}
.meterBox {
  width: min(260px, 90%);
  background: rgba(18, 15, 24, 0.8);
  border: 1px solid rgba(235, 198, 126, 0.45);
  border-radius: 12px;
  padding: 6px 10px;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.35);
}
.meterLabel {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
  margin-bottom: 4px;
}
.meterLabel span {
  color: #f4e6c8;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.meterLabel b {
  color: #ffe299;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.barTrack {
  height: 9px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.12);
  overflow: hidden;
}
.staminaFill {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, #42c99e, #7ee6b4);
  transition: width 0.35s ease-out;
}
.enemyFill {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, #e05a54, #f59464);
  transition: width 0.35s ease-out;
}

.actorStage {
  position: relative;
  flex: 1;
  min-height: 0;
  container-type: size;
  width: min(320px, 100%);
  max-height: 350px;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}
.actorStage::before {
  content: '';
  position: absolute;
  bottom: 4px;
  left: 50%;
  transform: translateX(-50%);
  width: 66%;
  height: 14%;
  background: radial-gradient(closest-side, rgba(8, 6, 12, 0.62), transparent);
  z-index: -1;
}
/* Limit the sprite by both axes. Each animation frame is square. */
.actorStage .witch-actor, .actorStage .rivalSprite {
  width: min(100cqw, 100cqh);
  height: min(100cqw, 100cqh);
}
.encounter .arenaField { grid-template-columns: repeat(2, minmax(0, 1fr)); padding-inline: 8%; }
.battleArena .pauser { position: static; white-space: nowrap; }
.screenTop b { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.screenTop button { flex: none; }
.rivalSprite {
  width: 100%;
  height: 100%;
  background: var(--foes) center bottom / 300% 100% no-repeat;
  filter: drop-shadow(0 10px 10px rgba(8, 4, 14, 0.55));
}
.rivalSprite.grimoire { background-position: 0% 100%; }
.rivalSprite.professor { background-position: 50% 100%; }
.rivalSprite.warden { background-position: 100% 100%; transform: scale(1.08); transform-origin: bottom center; }

.foeDown .rivalSprite { opacity: 0.36; filter: grayscale(0.65); transition: opacity 0.35s, filter 0.35s; }
.foeHit .foeStage { animation: foe-knock 0.36s 0.14s ease-out; }
.hurtShake .witchStage { animation: hero-hurt 0.38s ease-out; }
.shieldFx .witchStage { animation: shield-pulse 0.42s ease-out; }

@keyframes foe-knock {
  30% { transform: translateX(14px) scale(0.97); filter: brightness(1.38); }
  100% { transform: translateX(0); }
}
@keyframes hero-hurt {
  25% { transform: translateX(-12px); filter: sepia(0.35) saturate(1.5); }
  100% { transform: translateX(0); }
}
@keyframes shield-pulse {
  35% { filter: drop-shadow(0 0 18px rgba(130, 212, 255, 0.92)); }
  100% { filter: none; }
}

.actorPill {
  background: rgba(20, 17, 28, 0.84);
  border: 1px solid rgba(242, 206, 134, 0.48);
  border-radius: 999px;
  padding: 3px 14px;
  font-size: 13px;
  color: #f8e9c6;
  white-space: nowrap;
}
.foePill {
  border-color: rgba(238, 128, 114, 0.52);
  color: #ffd7cc;
}

/* Projectile FX */
.starBolt {
  position: absolute;
  top: 46%;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  pointer-events: none;
  z-index: 3;
  opacity: 0;
}
.castingFx .starBolt {
  background: radial-gradient(circle, #fffdf0 12%, #ffd766 42%, rgba(255, 174, 52, 0) 72%);
  box-shadow: 0 0 24px #ffdd78;
  animation: bolt-right 0.44s ease-in forwards;
}
.attackFx .starBolt {
  background: radial-gradient(circle, #fff0f0 12%, #ff6b6b 45%, rgba(220, 48, 48, 0) 72%);
  box-shadow: 0 0 24px #ff7b7b;
  animation: bolt-left 0.42s ease-in forwards;
}
@keyframes bolt-right {
  0% { left: 26%; opacity: 0; transform: scale(0.7); }
  20% { opacity: 1; transform: scale(1.1); }
  75% { left: 72%; opacity: 1; transform: scale(1.2); }
  100% { left: 76%; opacity: 0; transform: scale(1.8); }
}
@keyframes bolt-left {
  0% { left: 72%; opacity: 0; transform: scale(0.7); }
  20% { opacity: 1; transform: scale(1.1); }
  75% { left: 28%; opacity: 1; transform: scale(1.2); }
  100% { left: 24%; opacity: 0; transform: scale(1.8); }
}

/* Center Signal Banner */
.signalBanner {
  position: relative;
  z-index: 5;
  align-self: center;
  min-width: 170px;
  max-width: 280px;
  padding: 10px 18px;
  border-radius: 14px;
  background: rgba(22, 18, 28, 0.86);
  border: 1px solid rgba(242, 206, 134, 0.55);
  box-shadow: 0 10px 26px rgba(0, 0, 0, 0.42);
  text-align: center;
  display: flex;
  flex-direction: column;
  gap: 3px;
  animation: pop-in 0.22s ease-out;
}
.signalBanner.hit {
  border-color: #ffd670;
  background: linear-gradient(160deg, rgba(46, 33, 18, 0.94), rgba(24, 18, 28, 0.92));
}
.signalBanner.miss {
  border-color: #ef8376;
  background: linear-gradient(160deg, rgba(52, 20, 24, 0.94), rgba(24, 18, 28, 0.92));
}
.signalBanner strong {
  font-size: clamp(16px, 1.5vw, 22px);
  color: #fff3cf;
}
.signalBanner span {
  font-size: 13px;
  color: #dfd0b4;
}
.dmgLine { color: #ffd978 !important; font-weight: 700; }
.dmgLine em { font-style: normal; color: #ffab5e; }
.defLine { color: #ffb4a8 !important; font-weight: 600; }
.healLine { color: #7ee6b4 !important; font-weight: 700; }
@keyframes pop-in {
  from { opacity: 0; transform: translateY(6px) scale(0.96); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}

/* Middle Stem Banner */
.stemBanner {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 18px;
  border-radius: 14px;
  background: linear-gradient(90deg, rgba(24, 20, 30, 0.92), rgba(35, 28, 38, 0.94), rgba(24, 20, 30, 0.92));
  border: 1px solid rgba(235, 198, 126, 0.55);
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.35);
}
.qBadge {
  flex: none;
  background: linear-gradient(135deg, #f3ce7f, #d39c44);
  color: #291a0d;
  font-weight: 700;
  font-size: 13px;
  padding: 3px 11px;
  border-radius: 8px;
}
.stemText {
  margin: 0;
  flex: 1;
  min-width: 0;
  font-size: clamp(15px, 1.35vw, 20px);
  line-height: 1.45;
  color: #fff8e8;
  overflow-wrap: anywhere;
  max-height: 14vh;
  overflow: auto;
  white-space: pre-wrap;
}
.stemTip {
  flex: none;
  font-size: 12px;
  color: #cbb996;
  white-space: nowrap;
}
.arenaNotice {
  margin: 0;
  text-align: center;
  color: #ff9c8f;
  font-size: 13px;
}

/* Bottom Horizontal Card Hand */
.handDock {
  display: flex;
  align-items: stretch;
  gap: 12px;
  min-height: 140px;
  min-width: 0;
  padding: 12px 12px 10px;
  border-radius: 16px;
  background: linear-gradient(180deg, rgba(20, 16, 26, 0.88), rgba(14, 11, 20, 0.96));
  border: 1px solid rgba(235, 198, 126, 0.36);
}
.shieldSlot {
  display: flex;
  flex: none;
}
.shieldBtn {
  width: clamp(98px, 10vw, 134px);
  height: 100%;
  min-height: 118px;
  border-radius: 12px;
  border: 1px solid rgba(154, 211, 245, 0.5);
  background: linear-gradient(160deg, rgba(28, 42, 62, 0.92), rgba(18, 26, 40, 0.95));
  color: #e6f4ff;
  padding: 8px 6px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  cursor: pointer;
  transition: transform 0.16s, border-color 0.16s, box-shadow 0.16s;
}
.shieldBtn:hover:not(:disabled) {
  transform: translateY(-3px);
  border-color: #9be0ff;
}
.shieldBtn.equipped {
  border: 2px solid #8fdcff;
  background: linear-gradient(160deg, rgba(35, 76, 110, 0.96), rgba(20, 44, 68, 0.96));
  box-shadow: 0 0 18px rgba(126, 212, 255, 0.45);
  transform: translateY(-4px);
}
.shieldBtn.spent,
.shieldBtn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.shieldIcon { width: 24px; height: 24px; display: inline-flex; color: #9be0ff; }
.shieldBtn b { font-size: 13px; color: #f5fbff; }
.shieldBtn small { font-size: 11px; color: #b2cde0; text-align: center; }

.cardRow {
  flex: 1;
  min-width: 0;
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 126px), 1fr));
  gap: 10px;
  align-items: stretch;
  overflow: visible;
}
.optionCard {
  min-width: 0;
  height: 100%;
  min-height: 118px;
  max-height: 24dvh;
  border-radius: 13px;
  border: 1px solid rgba(234, 198, 128, 0.48);
  background: linear-gradient(160deg, #322638, #221a28);
  color: #fbf0da;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  justify-content: flex-start;
  gap: 8px;
  text-align: left;
  cursor: pointer;
  box-shadow: 0 4px 0 rgba(12, 8, 16, 0.72);
  transition: transform 0.16s ease-out, border-color 0.16s, box-shadow 0.16s, background 0.16s;
}
.optionCard:hover:not(:disabled) {
  transform: translateY(-4px);
  border-color: #f8d483;
}
.optionCard.selected {
  transform: translateY(-6px);
  border: 2px solid #ffd56e;
  background: linear-gradient(160deg, #4b3622, #2e221b);
  box-shadow: 0 6px 18px rgba(255, 206, 94, 0.38);
}
.optionCard.played {
  transform: translateY(-6px);
  border: 2px solid #82e8b5;
  background: linear-gradient(160deg, #25483c, #1a2d28);
  box-shadow: 0 0 22px rgba(126, 230, 180, 0.48);
}
.optionCard:disabled:not(.played) {
  opacity: 0.72;
  cursor: default;
}
.cardHead {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.cardKey {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: linear-gradient(135deg, #f3ce7f, #c88d36);
  color: #28190b;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
}
.cardMark {
  color: #f5cd74;
  font-size: 14px;
}
.cardBody {
  flex: 1;
  display: flex;
  align-items: safe center;
  justify-content: safe center;
  text-align: center;
  font-size: clamp(14px, 1.25vw, 17px);
  line-height: 1.4;
  overflow: auto;
  overflow-wrap: anywhere;
}
@keyframes card-draw {
  from { opacity: 0; transform: translateY(14px); }
  to { opacity: 1; transform: translateY(0); }
}
@keyframes card-cast {
  to { opacity: 0; transform: translateY(-56px) scale(0.94); }
}

.playBtn {
  flex: none;
  min-width: clamp(86px, 9vw, 120px);
  border-radius: 13px;
  border: 2px solid #ffe9ad;
  background: linear-gradient(180deg, #fce29c, #d99b38);
  color: #2d1b0b;
  font-weight: 800;
  font-size: clamp(15px, 1.3vw, 18px);
  letter-spacing: 0.08em;
  padding: 10px 16px;
  cursor: pointer;
  box-shadow: 0 4px 0 #8a5718;
  transition: transform 0.14s, filter 0.14s;
}
.playBtn:hover:not(:disabled) {
  filter: brightness(1.07);
  transform: translateY(-2px);
}
.playBtn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* Wrong Answer / Drill End Review Dock */
.reviewDock {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 20px;
  border-radius: 16px;
  background: linear-gradient(135deg, rgba(50, 22, 26, 0.94), rgba(24, 18, 28, 0.96));
  border: 1px solid rgba(239, 131, 118, 0.65);
}
.reviewDock.ok {
  background: linear-gradient(135deg, rgba(26, 46, 38, 0.94), rgba(20, 20, 30, 0.96));
  border-color: rgba(126, 230, 180, 0.65);
}
.reviewSummary {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}
.answerRow {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.ansTag {
  background: #ffd670;
  color: #291a0d;
  font-weight: 700;
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 6px;
}
.answerRow b {
  color: #fff6df;
  font-size: clamp(14px, 1.25vw, 17px);
}
.reviewSummary small {
  color: #d9c9b2;
  font-size: 13px;
}
.reviewActions {
  display: flex;
  align-items: center;
  gap: 10px;
}

/* Event Room Cards */
.eventDeck {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px 18px;
  border-radius: 16px;
  background: rgba(20, 16, 26, 0.9);
  border: 1px solid rgba(235, 198, 126, 0.45);
}
.eventPrompt {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.speakerBadge {
  align-self: flex-start;
  background: rgba(243, 206, 127, 0.18);
  border: 1px solid rgba(243, 206, 127, 0.5);
  color: #ffe39e;
  font-size: 12px;
  font-weight: 700;
  padding: 2px 10px;
  border-radius: 999px;
}
.eventPrompt p { margin: 2px 0 0; font-size: 16px; color: #fff4dd; }
.eventPrompt small { color: #c4b393; font-size: 12px; }
.eventCards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 12px;
}
.choiceCard {
  border-radius: 14px;
  border: 1px solid rgba(235, 198, 126, 0.45);
  background: linear-gradient(160deg, #322638, #211927);
  color: #fdf2dc;
  padding: 12px 14px;
  text-align: left;
  display: flex;
  flex-direction: column;
  gap: 5px;
  cursor: pointer;
  transition: transform 0.16s, border-color 0.16s, box-shadow 0.16s;
}
.choiceCard:hover:not(:disabled) {
  transform: translateY(-4px);
  border-color: #ffd670;
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.35);
}
.choiceCard.prepare { border-color: rgba(143, 220, 255, 0.55); }
.choiceCard.direct { border-color: rgba(247, 190, 96, 0.65); }
.choiceIcon { width: 22px; height: 22px; color: #f6ce7c; display: inline-flex; }
.choiceCard b { font-size: 15px; color: #fff5de; }
.choiceCard small { font-size: 12px; color: #cbbba0; line-height: 1.45; }

@media (max-width: 820px), (max-height: 540px) {
  .battleArena { padding: 6px 10px 8px; gap: 6px; grid-template-rows: auto minmax(120px, 1fr) auto auto; }
  .stemTip { display: none; }
  .signalBanner { padding: 6px 10px; min-width: 120px; }
  .meterBox { padding: 4px 8px; }
  .meterLabel { font-size: 11px; }
  .actorPill { font-size: 11px; padding: 2px 10px; }
  .optionCard { min-width: 0; padding: 7px 9px; }
  .shieldBtn { width: 82px; }
  .reviewDock { flex-direction: column; align-items: stretch; padding: 10px 12px; }
}
@media (max-width: 760px), (max-height: 540px) {
  .battleArena.encounter { grid-template-rows: auto minmax(100px,1fr) auto; }
  .battleArena :is(.arenaTop, .screenTop) { gap: 5px; min-height: 36px; }
  .roundBadge { gap: 6px; padding: 4px 8px 4px 4px; }
  .roundBadge small { font-size: 12px; }
  .comboChip { display: none; }
  .battleArena :is(.pauser, .smallAction) { min-height: 36px; padding-inline: 9px; }
  .battleArena .screenTop b { font-size: 15px; }
  .stemBanner { gap: 8px; padding: 7px 10px; }
  .handDock { min-height: 0; padding: 8px; gap: 7px; }
  .cardRow { gap: 6px; grid-template-columns: repeat(auto-fit,minmax(min(100%,88px),1fr)); }
  .optionCard, .shieldBtn { min-height: 86px; gap: 4px; }
  .actorPill { white-space: normal; text-align: center; }
  .actorSide { min-width: 0; gap: 3px; }
  .meterBox { width: 100%; }
  .meterLabel { gap: 4px; }
  .eventDeck { padding: 8px 10px; gap: 8px; }
  .eventCards { gap: 7px; grid-template-columns: repeat(3,minmax(0,1fr)); }
  .eventPrompt p { font-size: 14px; }
  .choiceCard { padding: 7px 10px; gap: 2px; }
  .choiceIcon, .speakerBadge { display: none; }
  .reviewDock { gap: 8px; overflow-wrap: anywhere; }
}
@media (max-width: 610px) {
  .battleArena { padding-inline: 8px; }
  .arenaField { grid-template-columns: repeat(2, minmax(0, 1fr)); grid-template-rows: minmax(0,1fr) auto; padding: 0; gap: 6px; }
  .encounter .arenaField { grid-template-rows: minmax(0,1fr); padding-inline: 0; }
  .actorSide { justify-content: center; }
  .signalBanner { grid-area: 2 / 1 / 3 / -1; min-width: 0; max-width: 100%; justify-self: center; padding: 5px 10px; flex-flow: row wrap; gap: 3px 9px; align-items: center; justify-content: center; }
  .signalBanner strong { font-size: 14px; }
  .signalBanner span { font-size: 12px; }
  .handDock { display: grid; grid-template-columns: minmax(0,1fr) minmax(0,1fr); }
  .cardRow { grid-area: 1 / 1 / 2 / -1; grid-template-columns: repeat(2,minmax(0,1fr)); }
  .optionCard { min-height: 68px; height: auto; max-height: 16dvh; padding: 6px; border-radius: 9px; }
  .optionCard:is(.selected, .played) { transform: translateY(-2px); }
  .cardKey { width: 20px; height: 20px; font-size: 12px; }
  .cardBody { font-size: 14px; }
  .handDock .playBtn, .shieldBtn { min-height: 44px; padding: 6px; }
  .handDock .playBtn { grid-column: 1 / -1; }
  .shieldSlot ~ .playBtn { grid-column: 2; }
  .shieldBtn { width: 100%; flex-direction: row; flex-wrap: wrap; gap: 2px 5px; }
  .shieldIcon { width: 19px; height: 19px; }
  .shieldBtn small { flex-basis: 100%; }
  .eventCards { grid-template-columns: minmax(0,1fr); }
  .eventPrompt small { line-height: 1.4; }
}
@media (max-height: 540px) and (min-width: 611px) {
  .battleArena { grid-template-rows: auto minmax(100px,1fr) auto auto; gap: 4px; }
  .actorPill, .comboChip { display: none; }
  .arenaField { padding-block: 0; }
  .handDock { padding: 6px; }
  .signalBanner { max-width: 27vw; }
  .signalBanner strong { font-size: 14px; }
  .shieldBtn, .optionCard { min-height: 72px; }
  .cardKey { width: 20px; height: 20px; }
  .cardBody { font-size: 13px; }
  .reviewDock { flex-direction: row; align-items: center; }
}
</style>

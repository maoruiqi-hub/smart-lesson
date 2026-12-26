<template>
  <StudyShell title="限时悬赏" :course="course" :error="error" @retry="load">
    <template #summary v-if="board"
      ><div class="wallet">
        本课累计星火 <strong>✦ {{ board.points }}</strong>
      </div></template
    >
    <div v-if="challenge" class="st-stack">
      <div class="st-row spread">
        <button class="secondary" @click="back">‹ 返回悬赏板</button>
        <strong v-if="playing" class="clock">{{
          remaining(playing) ? '剩余 ' + timer(playing.expiresAt) : '已到期，请返回悬赏板'
        }}</strong>
      </div>
      <DrillPanel
        :key="challenge.drillId"
        :course="course"
        :point="challenge"
        :bounty-id="challenge.drillId"
        :expired="!!playing && !remaining(playing)"
        @finished="load"
      />
    </div>
    <div v-else-if="board" class="st-stack">
      <div v-if="board.contests?.length" class="tabs" aria-label="选择悬赏类型">
        <button :aria-pressed="showContests" @click="selectTab('contest')">
          竞赛报名　{{ board.contests.length }}
        </button>
        <button :aria-pressed="!showContests" @click="selectTab('daily')">
          每日挑战　{{ board.items.length }}
        </button>
      </div>
      <p v-if="notice" class="award" role="status">{{ notice }}</p>
      <ContestSignups
        v-if="showContests"
        :contests="board.contests"
        :now="now"
        :busy="busy"
        :pending="pending"
        @register="register"
      />
      <template v-else>
        <div class="field-banner st-row spread">
          <div>
            <h2>今日委托 · {{ board.day }}</h2>
            <p>
              接取即得 {{ board.acceptPoints }} 星火，答对 2 题再得 {{ board.clearPoints }} 星火，3
              题全对解锁勋章。
            </p>
            <p>自由接取，每项每天一次。限时 30 分钟，最晚于北京时间次日零点截止。</p>
          </div>
          <div class="clock" v-if="now < board.closesAt">
            距刷新 <strong>{{ timer(board.closesAt) }}</strong>
          </div>
          <button v-else class="secondary" @click="load">刷新今日委托</button>
        </div>
        <p
          class="st-alert"
          v-if="board.unavailable?.some((key) => ['graph', 'drills', 'mastery'].includes(key))"
        >
          部分学习数据暂不可用。<button @click="load">重试</button>
        </p>
        <div v-if="board.items.length" class="contracts">
          <article v-for="item in board.items" :key="item.kpId" class="contract" :class="item.medal">
            <div class="st-row spread">
              <b>{{ medals[item.medal].goal }}</b>
              <span>{{ labels[status(item)] }}</span>
            </div>
            <BountyMedal :kind="item.medal" />
            <h2>{{ item.name }}</h2>
            <p>满分勋章 · {{ medals[item.medal].title }}</p>
            <div v-if="status(item) === 'open'">
              <p>{{ item.mastery == null ? '尚无评估记录' : '当前掌握度 ' + item.mastery + '%' }}</p>
              <button class="primary" :disabled="busy || now >= board.closesAt" @click="claim(item)">
                接取悬赏　+{{ board.acceptPoints }} 星火
              </button>
            </div>
            <div v-else-if="status(item) === 'active'">
              <p>已得 {{ item.points }} 星火 · 剩余 {{ timer(item.expiresAt) }}</p>
              <button class="primary" @click="challenge = item">进入挑战 ›</button>
            </div>
            <div v-else-if="status(item) === 'expired'">
              <p>保留接取奖励 · {{ item.points }} 星火</p>
              <router-link class="secondary" :to="pointLink(route, item.kpId)">自选复习</router-link>
            </div>
            <div v-else>
              <p>答对 {{ item.correct }} / 3 题 · 共得 {{ item.points }} 星火</p>
              <button class="secondary" @click="challenge = item">查看战果</button>
            </div>
          </article>
        </div>
        <p v-else class="st-panel">今日暂无适合你的悬赏。已掌握的知识点和题目不足三道的知识点会自动跳过。</p>
      </template>
      <section class="collection st-stack">
        <div class="st-row spread">
          <h2>我的悬赏勋章</h2>
          <span>已点亮 {{ board.badges.length }} / {{ collection.length }}</span>
        </div>
        <div class="contracts">
          <div v-for="info in collection" :key="info.id" class="st-row" :class="{ locked: !info.badge }">
            <BountyMedal :kind="info.medal" :title="info.title" />
            <div>
              <h3>{{ info.title }}</h3>
              <p>{{ info.badge ? info.badge.name + ' · ' + info.badge.day : info.goal }}</p>
            </div>
          </div>
        </div>
      </section>
    </div>
    <p v-else-if="busy" role="status">正在寻找适合你的悬赏…</p>
  </StudyShell>
</template>
<script setup>
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import StudyShell from './StudyShell.vue'
import DrillPanel from './DrillPanel.vue'
import BountyMedal, { medals } from './BountyMedal.vue'
import ContestSignups from './ContestSignups.vue'
import { bounties, claimBounty, registerContest, pointLink } from './api'
const route = useRoute(),
  course = computed(() => String(route.params.code))
const board = ref(),
  challenge = ref(),
  now = ref(0),
  notice = ref(''),
  error = ref(''),
  busy = ref(false)
const labels = { open: '可接取', active: '进行中', won: '已达标', lost: '未达标', expired: '已过期' }
const playing = computed(() =>
  board.value?.items.find((x) => x.drillId === challenge.value?.drillId && x.status === 'active')
)
const remaining = (item) => Math.max(0, item.expiresAt - now.value)
const status = (item) => (item.status === 'active' && !remaining(item) ? 'expired' : item.status)
const tab = ref(''),
  pending = ref('')
const showContests = computed(
  () =>
    !!board.value?.contests?.length &&
    (tab.value ? tab.value === 'contest' : !board.value.items.some((x) => x.status === 'active'))
)
function selectTab(value) {
  tab.value = value
  notice.value = ''
}
const collection = computed(() => {
  const { contests = [], badges } = board.value
  return [
    ...contests.map((c) => ({
      id: 'contest-' + c.contestId,
      medal: c.medal,
      title: c.medalTitle,
      goal: '报名「' + c.name + '」解锁',
      badge: badges.find((b) => b.contestId === c.contestId),
    })),
    ...['flame', 'blade', 'star'].map((key) => ({
      id: key,
      medal: key,
      title: medals[key].title,
      goal: medals[key].goal + '悬赏满分解锁',
      badge: badges.find((b) => !b.contestId && b.medal === key),
    })),
  ]
})
function timer(end) {
  const sec = Math.max(0, Math.ceil((end - now.value) / 1000))
  return [Math.floor(sec / 3600), Math.floor(sec / 60) % 60, sec % 60]
    .map((n) => String(n).padStart(2, '0'))
    .join(':')
}
let offset = 0,
  interval,
  request = 0
async function fetchBoard(item, contest) {
  pending.value = contest?.contestId || ''
  const id = ++request
  busy.value = true
  error.value = notice.value = ''
  try {
    const data = contest
      ? await registerContest(course.value, contest.contestId)
      : item
      ? await claimBounty({ courseCode: course.value, kpId: item.kpId, day: board.value.day })
      : await bounties(course.value)
    if (id !== request) return
    offset = data.now - Date.now()
    now.value = data.now
    board.value = data
    if (contest) {
      const award = data.badges.find((b) => b.contestId === contest.contestId)
      if (!award) throw new Error('暂时无法确认报名，请重新加载核对。')
      notice.value = '「' + award.name + '」报名成功，已获得「' + award.medalTitle + '」勋章。'
    }
    if (item) notice.value = '「' + item.name + '」已接取，接取奖励 ' + data.acceptPoints + ' 星火已入账。'
  } catch (e) {
    if (id === request) error.value = e.message
  } finally {
    if (id === request) {
      busy.value = false
      pending.value = ''
    }
  }
}
function register(contest) {
  if (!busy.value && !contest.registeredAt && now.value >= contest.opensAt && now.value < contest.closesAt)
    fetchBoard(null, contest)
}
function claim(item) {
  if (!busy.value) fetchBoard(item)
}
function load() {
  return fetchBoard()
}
function back() {
  challenge.value = null
  load()
}
watch(
  course,
  () => {
    tab.value = ''
    board.value = null
    back()
  },
  { immediate: true }
)
onMounted(() => {
  interval = setInterval(() => {
    now.value = Date.now() + offset
  }, 1000)
})
onUnmounted(() => clearInterval(interval))
</script>
<style scoped>
.tabs {
  display: flex;
  border-bottom: 1px solid #a27b4d;
  gap: 10px;
}
.study .tabs button {
  padding: 10px 18px;
  border: 1px solid #bb854d70;
  border-bottom: 0;
  border-radius: 9px 9px 0 0;
  background: #1b110de6;
  color: #f1d2a6;
}
.study .tabs button[aria-pressed='true'] {
  background: linear-gradient(#ffe0a0, #d8a459);
  font-weight: 700;
  color: #391f0d;
}
.study .tabs button:hover {
  box-shadow: inset 0 0 0 1px #ffdd9e;
}
.collection .contracts {
  grid-template-columns: repeat(auto-fit, minmax(min(215px, 100%), 1fr));
}
.collection .contracts .st-row {
  gap: 10px;
}
.collection .contracts p {
  font-size: 13px;
}
@media (max-width: 600px) {
  .study .tabs button {
    padding: 9px 11px;
    flex: 1;
    text-align: center;
  }
}

.wallet,
.clock,
.award,
.collection {
  background: linear-gradient(125deg, #42251bed, #181314ee);
  border: 1px solid #a7733c;
  border-radius: 12px;
  color: #ffe5b0;
  padding: 10px 19px;
}
.wallet strong,
.clock strong {
  font-size: 22px;
  margin-left: 9px;
  font-variant-numeric: tabular-nums;
  color: #ffcd65;
}
.contracts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(280px, 100%), 1fr));
  gap: 18px;
}
.contract {
  --glow: #a23818;
  text-align: center;
  border: 1px solid #bf864a;
  padding: 18px 22px 24px;
  color: #ffe7c2;
  background: radial-gradient(ellipse 64% 60% at 50% 32%, var(--glow), transparent),
    linear-gradient(160deg, #33251eeb, #181215fa);
  box-shadow: inset 0 0 0 5px #1a0c0b55, inset 0 0 0 6px #ebbb6c47, 0 8px 24px #08040660;
  border-radius: 15px;
}
.contract.blade {
  --glow: #165f50;
}
.contract.star {
  --glow: #334b80;
}
.contract .bounty-medal {
  margin: 0 auto 7px;
  width: 102px;
}
.contract .st-row {
  font-size: 14px;
  color: #ffd384;
}
.study .contract h2 {
  color: #ffedcc;
  font-size: 24px;
}
.contract > p {
  margin: 2px 0 12px;
  color: #eac899;
}
.contract :is(button, a) {
  margin-top: 12px;
  width: 100%;
}
.collection {
  padding: 16px 24px;
}
.collection .st-row {
  flex-wrap: nowrap;
}
.collection .bounty-medal {
  width: 63px;
}
.collection h2,
.collection h3 {
  color: #ffdc8b;
}
.locked .bounty-medal {
  filter: grayscale(0.9);
  opacity: 0.63;
}
.locked p {
  color: #cab9af;
}
</style>

<template>
  <section class="st-stack" aria-label="竞赛报名">
    <div class="field-banner st-row spread">
      <div>
        <h2>报名即得参赛勋章</h2>
        <p>用当前学生账号报名，每场比赛可领一枚。无需答题或等待比赛成绩。</p>
      </div>
      <strong>已报名 {{ contests.filter((c) => c.registeredAt).length }} / {{ contests.length }} 场</strong>
    </div>
    <div class="signups">
      <article
        v-for="item in contests"
        :key="item.contestId"
        class="ticket"
        :class="[item.medal, { joined: item.registeredAt }]"
      >
        <header>
          <span>{{ item.demo ? '课程内模拟赛' : '课程竞赛' }}</span>
          <strong v-if="item.registeredAt">✓ 已报名</strong>
          <strong v-else-if="now < item.opensAt">尚未开放</strong>
          <strong v-else-if="now >= item.closesAt">报名已截止</strong>
          <strong v-else>报名中 · 剩余 {{ left(item.closesAt) }}</strong>
        </header>
        <div class="headline">
          <BountyMedal :kind="item.medal" :title="item.medalTitle" />
          <div>
            <h2>{{ item.name }}</h2>
            <p class="reward">{{ item.registeredAt ? '已获得' : '报名勋章' }} · {{ item.medalTitle }}</p>
          </div>
        </div>
        <p class="intro">{{ item.description }}</p>
        <dl>
          <dt>参赛形式</dt>
          <dd>{{ item.venue }}</dd>
          <dt>{{ now < item.opensAt ? '开放报名' : '报名截止' }}</dt>
          <dd>{{ date(now < item.opensAt ? item.opensAt : item.closesAt) }}</dd>
          <dt>比赛开始</dt>
          <dd>{{ date(item.startsAt) }}</dd>
        </dl>
        <small>{{
          item.demo ? '报名仅记录在本地演示环境，不会提交到校外平台。' : '报名记录将保存在本课程中。'
        }}</small>
        <div v-if="item.registeredAt" class="receipt">
          <span>✓ 勋章已点亮</span> <time>{{ date(item.registeredAt) }} 报名</time>
        </div>
        <button
          v-else
          class="primary"
          :disabled="busy || now < item.opensAt || now >= item.closesAt"
          @click="$emit('register', item)"
        >
          {{
            pending === item.contestId
              ? '正在报名…'
              : now < item.opensAt
              ? '等待开放'
              : now >= item.closesAt
              ? '报名已截止'
              : '报名并领取勋章'
          }}
        </button>
      </article>
    </div>
    <small class="timezone">页面时间均为北京时间</small>
  </section>
</template>
<script setup>
import BountyMedal from './BountyMedal.vue'
const props = defineProps({ contests: Array, now: Number, busy: Boolean, pending: String })
defineEmits(['register'])
const formatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})
const date = (ms) => formatter.format(ms)
function left(end) {
  const secs = Math.ceil((end - props.now) / 1000)
  const days = Math.floor(secs / 86400)
  const time = [Math.floor(secs / 3600) % 24, Math.floor(secs / 60) % 60, secs % 60]
    .map((n) => String(n).padStart(2, '0'))
    .join(':')
  return (days ? days + ' 天 ' : '') + time
}
</script>
<style scoped>
.signups {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(425px, 100%), 1fr));
  gap: 18px;
}
.ticket {
  --tint: #7226599e;
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 22px 26px;
  color: #fff0d9;
  background: radial-gradient(ellipse 80% 70% at 10% 25%, var(--tint), transparent),
    linear-gradient(135deg, #36231fee, #1a1110f7);
  border: 1px solid #c68c47;
  border-radius: 16px;
  box-shadow: inset 0 0 0 5px #140b0966, inset 0 0 0 6px #fce7b02e, 0 10px 20px #0004;
}
.ticket.quill {
  --tint: #086580a6;
}
.ticket.joined {
  border-color: #ffdc88;
  box-shadow: inset 0 0 0 5px #140b0933, inset 0 0 0 6px #ebc77866;
}
.ticket header,
.receipt,
.headline {
  display: flex;
  gap: 14px;
  align-items: center;
}
.ticket header,
.receipt {
  justify-content: space-between;
  font-size: 14px;
  color: #ffdb9c;
  font-variant-numeric: tabular-nums;
  flex-wrap: wrap;
}
.ticket header span {
  border-left: 3px solid #ffbe6b;
  padding-left: 10px;
}
.ticket .bounty-medal {
  width: 88px;
}
.ticket h2 {
  font-size: clamp(20px, 1.6vw, 25px);
  color: #fff0d9;
}
.ticket .reward {
  color: #ffcf7f;
  font-weight: 600;
  margin-top: 5px;
}
.ticket .intro {
  flex: 1;
  color: #f7e1cc;
}
.ticket dl {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 5px 20px;
  background: #170d0b66;
  padding: 11px 14px;
  margin: 0;
  border-radius: 8px;
  font-size: 14px;
}
.ticket dt {
  color: #dab687;
}
.ticket dd {
  margin: 0;
}
.ticket small,
.study .timezone {
  color: #e0c8ad;
}
.timezone {
  justify-self: end;
}
.receipt {
  background: #393b23;
  border: 1px solid #b49c5a;
  color: #ffe9aa;
  padding: 10px 14px;
  border-radius: 9px;
}
.receipt span {
  font-weight: 700;
}
@media (max-width: 620px) {
  .ticket {
    padding: 17px;
    gap: 10px;
  }
  .ticket .bounty-medal {
    width: 64px;
  }
  .ticket header,
  .receipt {
    font-size: 12px;
    gap: 5px;
  }
  .ticket dl {
    gap: 5px 12px;
    font-size: 13px;
  }
}
</style>

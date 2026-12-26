<template>
  <section class="collection" aria-label="我的悬赏勋章">
    <div class="tally">
      <h3>我的悬赏勋章</h3>
      <span>已点亮 {{ collection.filter(item => item.badge).length }} / {{ collection.length }}</span>
    </div>
    <div class="medal-grid">
      <div v-for="info in collection" :key="info.id" class="medal-entry" :class="{ locked: !info.badge }">
        <BountyMedal :kind="info.medal" :title="info.title" />
        <div>
          <b>{{ info.title }}</b>
          <p>{{ info.badge ? info.badge.name + ' · ' + info.badge.day : info.goal }}</p>
        </div>
      </div>
    </div>
  </section>
</template>
<script setup>
import { computed } from 'vue'
import BountyMedal, { medals } from './BountyMedal.vue'
const props = defineProps({ board: { type: Object, required: true } })
const collection = computed(() => {
  const { contests = [], badges = [] } = props.board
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
</script>
<style scoped>
.study .collection { padding: 16px 22px; background: linear-gradient(125deg,#42251bed,#181314ee); border: 1px solid #a7733c; border-radius: 12px; }
.tally, .medal-entry { display: flex; align-items: center; gap: 12px; }
.tally { justify-content: space-between; flex-wrap: wrap; color: #f7e5c5; margin-bottom: 14px; }
.tally h3 { margin: 0; color: inherit; font-size: 19px; }
.tally span { font-size: 14px; }
.medal-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(215px, 100%), 1fr)); gap: 15px; }
.medal-entry { min-width: 0; overflow-wrap: anywhere; color: #ffda90; }
.medal-entry p { margin: 5px 0 0; font-size: 13px; line-height: 1.5; color: #e0d5c2; }
.medal-entry .bounty-medal { width: 60px; }
.medal-entry.locked { color: #ccd0c9; }
.locked .bounty-medal { filter: grayscale(0.95); opacity: 0.55; }
</style>

<template>
  <section class="collection" aria-label="课程成就">
    <div v-if="error" role="alert">成就暂时无法读取。<button @click="load">重新读取</button></div>
    <p v-else-if="loading">正在翻阅成就…</p>
    <template v-else>
      <div class="tally">
        <h2>已点亮 {{ earned }} <small>/ {{ badges.length }}</small></h2>
        <span>每门课单独记录，重新登塔也会保留。</span>
      </div>
      <div class="shelf">
        <div class="badge" v-for="item in badges" :key="item.id" :class="{lit:item.earnedAt}">
          <Stamp :id="stamps[item.id]"/>
          <div>
            <h3>{{ item.name }}</h3>
            <p>{{ item.description }}</p>
            <time v-if="item.earnedAt" :datetime="new Date(item.earnedAt).toISOString()">已达成　{{ date(item.earnedAt) }}</time>
            <div v-else class="track"><i><b :style="{width:`${100*item.progress/item.goal}%`}"/></i>{{item.progress}} / {{item.goal}}</div>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>
<script setup>
import { computed, ref, watch } from 'vue'
import { loadBadges, stamps } from './badges'
import Stamp from '../camp/Stamp.vue'
const props = defineProps({ studentNo: String, courseCode: String })
const badges = ref([]), loading = ref(false), error = ref(false)
const earned = computed(() => badges.value.filter(b => b.earnedAt).length)
const date = ms => new Date(ms).toLocaleString('zh-CN', {year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hour12:false})
let version = 0
async function load() {
  const id = ++version
  badges.value = []
  error.value = false
  loading.value = true
  try {
    const items = await loadBadges(props.studentNo, props.courseCode)
    if (version === id) badges.value = items
  } catch {
    if (version === id) error.value = true
  } finally {
    if (version === id) loading.value = false
  }
}
watch(() => [props.studentNo,props.courseCode], load, { immediate: true })
</script>
<style scoped>
.collection{color:#f8e9c7;padding:4px 0 8px}
.collection .tally{display:flex;align-items:baseline;justify-content:space-between;flex-wrap:wrap;gap:6px;margin-bottom:18px}
.collection h2,.collection h3{font:600 23px/1.3 'STSong','SimSun',serif;margin:0;color:inherit}
.collection .tally span,.collection p,.track{color:#c6cdc2;font-size:13px}
.collection h2 small{font:16px sans-serif;color:#cbb887}
.shelf{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,275px),1fr));gap:12px}
.shelf .badge{display:grid;align-items:center;grid-template-columns:48px 1fr;padding:14px;gap:12px;background:#14201feb;border:1px solid #84765a66;border-radius:5px;color:#d0d3c7}
.shelf .lit{border-color:#b59657ad;background:#2c291ff2;color:#f8d08a}
.shelf .stamp{display:block;width:44px;height:44px;background:currentColor;mask:url('../../assets/game/camp-stamps.png') var(--u) var(--v)/400% 400% no-repeat;opacity:.5}
.lit .stamp{opacity:1}.shelf h3{font-size:19px}.shelf p{margin:6px 0 10px;line-height:1.55}
.track,.shelf time{font-size:12px;line-height:18px}.track{display:flex;gap:12px;align-items:center}
.track i{flex:1;height:4px;background:#ffffff20}.track b{display:block;background:#d2a757;height:100%}
.collection button{border:0;background:none;color:#f4ce89;cursor:pointer}
</style>

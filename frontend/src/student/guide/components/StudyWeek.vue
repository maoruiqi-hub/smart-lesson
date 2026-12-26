<template>
  <section class="study-week" aria-label="近七天学习记录">
    <p v-if="error" role="alert">近期记录暂时无法读取。<button @click="load">重新加载</button></p>
    <p v-else-if="!week" role="status">正在读取近期记录…</p>
    <template v-else>
      <div class="discipline">
        <h4>自律程度</h4>
        <strong>{{ activeDays }} <small>/ 7 天有学习记录</small></strong>
        <ol aria-label="答题、提交作业或完成资料学习的日期">
          <li v-for="(day, index) in week.days" :key="day.date" :class="{active:day.active}"
            :aria-label="day.date + (day.active ? ' 有学习记录' : ' 暂无记录')">
            <span aria-hidden="true">{{ day.active ? '✓' : '·' }}</span>{{ index === 6 ? '今天' : day.date.slice(5).replace('-', '/') }}
          </li>
        </ol>
        <p>答题、交作业或学完资料，当天就会点亮。</p>
      </div>
      <div>
        <h4>练习投入</h4>
        <strong>{{ week.answers }} <small>次作答</small></strong>
        <p>同一道题反复练习，每次都计入。</p>
      </div>
      <div>
        <h4>实际水平</h4>
        <template v-if="week.firstAttempts">
          <strong>{{ Math.round(week.firstCorrect * 100 / week.firstAttempts) }}% <small>首次答对</small></strong>
          <p>新题共 {{ week.firstAttempts }} 道，首次答对 {{ week.firstCorrect }} 道。</p>
        </template>
        <p v-else>暂无首次作答记录，练习新题后可查看正确率。</p>
      </div>
    </template>
  </section>
</template>
<script setup>
import { computed, ref, watch } from 'vue'
import { growth } from '../../study/api'
const props = defineProps({ studentNo: String, courseCode: String })
const week = ref(null), error = ref(false)
const activeDays = computed(() => week.value.days.filter(day=>day.active).length)
let version = 0
async function load() {
  const id = ++version
  week.value = null
  error.value = false
  try {
    const result = await growth(props.courseCode)
    if (id !== version) return
    if (result?.courseCode !== props.courseCode || result.days?.length !== 7) throw new Error()
    week.value = result
  } catch {
    if (id === version) error.value = true
  }
}
watch(() => [props.studentNo, props.courseCode], load, { immediate: true })
</script>
<style scoped>
.study-week {display:grid;grid-template-columns:minmax(290px,1.4fr) 1fr 1fr;gap:18px;margin-top:18px;color:#eee4d0}
.study-week > div {padding-left:18px;border-left:1px solid #d3b47a40}
.study-week > .discipline {padding:0;border:0}
h4 {margin:0 0 8px;color:#f7eaca;font-size:16px}
strong {font:600 28px/1.3 Georgia,serif;color:#ffd68d}
small,p {color:#d3c9b6;font:400 13px/1.6 'Microsoft YaHei UI',sans-serif}
p {margin:6px 0 0}button {background:none;color:#ffc96d;border:0;cursor:pointer}
ol {display:flex;gap:4px;padding:0;list-style:none;max-width:350px;margin:10px 0 0}
li {display:grid;flex:1;text-align:center;color:#b5afa3;gap:4px;font-size:11px}
li span {line-height:19px;border-radius:3px;background:#fff1cc14;font-size:13px}
li.active span {background:#e5bb72;color:#291d0e;font-weight:700}
@media(max-width:820px){.study-week{grid-template-columns:repeat(2,minmax(0,1fr));gap:15px}.discipline{grid-column:1/-1}.study-week > div:nth-child(2){padding:0;border:0}}
@media(max-width:475px){.study-week > div{padding-left:10px}strong{font-size:24px}.study-week{gap:10px}}
</style>

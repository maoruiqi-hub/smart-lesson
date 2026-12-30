<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowRight, MoreFilled, Timer, Hide } from '@element-plus/icons-vue'
import { modules, type ModuleId } from './habits'
import { names, type Recommendation } from './recommendations'
import type { useWorkbenchHistory } from './useWorkbenchHistory'
import GuideRobot from './GuideRobot.vue'

const props = defineProps<{
  ranked: Recommendation[]
  scope?: string
  now: number
  pending: boolean
  partial: boolean
  history: ReturnType<typeof useWorkbenchHistory>
}>()
const emit = defineEmits<{ choose:[action:Recommendation]; highlight:[id?:ModuleId] }>()
const { enabled, available, visits, feedback, setEnabled, clear } = props.history
const adopted = computed(() => feedback.value.filter(event => event.kind === 'adopt').length)
const open = ref(false)
const trigger = ref<HTMLButtonElement>()
const dismissed = ref<Partial<Record<ModuleId, number>>>({})
const key = computed(() => props.scope && 'wenshu:workbench:quiet:' + props.scope)
const suggestions = computed(() => props.ranked.filter(item => (dismissed.value[item.id] ?? 0) <= props.now).slice(0,3))
const first = computed(() => suggestions.value[0])
const direction = computed(() => first.value ? modules.indexOf(first.value.id) < 4 ? 'left' : 'right' : undefined)
const paused = computed(() => modules.some(id => (dismissed.value[id] ?? 0) > props.now))
watch(() => first.value?.id, id => emit('highlight',id), { immediate:true })

// Explicit reminders last only in this tab, independently of click history.
watch(key, name => {
  dismissed.value = {}
  if (!name) return
  try {
    const saved = JSON.parse(sessionStorage.getItem(name) ?? '{}')
    for (const id of modules) {
      if (Number.isFinite(saved?.[id]) && saved[id] > props.now) dismissed.value[id] = saved[id]
    }
  } catch { /* Session storage is optional. */ }
}, { immediate:true })
function pause(item?: Recommendation, today = false) {
  if (!item) dismissed.value = {}
  else {
    const date = new Date()
    dismissed.value[item.id] = today ? date.setHours(24,0,0,0) : date.getTime()+30*60_000
    props.history.respond(item.id, today ? 'today' : 'later', item.features)
  }
  if (!key.value) return
  try {
    if (item) sessionStorage.setItem(key.value, JSON.stringify(dismissed.value))
    else sessionStorage.removeItem(key.value)
  } catch { /* Keep the in-memory choice for this page. */ }
}
function follow(item: Recommendation) {
  open.value = false
  emit('choose', item)
}
</script>

<template>
  <button class="guide" ref="trigger" type="button" aria-haspopup="dialog" :aria-expanded="open"
    :aria-label="first ? '小枢推荐，'+first.title+'，查看推荐理由' : '打开小枢推荐'" @click="open=true">
    <GuideRobot class="avatar" :direction="direction" :urgent="first?.urgent" />
    <span class="speech">
      <small>小枢推荐</small>
      <strong v-if="first">{{names[first.id]}}</strong>
      <el-icon><ArrowRight /></el-icon>
    </span>
  </button>
  <el-dialog v-model="open" title="小枢推荐" width="420px" append-to-body align-center
    destroy-on-close @closed="trigger?.focus({preventScroll:true})">
    <template #header="{titleId}">
      <div class="heading">
        <GuideRobot class="mini" />
        <div>
          <h2 :id="titleId">小枢推荐</h2>
          <span>{{enabled && (visits.length || feedback.length) ? '结合当前教学安排和本机使用习惯' : '根据当前教学安排和待办推荐'}}</span>
        </div>
      </div>
    </template>
    <div class="suggestions" aria-label="推荐操作">
      <div v-for="(item,i) in suggestions" :key="item.id" class="option">
        <button class="follow" type="button" @click="follow(item)">
          <span class="number">{{i+1}}</span>
          <span class="copy">
            <strong>{{item.title}} <el-icon><ArrowRight /></el-icon></strong>
            <span>{{item.reason}}</span>
          </span>
        </button>
        <el-dropdown trigger="click" @command="pause(item,$event==='today')">
          <button class="more" type="button" :aria-label="item.title+'的提醒设置'"><el-icon><MoreFilled /></el-icon></button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="later" :icon="Timer">30 分钟后再提醒</el-dropdown-item>
              <el-dropdown-item command="today" :icon="Hide">今天不再推荐此功能</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <p v-if="pending" role="status">正在查看其他班级的课表和学情…</p>
      <p v-else-if="partial" role="status">部分课表或学情未能加载，仅根据已获取的信息推荐。</p>
      <p v-else-if="!suggestions.length" role="status">{{paused ? '其余推荐已暂缓。' : '当前没有合适的推荐。'}}</p>
      <el-button v-if="paused" link type="primary" @click="pause()">恢复本标签页暂缓的推荐</el-button>
    </div>
    <div class="settings">
      <div class="setting-line">
        <strong>学习本机使用习惯</strong>
        <el-switch :model-value="enabled" :disabled="!available" aria-label="学习本机使用习惯" @change="setEnabled(Boolean($event))" />
      </div>
      <p v-if="available">仅在本机保存当前教学范围的入口、点击时间和推荐反馈（采纳、暂缓及当时的排序特征）。点击与反馈各保留近 60 天最多 300 条，关闭即清除。</p>
      <p v-else role="status">本机存储不可用，仍可查看教学安排和待办推荐。</p>
      <div v-if="enabled" class="setting-line">
        <span role="status">已记录 {{visits.length}} 次点击<template v-if="feedback.length"> · 采纳 {{adopted}} 次 · 暂缓 {{feedback.length-adopted}} 次</template></span>
        <el-button link type="primary" :disabled="!visits.length && !feedback.length" @click="clear()">清空记录</el-button>
      </div>
    </div>
  </el-dialog>
</template>

<style scoped>
.guide {
  position:absolute; bottom:0; left:0; display:flex; align-items:center;
  padding:0; background:none; border:none; border-radius:14px; color:#14544b;
}
.avatar { width:clamp(52px,16cqw,86px) }
.speech {
  position:relative; display:grid; grid-template-columns:auto auto; gap:1px 4px; align-items:center;
  color:#15574e; background:white; padding:6px 8px 6px 10px; border:1px solid #b6ded4; border-radius:12px;
  box-shadow:0 3px 12px rgb(27 102 84 / 10%); white-space:nowrap; font-size:13px; text-align:left;
}
.speech::before {
  content:''; position:absolute; left:-5px; top:55%; width:8px; height:8px; background:inherit;
  border:solid #b6ded4; border-width:0 0 1px 1px; transform:rotate(45deg);
}
.speech small { color:#57736e; font-size:11px; font-weight:500 }
.speech .el-icon { grid-area:1/2/3; color:var(--el-color-primary) }
.speech strong { grid-column:1 }
.guide:is(:hover,:focus-visible) .speech { background:#edfaf5 }
.guide:focus-visible { outline:2px solid var(--el-color-primary); outline-offset:3px }
@container (max-width:375px) {
  .avatar { width:52px }
  .speech { padding:6px; font-size:12px; border-radius:9px }
  .speech .el-icon { display:none }
}
@container (max-width:260px) {
  .speech { display:none }
}
.heading, .option, .setting-line { display:flex; align-items:center; gap:10px }
.heading { padding-right:18px; color:#62727e; font-size:13px }
.heading h2 { font-size:18px; color:#20363e; margin:0 0 3px }
.mini { width:46px }
.suggestions { display:grid; gap:8px; justify-items:start }
.option { width:100%; gap:0; border:1px solid #e1ebe9; border-radius:10px; background:white }
.option:first-child { border-color:#c7e4db; background:#f2faf7 }
.follow, .more { background:none; border:0; color:inherit; border-radius:9px }
.follow { flex:1; min-width:0; display:flex; padding:12px; gap:10px; align-items:flex-start; text-align:left }
.follow:hover strong { color:var(--el-color-primary); text-decoration:underline }
.number {
  flex:none; display:grid; place-items:center; width:23px; height:23px; border-radius:8px;
  font-weight:650; font-size:13px; background:#eaf5f2; color:#126c60;
}
.option:first-child .number { background:var(--el-color-primary); color:white }
.copy { display:grid; min-width:0; gap:4px; line-height:1.55; color:#536670; font-size:13px; overflow-wrap:anywhere }
.copy strong { display:flex; align-items:center; gap:5px; font-size:15px; color:#20363e }
.copy .el-icon { color:var(--el-color-primary); font-size:13px }
.more { display:grid; place-items:center; width:40px; height:40px; font-size:17px; color:#637083 }
.more:hover { color:var(--el-color-primary); background:#e8f4f1 }
.settings { padding-top:10px; margin-top:16px; border-top:1px solid #e8eeee; color:#637083; font-size:13px }
.setting-line { justify-content:space-between; min-height:32px }
.setting-line strong { color:#20363e; font-size:14px }
p { margin:4px 0; line-height:1.6 }
</style>

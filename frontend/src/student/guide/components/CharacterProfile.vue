<template>
  <section class="character-profile" data-testid="character-profile" v-loading="loading">
    <header class="archive-head">
      <div>
        <p class="kicker">CHARACTER · 角色资料</p>
        <h2>成长档案</h2>
        <p class="archive-sub">过程重于结果 · 近 {{ archive?.windowDays || 30 }} 天 · 仅用于自我成长反馈</p>
      </div>
      <div class="archive-actions">
        <el-tag v-if="archive?.formulaVersion" size="small" effect="plain">{{ archive.formulaVersion }}</el-tag>
        <el-button size="small" :loading="loading" @click="loadArchive">刷新档案</el-button>
      </div>
    </header>

    <el-alert v-if="error && archive" :title="error" type="warning" show-icon :closable="false" class="archive-alert" />

    <div v-if="archive" class="archive-body">
      <section class="hero-panel" data-testid="archive-hero">
        <div v-if="archive.role" class="hero-grid">
          <div class="hero-main">
            <span class="hero-title">{{ archive.role.title || '初入塔境' }}</span>
            <strong>Lv.{{ archive.role.level ?? 1 }} · {{ archive.role.levelName || '入门' }}</strong>
            <small>{{ archive.role.status || '正常学习' }}</small>
          </div>
          <dl class="hero-stats">
            <div><dt>经验</dt><dd>{{ archive.role.exp ?? 0 }}<small v-if="archive.role.nextLevelExp"> / {{ archive.role.nextLevelExp }}</small></dd></div>
            <div><dt>金币</dt><dd>{{ archive.role.coins ?? 0 }}</dd></div>
            <div><dt>精力</dt><dd>{{ archive.role.hp ?? '—' }}</dd></div>
            <div><dt>攻击</dt><dd>{{ archive.role.atk ?? '—' }}</dd></div>
            <div><dt>防御</dt><dd>{{ archive.role.def ?? '—' }}</dd></div>
            <div><dt>行动力</dt><dd>{{ archive.role.energy ?? '—' }}</dd></div>
          </dl>
        </div>
        <p v-else class="empty-note">暂无角色档案（{{ profileSource?.message || '尚未生成角色数据' }}）。成长指标仍按真实学习证据计算。</p>
      </section>

      <section class="overview-panel" data-testid="archive-overall">
        <div class="overview-head">
          <div>
            <p class="kicker">GROWTH OVERVIEW</p>
            <h3>成长总览</h3>
          </div>
          <span v-if="archive.asOf" class="as-of">数据时间：{{ formatDateTime(archive.asOf) }}</span>
        </div>
        <div class="overview-grid">
          <div class="overall-score">
            <strong>{{ formatScore(archive.summary.overallScore) }}</strong>
            <span>{{ dimensionStatusText(archive.summary.status) }}</span>
            <small>{{ archive.summary.summaryText || archive.summary.reason || '待补充更多学习证据' }}</small>
            <p class="weight-note">
              可用覆盖 {{ formatPercent(archive.summary.coverage) }}
              · 过程维度占比 {{ formatPercent(archive.summary.processWeight) }}
            </p>
          </div>
          <div class="overall-visual">
            <div v-if="useRadar" ref="radarRef" class="archive-radar" aria-label="成长四维雷达图"></div>
            <ul v-else class="dimension-bars" aria-label="成长维度分条">
              <li v-for="dim in archive.dimensions" :key="`bar-${dim.key}`">
                <span>{{ dim.label }}</span>
                <i><em v-if="dim.score !== null" :style="{ width: `${Math.max(0, Math.min(100, dim.score))}%` }"></em></i>
                <b>{{ formatScore(dim.score) }}</b>
              </li>
            </ul>
          </div>
        </div>
        <p v-if="availableCount < 3 && archive.dimensions.length" class="mode-hint">
          可用维度不足 3 个，以分条展示，不绘制容易失真的雷达图。
        </p>
      </section>

      <section class="dimension-grid" aria-label="成长维度">
        <article
          v-for="dim in archive.dimensions"
          :key="dim.key"
          class="dimension-card"
          :data-testid="`dimension-${dim.key}`"
        >
          <header>
            <div>
              <h4>{{ dim.label }} <el-tag size="small" effect="plain">{{ dim.kindLabel }}</el-tag></h4>
              <small>权重 {{ formatPercent(dim.weight) }}<template v-if="dim.effectiveWeight !== null"> · 有效 {{ formatPercent(dim.effectiveWeight) }}</template> · 样本 {{ dim.sampleCount }}</small>
            </div>
            <strong class="dim-score">{{ formatScore(dim.score) }}</strong>
          </header>
          <p class="dim-summary">{{ dim.summary || (dim.score === null ? `数据不足：${dim.reason || '暂无可用证据'}` : '') }}</p>
          <el-button link type="warning" size="small" @click="toggleDimension(dim.key)">
            {{ expanded[dim.key] ? '收起依据' : '查看依据与子指标' }}
          </el-button>
          <ul v-if="expanded[dim.key]" class="sub-list">
            <li v-for="sub in dim.subMetrics" :key="sub.key">
              <div class="sub-head">
                <b>{{ sub.label }}</b>
                <span>{{ sub.score === null ? '数据不足' : (sub.display || formatScore(sub.score)) }}</span>
              </div>
              <small>{{ sub.explain || sub.reason || '' }}</small>
              <small v-if="sub.score === null && sub.reason" class="sub-reason">{{ sub.reason }}</small>
            </li>
          </ul>
        </article>
      </section>

      <div class="archive-columns">
        <section class="timeline-panel" data-testid="timeline-list">
          <h3>成长轨迹</h3>
          <ol v-if="archive.timeline.length">
            <li v-for="(event, index) in archive.timeline" :key="event.dedupeKey || `${event.type}-${index}`">
              <span class="event-dot" aria-hidden="true"></span>
              <div>
                <strong>{{ event.title }}</strong>
                <small>{{ formatDateTime(event.occurredAt) }}<template v-if="event.detail"> · {{ event.detail }}</template></small>
              </div>
            </li>
          </ol>
          <p v-else class="empty-note">暂无成长事件</p>
        </section>

        <section class="achievement-panel" data-testid="achievement-wall">
          <h3>成就墙</h3>
          <div v-if="archive.achievements.length" class="achievement-grid">
            <article v-for="item in archive.achievements" :key="item.id || item.name">
              <b>{{ item.name || '成就' }}</b>
              <small>{{ item.description || '已获得' }}</small>
              <small class="earned-at">{{ formatDateTime(item.earnedAt) }}</small>
            </article>
          </div>
          <p v-else class="empty-note">暂无成就</p>
        </section>
      </div>

      <section class="record-panels">
        <details class="record-fold">
          <summary>成长流水（{{ archive.growthHistory.length }}）</summary>
          <ul v-if="archive.growthHistory.length" class="record-list">
            <li v-for="(item, index) in archive.growthHistory" :key="index">
              <span>{{ item.type === 'exp' ? '经验' : item.type === 'coins' ? '金币' : (item.type || '成长') }} {{ item.amount > 0 ? '+' : '' }}{{ item.amount }}</span>
              <small>{{ item.source || '学习' }} · {{ formatDateTime(item.createdAt) }}</small>
            </li>
          </ul>
          <p v-else class="empty-note">暂无成长流水</p>
        </details>

        <details class="record-fold">
          <summary>能力变化（{{ archive.competencyHistory.length }}）</summary>
          <ul v-if="archive.competencyHistory.length" class="record-list">
            <li v-for="(item, index) in archive.competencyHistory" :key="index">
              <span>能力 {{ item.abilityPointId }}：{{ item.oldScore ?? '—' }} → {{ item.newScore ?? '—' }}</span>
              <small>{{ item.changeReason || '能力评估' }} · {{ formatDateTime(item.changedAt) }}</small>
            </li>
          </ul>
          <p v-else class="empty-note">暂无能力变化记录</p>
        </details>

        <details class="record-fold" data-testid="leaderboard-section">
          <summary>排行榜（按需加载）</summary>
          <div class="leaderboard-actions">
            <el-button size="small" :loading="leaderboardLoading" @click="loadLeaderboard">加载排行榜</el-button>
            <small v-if="leaderboardError">{{ leaderboardError }}</small>
          </div>
          <ol v-if="leaderboard.length" class="leaderboard-list">
            <li v-for="row in leaderboard" :key="row.studentNo ?? row.rank">
              <b>#{{ row.rank }}</b>
              <span>{{ row.studentNo }}<template v-if="String(row.studentNo) === String(studentNo)">（我）</template></span>
              <small>Lv.{{ row.level ?? 1 }} · 经验 {{ row.exp ?? 0 }} · 徽章 {{ row.badgeCount ?? 0 }}</small>
            </li>
          </ol>
          <p v-else-if="leaderboardLoaded" class="empty-note">暂无排行榜数据</p>
        </details>
      </section>

      <footer class="source-row">
        <el-tag
          v-for="item in sources"
          :key="item.source"
          size="small"
          :type="item.status === 'ok' ? 'success' : item.status === 'unavailable' ? 'warning' : 'info'"
          effect="plain"
          :title="item.message || ''"
        >
          {{ item.label }} · {{ item.statusText }}
        </el-tag>
        <span v-if="archive.asOf" class="as-of">档案时间 {{ formatDateTime(archive.asOf) }}</span>
      </footer>
    </div>

    <div v-else-if="!loading" class="empty-state">
      <p>{{ error || '暂未获取到成长档案' }}</p>
      <el-button size="small" @click="loadArchive">重新加载</el-button>
    </div>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { getGuideArchive } from '../api'
import { getLeaderboard } from '../../../api/profile'
import { echarts } from '../../../utils/echarts'
import {
  buildRadarOption,
  dimensionStatusText,
  formatDateTime,
  formatPercent,
  formatScore,
  normalizeArchive,
  summarizeSources
} from '../archiveModel'

const props = defineProps({
  studentNo: { type: [String, Number], default: '' },
  courseCode: { type: [String, Number], default: '' }
})

const loading = ref(false)
const error = ref('')
const archive = ref(null)
const expanded = ref({})
const chartFailed = ref(false)
const leaderboard = ref([])
const leaderboardLoaded = ref(false)
const leaderboardLoading = ref(false)
const leaderboardError = ref('')
const radarRef = ref(null)

let seq = 0
let radarChart = null
let leaderboardSeq = 0
let loadedContextKey = ''

const availableCount = computed(() =>
  (archive.value?.dimensions || []).filter(d => d.score !== null).length)
const radarOption = computed(() => (archive.value ? buildRadarOption(archive.value.dimensions) : null))
const useRadar = computed(() => Boolean(radarOption.value) && !chartFailed.value)
const sources = computed(() => summarizeSources(archive.value?.sourceStatus))
const profileSource = computed(() => sources.value.find(item => item.source === 'profile'))

const disposeChart = () => {
  if (radarChart) {
    try { radarChart.dispose() } catch { /* ignore */ }
    radarChart = null
  }
}

const renderRadar = async () => {
  await nextTick()
  if (!useRadar.value || !radarRef.value) {
    disposeChart()
    return
  }
  try {
    if (!radarChart) radarChart = echarts.init(radarRef.value)
    radarChart.setOption(radarOption.value, true)
  } catch {
    chartFailed.value = true
    disposeChart()
  }
}

const loadArchive = async () => {
  const currentStudent = props.studentNo
  const currentCourse = props.courseCode
  const token = ++seq
  leaderboardSeq++
  leaderboard.value = []
  leaderboardLoaded.value = false
  leaderboardError.value = ''
  leaderboardLoading.value = false
  if (!currentStudent || !currentCourse) {
    archive.value = null
    error.value = '缺少学习上下文'
    return
  }
  const contextKey = `${currentStudent}|${currentCourse}`
  // 学生或课程任一变化都先清空旧档案/旧榜单，再记录本次上下文键
  if (loadedContextKey !== contextKey) {
    archive.value = null
    expanded.value = {}
    chartFailed.value = false
    loadedContextKey = contextKey
    disposeChart()
  }
  loading.value = true
  error.value = ''
  try {
    const res = await getGuideArchive(currentCourse)
    if (token !== seq) return
    if (res?.data?.code === 200) {
      archive.value = normalizeArchive({
        ...(res.data.data || {}),
        courseCode: res.data.data?.courseCode ?? currentCourse
      })
      chartFailed.value = false
      renderRadar()
    } else {
      archive.value = null
      error.value = res?.data?.msg || '成长档案暂不可用'
    }
  } catch (e) {
    if (token !== seq) return
    archive.value = null
    error.value = e?.response?.data?.msg || e?.message || '成长档案暂不可用'
  } finally {
    if (token === seq) loading.value = false
  }
}

const toggleDimension = key => {
  expanded.value = { ...expanded.value, [key]: !expanded.value[key] }
}

const loadLeaderboard = async () => {
  const currentStudent = props.studentNo
  const currentCourse = props.courseCode
  if (!currentCourse) return
  const token = ++leaderboardSeq
  leaderboardLoading.value = true
  leaderboardError.value = ''
  try {
    const res = await getLeaderboard(currentCourse, 'exp')
    if (token !== leaderboardSeq || String(props.studentNo) !== String(currentStudent)
      || String(props.courseCode) !== String(currentCourse)) return
    if (res?.data?.code === 200) {
      leaderboard.value = Array.isArray(res.data.data) ? res.data.data : []
    } else {
      leaderboardError.value = res?.data?.msg || '排行榜暂不可用'
    }
  } catch (e) {
    if (token !== leaderboardSeq) return
    leaderboardError.value = e?.response?.data?.msg || e?.message || '排行榜暂不可用'
  } finally {
    if (token === leaderboardSeq) {
      leaderboardLoaded.value = true
      leaderboardLoading.value = false
    }
  }
}

watch(() => [props.studentNo, props.courseCode], loadArchive, { immediate: true })

onBeforeUnmount(() => {
  seq++
  leaderboardSeq++
  disposeChart()
})
</script>

<style scoped>
.character-profile { display: grid; gap: 16px; padding: 20px; border: 1px solid rgba(232, 184, 91, .28); border-radius: 10px; background: linear-gradient(145deg, rgba(55, 29, 21, .92), rgba(9, 11, 15, .94)); box-shadow: 0 16px 38px rgba(0, 0, 0, .32), inset 0 1px 0 rgba(255, 218, 133, .08); color: #f5dfb8; }
.archive-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; padding-bottom: 12px; border-bottom: 1px solid rgba(232, 184, 91, .16); }
.kicker { margin: 0 0 6px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .16em; }
h2 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: 26px; }
h3 { margin: 0 0 10px; color: #ffda85; font-family: Georgia, serif; font-size: 19px; }
h4 { margin: 0 0 4px; display: flex; align-items: center; gap: 6px; color: #f8edcf; font-size: 15px; }
.archive-sub { margin: 6px 0 0; color: #cdb58e; font-size: 12px; }
.archive-actions { display: flex; align-items: center; gap: 8px; }
.archive-body { display: grid; gap: 16px; }
.hero-panel, .overview-panel, .timeline-panel, .achievement-panel { padding: 16px 0 0; border-top: 1px solid rgba(232, 184, 91, .14); }
.hero-panel { border-top: 0; padding-top: 0; }
.hero-grid { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 16px; align-items: center; }
.hero-main { display: grid; gap: 4px; }
.hero-title { color: #ffda85; font-size: 13px; letter-spacing: .06em; }
.hero-main strong { color: #fff5d6; font-family: Georgia, serif; font-size: 24px; }
.hero-main small { color: #cdb58e; }
.hero-stats { display: grid; grid-template-columns: repeat(6, minmax(64px, auto)); gap: 10px 18px; margin: 0; }
.hero-stats dt { color: #bda883; font-size: 11px; }
.hero-stats dd { margin: 2px 0 0; color: #ffda85; font-weight: 700; }
.hero-stats small { color: #bda883; font-weight: 400; }
.overview-head { display: flex; justify-content: space-between; align-items: baseline; gap: 10px; }
.as-of { color: #bda883; font-size: 12px; }
.overview-grid { display: grid; grid-template-columns: minmax(0, .9fr) minmax(0, 1.1fr); gap: 18px; align-items: center; }
.overall-score { display: grid; gap: 6px; }
.overall-score strong { color: #ffda85; font-family: Georgia, serif; font-size: 46px; line-height: 1; }
.overall-score span { color: #f5dfb8; font-size: 13px; }
.overall-score small { color: #cdb58e; line-height: 1.6; }
.weight-note { margin: 4px 0 0; color: #bda883; font-size: 12px; }
.archive-radar { width: 100%; height: 220px; }
.dimension-bars { list-style: none; display: grid; gap: 10px; margin: 0; padding: 0; }
.dimension-bars li { display: grid; grid-template-columns: 76px 1fr 64px; align-items: center; gap: 8px; font-size: 13px; }
.dimension-bars i { height: 8px; overflow: hidden; border-radius: 999px; background: rgba(255, 255, 255, .1); }
.dimension-bars em { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #b98c55, #e8b85b); }
.dimension-bars b { color: #ffda85; text-align: right; }
.mode-hint { margin: 8px 0 0; color: #bda883; font-size: 12px; }
.dimension-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 0; border-top: 1px solid rgba(232, 184, 91, .16); border-bottom: 1px solid rgba(232, 184, 91, .16); }
.dimension-card { padding: 14px 16px; border-right: 1px solid rgba(232, 184, 91, .12); }
.dimension-card:last-child { border-right: 0; }
.dimension-card header { display: flex; justify-content: space-between; align-items: flex-start; gap: 8px; }
.dimension-card small { color: #bda883; font-size: 11px; }
.dim-score { color: #ffda85; font-family: Georgia, serif; font-size: 24px; white-space: nowrap; }
.dim-summary { margin: 8px 0 4px; color: #d6c19d; font-size: 12px; line-height: 1.6; }
.sub-list { list-style: none; display: grid; gap: 8px; margin: 8px 0 0; padding: 8px 0 0; border-top: 1px dashed rgba(232, 184, 91, .2); }
.sub-list li { display: grid; gap: 2px; font-size: 12px; }
.sub-head { display: flex; justify-content: space-between; gap: 8px; }
.sub-head b { color: #f5dfb8; }
.sub-head span { color: #ffda85; }
.sub-list small { color: #bda883; line-height: 1.5; }
.sub-reason { color: #e6b28a; }
.archive-columns { display: grid; grid-template-columns: minmax(0, 1.1fr) minmax(0, .9fr); gap: 18px; }
.timeline-panel ol { list-style: none; display: grid; gap: 0; margin: 0; padding: 0; }
.timeline-panel li { display: grid; grid-template-columns: 12px 1fr; gap: 10px; padding: 9px 0; border-bottom: 1px solid rgba(232, 184, 91, .1); }
.timeline-panel li:last-child { border-bottom: 0; }
.event-dot { width: 8px; height: 8px; margin-top: 5px; border-radius: 50%; background: #e8b85b; box-shadow: 0 0 8px rgba(232, 184, 91, .5); }
.timeline-panel strong { display: block; color: #f5dfb8; font-size: 13px; }
.timeline-panel small { color: #bda883; font-size: 11px; }
.achievement-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(130px, 1fr)); gap: 8px; }
.achievement-grid article { display: grid; gap: 3px; padding: 10px 12px; border: 1px solid rgba(232, 184, 91, .22); border-radius: 8px; background: rgba(232, 184, 91, .06); }
.achievement-grid b { color: #ffda85; font-size: 13px; }
.achievement-grid small { color: #cdb58e; font-size: 11px; line-height: 1.5; }
.earned-at { color: #8f7d5e !important; }
.record-panels { display: grid; gap: 0; border-top: 1px solid rgba(232, 184, 91, .16); }
.record-fold { padding: 10px 0; border-bottom: 1px solid rgba(232, 184, 91, .1); }
.record-fold summary { cursor: pointer; color: #f5dfb8; font-size: 13px; }
.record-list { list-style: none; display: grid; gap: 0; margin: 8px 0 0; padding: 0; }
.record-list li { display: flex; justify-content: space-between; gap: 10px; padding: 7px 0; border-bottom: 1px solid rgba(232, 184, 91, .08); font-size: 12px; }
.record-list li:last-child { border-bottom: 0; }
.record-list small { color: #bda883; }
.leaderboard-actions { display: flex; align-items: center; gap: 8px; margin-top: 8px; }
.leaderboard-actions small { color: #e6b28a; }
.leaderboard-list { list-style: none; margin: 8px 0 0; padding: 0; display: grid; gap: 0; }
.leaderboard-list li { display: grid; grid-template-columns: 40px 1fr auto; gap: 8px; padding: 6px 0; border-bottom: 1px solid rgba(232, 184, 91, .08); font-size: 12px; }
.leaderboard-list b { color: #ffda85; }
.leaderboard-list small { color: #bda883; }
.source-row { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; color: #bda883; font-size: 12px; }
.empty-note, .empty-state { margin: 0; color: #bda883; font-size: 13px; line-height: 1.6; }
.empty-state { display: grid; justify-items: center; gap: 10px; padding: 26px 10px; }
.archive-alert { margin: 0; }
@media (max-width: 820px) {
  .character-profile { padding: 16px 14px; }
  .archive-head { flex-direction: column; }
  .overview-grid, .archive-columns { grid-template-columns: 1fr; }
  .hero-stats { grid-template-columns: repeat(3, minmax(64px, 1fr)); }
  .dimension-grid { grid-template-columns: 1fr; }
  .dimension-card { border-right: 0; border-bottom: 1px solid rgba(232, 184, 91, .12); }
  .dimension-card:last-child { border-bottom: 0; }
}
</style>

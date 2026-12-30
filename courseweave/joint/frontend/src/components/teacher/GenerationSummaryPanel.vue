<script setup lang="ts">
import PaperKnowledgeGroups from './PaperKnowledgeGroups.vue'
import { computed } from 'vue'
import type { GenerationResult, PaperRules } from '../../api/paperRules'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { paperStats, type PaperRow } from './paperEditor'
import { difficulties, diffLabels } from './questionData'

const props = defineProps<{ rows: PaperRow[]; result?: GenerationResult; rule: PaperRules; checking: boolean }>()
const stats = computed(() => paperStats(props.rows))
const { byId } = useCourseKnowledge()
const summary = computed(() => props.result?.summary)
const missing = computed(() => (summary.value?.missingNodeIds ?? []).map(id =>
  byId.value.get(id) ?? { id, nodeName: '#' + id }
))
const targeted = computed(() => summary.value?.targetNodeIds?.length || 0)
</script>

<template>
  <aside class="sc-panel summary">
    <div class="sc-head">
      <h2>试卷分析</h2>
      <small>{{ stats.total }} / {{ rule.totalScore || 0 }} 分</small>
    </div>
    <div v-if="checking" class="status">正在核对所选试题…</div>
    <div v-else-if="result?.feasible" class="status good">符合当前组卷规则</div>
    <div v-else-if="result" class="status warn" role="alert">{{ result.messages.join('　') || '不满足组卷条件，请调整试题或规则。' }}</div>
    <div v-else class="status warn">当前试卷尚未校验</div>
    <div class="line" v-for="entry in stats.types" :key="entry.type">
      <span>{{ entry.label }}</span><span>{{ entry.count }} 题</span><b>{{ entry.score }} 分</b>
    </div>
    <h3>难度分布</h3>
    <div class="diff">
      <div v-for="(name,i) in difficulties" :key="name" :class="{ mismatch:result?.difficultyTargets?.[name] != null && result.difficultyTargets[name] !== stats.difficulty[i] }">
        {{ diffLabels[name] }} <b>{{ stats.difficulty[i] }} 题</b>
      </div>
    </div>
    <h3>知识点覆盖</h3>
    <div>{{ summary?.chapterIds?.length ?? stats.chapters }} 个章节　{{ summary?.coveredNodeIds?.length ?? stats.nodes }} 个知识点</div>
    <template v-if="summary && targeted && summary.coverageRate != null">
      <div class="measure">目标覆盖 {{ targeted - summary.missingNodeIds.length }} / {{ targeted }} <strong>{{ summary.coverageRate }}%</strong></div>
      <el-progress :percentage="Math.min(100, Number(summary.coverageRate))" :show-text="false" color="#168273" />
      <small>{{ rule.knowledgeNodeIds?.length ? '按指定知识点统计' : '按可考核知识点统计' }}</small>
      <PaperKnowledgeGroups v-if="missing.length" title="未覆盖" :nodes="missing" />
    </template>
  </aside>
</template>

<style scoped>
.summary { font-size:14px; line-height:1.65; }
.summary small { display:block; font-size:12px; color:#577079; }
.status { padding:10px 12px; margin-bottom:14px; border-radius:10px; color:#445e68; }
.good { background:#eaf7f1; color:#096552; }
.warn { background:#fff5e8; color:#9b4906; }
.line { display:grid; grid-template-columns:1fr 1fr auto; margin:7px 0; }
h3 { font-size:14px; margin:14px 0 8px; border-top:1px solid #e5efee; padding-top:12px; }
.diff, .measure { display:flex; flex-wrap:wrap; gap:10px; justify-content:space-between; }
.mismatch { color:#a54e06; }
.measure { margin-top:10px; font-size:13px; }
.el-progress { margin:6px 0; }

@media(max-height:800px) {
  .summary .sc-head { margin-bottom:10px }
  .status { padding-block:7px; margin-bottom:10px }
  .line { margin-block:5px }
  h3 { margin-block:10px 6px; padding-top:9px }
}
</style>

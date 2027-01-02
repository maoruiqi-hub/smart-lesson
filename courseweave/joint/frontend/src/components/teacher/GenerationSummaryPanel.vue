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
  <aside class="summary">
    <section class="analysis-block">
      <div class="sc-head">
        <h2>试卷分析</h2>
        <span v-if="stats.total !== rule.totalScore">{{ stats.total }} / {{ rule.totalScore || 0 }} 分</span>
      </div>
      <div v-if="checking" class="status">正在核对所选试题…</div>
      <div v-else-if="result?.feasible" class="status good">符合当前组卷规则</div>
      <div v-else-if="result" class="status warn" role="alert">{{ result.messages.join('　') || '不满足组卷条件，请调整试题或规则。' }}</div>
      <div v-else class="status warn">当前试卷尚未校验</div>
      <div class="line" v-for="entry in stats.types" :key="entry.type">
        <span>{{ entry.label }}</span><span>{{ entry.count }} 题</span><b>{{ entry.score }} 分</b>
      </div>
    </section>
    <section class="analysis-block">
      <h3>难度分布</h3>
      <div class="diff">
        <div v-for="(name,i) in difficulties" :key="name" :class="{ mismatch:result?.difficultyTargets?.[name] != null && result.difficultyTargets[name] !== stats.difficulty[i] }">
          {{ diffLabels[name] }} <b>{{ stats.difficulty[i] }} 题</b>
        </div>
      </div>
    </section>
    <section class="analysis-block">
      <h3>知识点覆盖</h3>
      <div>{{ summary?.chapterIds?.length ?? stats.chapters }} 个章节　{{ summary?.coveredNodeIds?.length ?? stats.nodes }} 个知识点</div>
      <template v-if="summary && targeted && summary.coverageRate != null">
        <div class="measure">{{ rule.knowledgeNodeIds?.length ? '指定知识点' : '可考核知识点' }} {{ targeted - summary.missingNodeIds.length }} / {{ targeted }} <strong>{{ summary.coverageRate }}%</strong></div>
        <el-progress :percentage="Math.min(100, Number(summary.coverageRate))" :show-text="false" color="#168273" />
        <PaperKnowledgeGroups v-if="missing.length" title="未覆盖" :nodes="missing" />
      </template>
    </section>
  </aside>
</template>

<style scoped>
.summary { display:grid; gap:16px; grid-template-columns:minmax(0,1fr); position:sticky; top:12px; max-height:calc(100dvh - 170px); overflow-y:auto; font-size:14px; line-height:1.65; }
.sc-head { margin-bottom:12px; }
.status { padding:10px 12px; margin-bottom:14px; border-radius:5px; color:#445e68; }
.good { background:#eaf7f1; color:#096552; }
.warn { background:#fff5e8; color:#9b4906; }
.line { display:grid; grid-template-columns:1fr 1fr auto; margin:7px 0; }
h3 { font-size:14px; margin:0 0 8px; }
.diff, .measure { display:flex; gap:10px; justify-content:space-between; }
.mismatch { color:#a54e06; }
.measure { margin-top:10px; font-size:13px; }
.el-progress { margin:6px 0; }
</style>

<script setup lang="ts">
import { computed, ref } from 'vue'
import ChapterSelect from './ChapterSelect.vue'
import type { PaperItem } from '../../api/papers'
import type { QuestionDto } from '../../api/questions'
import type { GenerationResult, PaperRules, RuleType } from '../../api/paperRules'
import { autoTypes, ruleStats } from './paperEditor'
import { difficulties, diffLabels, typeName } from './questionData'
import { stemText } from '../shared/statement'
import KnowledgeTagInput from './KnowledgeTagInput.vue'

const rule = defineModel<PaperRules>({required:true})
const props = defineProps<{
  result?: GenerationResult
  checking: boolean
  busy: boolean
  problem?: string
  papers: PaperItem[]
  questions: QuestionDto[]
  existing: boolean
}>()
const emit = defineEmits<{ generate: []; back: []; retry: []; reset: [] }>()
const stats = computed(() => ruleStats(rule.value))
const advanced = ref(false)
const messages = computed(() => [...new Set([...stats.value.errors, ...(props.result?.messages ?? []), ...(props.problem ? [props.problem] : [])])])
const labels = computed(() => props.questions.filter(q => q.status === 'PUBLISHED' && q.validKnowledgeNodeIds?.length)
  .map(q => ({ value:q.id, label:'#' + q.id + ' · ' + typeName(q.questionType) + ' · ' + stemText(q.stem).replace(/\s+/g,' ').slice(0,65) })))
const typeRows = computed(() => autoTypes.map(type => ({ type, item: rule.value.types[type]!, available:props.result?.available?.[type] })))
function subtotal(type: RuleType) {
  const row = rule.value.types[type]!
  return (row.count || 0) * Math.round((row.score || 0) * 100) / 100
}
</script>

<template>
  <div class="rule-layout assessment-scope">
    <section class="rule-form" :inert="busy">
      <div class="analysis-block">
        <header class="sc-head">
          <h2>组卷规则</h2>
          <el-button type="primary" link @click="emit('reset')">恢复标准配置</el-button>
        </header>
        <div class="scope">
          <label>课程章节
            <ChapterSelect v-model="rule.catalogNodeIds" multiple clearable collapse-tags collapse-tags-tooltip placeholder="全部章节" />
          </label>
          <label>知识点范围
            <KnowledgeTagInput :model-value="rule.knowledgeNodeIds || []" compact active-only @update:model-value="rule.knowledgeNodeIds = $event" />
          </label>
          <label>题库来源
            <el-select v-model="rule.source">
              <el-option label="全部可用题目" value="ALL" /><el-option label="课程公共题库" value="PUBLIC" />
              <el-option label="个人题库" value="PRIVATE" />
            </el-select>
          </label>
        </div>
      </div>
      <el-table class="teacher-table analysis-records type-settings" :data="typeRows" row-key="type">
        <el-table-column label="题型" min-width="82" align="center">
          <template #default="{row}"><el-tag size="small">{{ typeName(row.type) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="可用题量" align="center" min-width="90">
          <template #default="{row}">
            <span :class="{ warning:row.available != null && row.available < row.item.count }">{{ row.available ?? '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="抽取数量" align="center" min-width="136">
          <template #default="{row}">
            <el-input-number v-model="row.item.count" controls-position="right" :min="0" :precision="0" :aria-label="typeName(row.type)+'数量'"/>
          </template>
        </el-table-column>
        <el-table-column label="每题分值" align="center" min-width="136">
          <template #default="{row}">
            <el-input-number v-model="row.item.score" controls-position="right" :min=".01" :precision="2" :aria-label="typeName(row.type)+'每题分值'"/>
          </template>
        </el-table-column>
        <el-table-column label="小计" align="right" min-width="90">
          <template #default="{row}">{{ subtotal(row.type) }} 分</template>
        </el-table-column>
      </el-table>
      <div class="analysis-block">
        <div class="ratios">
          <strong>难度比例</strong>
          <label v-for="key in difficulties" :key="key">{{ diffLabels[key] }}
            <el-input-number v-model="rule.difficultyRatios[key]" :min="0" :max="100" :precision="0"
              :aria-label="diffLabels[key]+'题占比'" :controls="false" /> %
          </label>
          <span v-if="stats.ratio !== 100" class="warning">合计 {{ stats.ratio }}%</span>
        </div>
        <div class="required">
          <strong>必须覆盖</strong>
          <KnowledgeTagInput compact active-only :model-value="rule.requiredNodeIds || []" placeholder="选择知识点（可选）"
            @update:model-value="rule.requiredNodeIds = $event" />
        </div>
        <el-button link type="primary" :aria-expanded="advanced" @click="advanced = !advanced">{{ advanced ? '收起高级条件' : '排除与锁定题目' }}</el-button>
        <div v-if="advanced" class="advanced">
          <label>排除历史试卷
            <el-select v-model="rule.excludedPaperIds" multiple clearable collapse-tags filterable placeholder="排除已使用的题目">
              <el-option v-for="paper in papers" :key="paper.id" :label="paper.paperTitle" :value="paper.id" />
            </el-select>
          </label>
          <label>排除指定题目
            <el-select-v2 v-model="rule.excludedQuestionIds" :options="labels" multiple clearable filterable collapse-tags placeholder="按题干或编号搜索" />
          </label>
          <label>锁定指定题目
            <el-select-v2 v-model="rule.lockedQuestionIds" :options="labels" multiple clearable filterable collapse-tags placeholder="按题干或编号搜索" />
          </label>
        </div>
        <div v-if="advanced" class="sc-tools">
          <el-checkbox v-model="rule.balance">均衡覆盖知识点</el-checkbox>
          <el-checkbox v-model="rule.preferLessUsed">优先选低频题</el-checkbox>
        </div>
      </div>
    </section>
    <aside class="analysis-block rule-check" aria-live="polite">
      <el-descriptions title="试卷结构" :column="1" border>
        <el-descriptions-item label="题目总数">{{ stats.count }} 题</el-descriptions-item>
        <el-descriptions-item label="总分 / 目标">{{ stats.total }} / {{ rule.totalScore || 0 }} 分</el-descriptions-item>
      </el-descriptions>
      <h3>难度分配</h3>
      <div class="allocation" v-for="key in difficulties" :key="key">
        <span>{{ diffLabels[key] }}</span>
        <el-progress :percentage="rule.difficultyRatios[key] || 0" :stroke-width="7"/>
        <span>{{ result?.difficultyTargets?.[key] ?? '—' }} 题</span>
      </div>
      <p v-if="checking" class="sc-secondary">正在核对题库…</p>
      <el-alert v-else-if="messages.length" type="warning" :closable="false" class="feedback">
        <div v-for="msg in messages" :key="msg">{{ msg }}</div>
        <el-button v-if="problem" link @click="emit('retry')">重新检查</el-button>
      </el-alert>
      <el-button class="generate" type="primary" :loading="busy" :disabled="checking || !!stats.errors.length || !result?.feasible" @click="emit('generate')">
        {{ existing ? '重新组卷' : '生成试卷' }}
      </el-button>
      <el-button v-if="existing" :disabled="busy" class="return" @click="emit('back')">返回当前试卷</el-button>
    </aside>
  </div>
</template>

<style scoped>
.rule-layout { display:grid; grid-template-columns:minmax(0, 1fr) clamp(292px,25vw,365px); gap:16px; align-items:start; }
.rule-form,.rule-check { min-width:0; font-size:14px; }
.scope,.advanced { display:grid; grid-template-columns:1fr 1.2fr .8fr; gap:14px; }
.scope label,.advanced label { display:grid; min-width:0; gap:6px; color:#465f69; font-size:13px; }
label > * { min-width:0; }
.rule-form { display:grid; grid-template-columns:minmax(0,1fr); gap:16px; }
.rule-form .sc-head { margin-bottom:12px; }
.type-settings .el-input-number { width:110px; }
.ratios,.ratios label,.required { display:flex; align-items:center; flex-wrap:wrap; gap:14px; }
.ratios label { gap:6px; }
.ratios span { color:#486467; margin-left:auto; }
.ratios .el-input-number { width:56px; }
.required { margin-block:15px; }
.required .knowledge-picker { flex:1; min-width:0; }
.advanced { margin-block:12px; grid-template-columns:repeat(3,minmax(0,1fr)); }
.rule-check { position:sticky; top:12px; }
.rule-check h3 { font-size:15px; margin:22px 0 14px; }
.allocation { display:grid; grid-template-columns:auto minmax(0,1fr) auto; align-items:center; gap:14px; margin-bottom:16px; }
.allocation :deep(.el-progress__text) { min-width:36px; }
.feedback { max-height:176px; overflow:auto; }
.generate { margin-top:12px; }
.warning { color:#ae4116 !important; }
.generate,.return { width:100%; }
.rule-check .return { margin:8px 0 0; }
@media (max-height:840px) {
  .rule-form { gap:12px; }
  .required { margin-block:10px; }
}
@media (max-width:1150px) { .rule-layout { grid-template-columns:1fr; } }
</style>

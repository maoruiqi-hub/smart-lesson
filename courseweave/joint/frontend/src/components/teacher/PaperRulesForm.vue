<script setup lang="ts">
import { computed, ref } from 'vue'
import { teaching } from '../../stores/teaching'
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
const summary = ref<HTMLElement>()
const editor = ref<HTMLElement>()
function focusSection(el?: HTMLElement) {
  el?.focus({ preventScroll:true })
  el?.scrollIntoView({ block:'start' })
}
const messages = computed(() => [...new Set([...stats.value.errors, ...(props.result?.messages ?? []), ...(props.problem ? [props.problem] : [])])])
const labels = computed(() => props.questions.filter(q => q.status === 'PUBLISHED' && q.validKnowledgeNodeIds?.length)
  .map(q => ({ value:q.id, label:'#' + q.id + ' · ' + typeName(q.questionType) + ' · ' + stemText(q.stem).replace(/\s+/g,' ').slice(0,65) })))
const typeRows = computed(() => autoTypes.map(type => ({ type, item: rule.value.types[type]! })))
function subtotal(type: RuleType) {
  const row = rule.value.types[type]!
  return (row.count || 0) * Math.round((row.score || 0) * 100) / 100
}
</script>

<template>
  <div class="rule-layout">
    <button class="summary-jump" type="button" @click="focusSection(summary)">
      <span>{{ stats.count }} 题 · {{ stats.total }} / {{ rule.totalScore || 0 }} 分</span>
      <span>{{ messages.length ? '查看规则提示' : '查看配置摘要' }} ↓</span>
    </button>
    <section ref="editor" tabindex="-1" class="sc-panel rule-form" :inert="busy">
      <header class="sc-head">
        <h2>组卷规则</h2>
        <el-button type="primary" link @click="emit('reset')">恢复标准配置</el-button>
      </header>
      <div class="scope">
        <label>课程章节
          <el-select v-model="rule.catalogNodeIds" multiple clearable filterable collapse-tags collapse-tags-tooltip placeholder="全部章节">
            <el-option v-for="node in teaching.course?.catalogNodes" :key="node.id" :value="node.id" :label="node.title" />
          </el-select>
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
      <table class="type-settings">
        <thead><tr><th>题型</th><th>可用题量</th><th>抽取数量</th><th>每题分值</th><th>小计</th></tr></thead>
        <tbody>
          <tr v-for="{ type,item } in typeRows" :key="type" class="rule-row" :data-type="type">
            <td>{{ typeName(type) }}</td>
            <td :class="{ warning:(result?.available?.[type] ?? Infinity) < item.count }">{{ result?.available?.[type] ?? '—' }}</td>
            <td><el-input-number v-model="item.count" :min="0" :precision="0" :aria-label="typeName(type)+'数量'" /></td>
            <td><el-input-number v-model="item.score" :controls="false" :min=".01" :precision="2" :aria-label="typeName(type)+'每题分值'" /></td>
            <td>{{ subtotal(type) }} 分</td>
          </tr>
        </tbody>
      </table>
      <div class="ratios">
        <strong>难度比例</strong>
        <label v-for="key in difficulties" :key="key">{{ diffLabels[key] }}
          <el-input-number v-model="rule.difficultyRatios[key]" :min="0" :max="100" :precision="0"
            :aria-label="diffLabels[key]+'题占比'" :controls="false" /> %
        </label>
        <span :class="{ warning:stats.ratio !== 100 }">合计 {{ stats.ratio }}%</span>
      </div>
      <div class="required">
        <strong>必须覆盖</strong>
        <KnowledgeTagInput compact active-only :model-value="rule.requiredNodeIds || []" placeholder="选择知识点（可选）"
          @update:model-value="rule.requiredNodeIds = $event" />
      </div>
      <el-button link type="primary" :aria-expanded="advanced" @click="advanced = !advanced">{{ advanced ? '收起高级条件' : '高级条件 · 排除与锁定' }}</el-button>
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
    </section>
    <aside ref="summary" tabindex="-1" class="sc-panel rule-check" aria-live="polite">
      <button class="summary-jump" type="button" @click="focusSection(editor)">↑ 返回组卷规则</button>
      <h2>配置摘要</h2>
      <div class="totals">
        <div>总题量<strong>{{ stats.count }} <small>题</small></strong></div>
        <div>当前分值 / 目标<strong>{{ stats.total }} <small>/ {{ rule.totalScore || 0 }} 分</small></strong></div>
      </div>
      <strong>难度分配</strong>
      <div class="bar"><i v-for="key in difficulties" :key="key" :style="{width:(rule.difficultyRatios[key] || 0)+'%'}" /></div>
      <div class="allocation">
        <div v-for="key in difficulties" :key="key"><i />{{ diffLabels[key] }}
          <span>{{ rule.difficultyRatios[key] || 0 }}%</span><b>{{ result?.difficultyTargets?.[key] ?? '—' }} 题</b>
        </div>
      </div>
      <div v-if="checking" class="feedback">正在核对题库…</div>
      <div v-else-if="messages.length" class="feedback warn" role="alert">
        <div v-for="msg in messages" :key="msg">{{ msg }}</div>
        <el-button v-if="problem" link @click="emit('retry')">重新检查</el-button>
      </div>
      <el-button class="generate" type="primary" size="large" :loading="busy" :disabled="checking || !!stats.errors.length || !result?.feasible" @click="emit('generate')">
        {{ existing ? '重新组卷' : '生成试卷' }}
      </el-button>
      <el-button v-if="existing" :disabled="busy" class="return" @click="emit('back')">返回当前试卷</el-button>
    </aside>
  </div>
</template>

<style scoped>
.rule-layout { display:grid; grid-template-columns:minmax(0, 1fr) clamp(292px,25vw,365px); gap:16px; align-items:start; }
.rule-form,.rule-check { font-size:14px; }
.scope,.advanced { display:grid; grid-template-columns:1fr 1.2fr .8fr; gap:14px; }
.scope label,.advanced label { display:grid; min-width:0; gap:6px; color:#465f69; font-size:13px; }
label > * { min-width:0; }
.type-settings { width:100%; border-collapse:collapse; margin-block:18px; font-size:14px; }
.type-settings th { background:#f2f7f7; color:#426067; padding:10px 0; font-weight:500; font-size:13px; }
.type-settings td { border-bottom:1px solid #e8eeee; padding:7px 0; text-align:center; }
.type-settings :is(th,td):first-child { text-align:left; padding-left:16px; }
.type-settings :is(th,td):last-child { text-align:right; padding-right:18px; }
.type-settings .el-input-number { width:110px; }
.ratios,.ratios label,.required { display:flex; align-items:center; flex-wrap:wrap; gap:14px; }
.ratios label { gap:6px; }
.ratios span { color:#486467; margin-left:auto; }
.ratios .el-input-number { width:56px; }
.required { margin-block:15px; }
.required .knowledge-picker { flex:1; min-width:0; }
.advanced { margin-block:12px; grid-template-columns:repeat(3,minmax(0,1fr)); }
.rule-check { position:sticky; top:12px; }
.rule-check h2 { margin:0; font-size:17px; }
.totals { display:flex; justify-content:space-between; padding:20px 0; border-block:1px solid #e5eeee; margin:16px 0 20px; color:#55717a; font-size:13px; }
.totals strong { display:block; color:#143536; font-size:27px; margin-top:5px; }
.totals small { font-size:14px; color:#55717a; font-weight:500; }
.bar { display:flex; height:9px; margin:16px 0; overflow:hidden; border-radius:3px; }
.bar i:first-child,.allocation div:first-child i { background:#9acfc3; }
.bar i:nth-child(2),.allocation div:nth-child(2) i { background:#168472; }
.bar i:last-child,.allocation div:last-child i { background:#264951; }
.allocation > div { display:grid; align-items:center; grid-template-columns:8px 1fr 1fr auto; gap:8px; margin:12px 0; }
.allocation i { height:8px; width:8px; border-radius:2px; }
.allocation span { color:#667e80; }
.feedback { margin-block:20px 12px; padding:12px; background:#eef8f4; color:#0a6656; border-radius:5px; line-height:1.65; }
.feedback.warn { background:#fff5eb; color:#963e09; max-height:176px; overflow:auto; }
.warning { color:#ae4116 !important; }
.generate,.return { width:100%; }
.rule-check .return { margin:8px 0 0; }
@media (max-height:840px) {
  .type-settings td { padding:4px 0; }
  .type-settings { margin-block:12px; }
  .type-settings th { padding:7px 0; }
  .required { margin-block:10px; }
  .totals { padding:12px 0; margin-block:12px; }
}
@media (max-width:1150px) { .rule-layout { grid-template-columns:1fr; } }

@media(max-width:760px){
 .rule-layout{grid-template-columns:minmax(0,1fr)}
 .rule-form,.rule-check,.rule-form>*{min-width:0}
 .scope,.advanced{grid-template-columns:minmax(0,1fr);gap:9px}
 .type-settings,.type-settings tbody{display:block}
 .type-settings thead{position:absolute;clip-path:inset(100%);width:1px;height:1px;overflow:hidden}
 .type-settings tr{display:grid;grid-template-columns:1fr 1fr;gap:6px 10px;border-bottom:1px solid #deebe9;padding:10px 0}
 .type-settings tr td{border:0;padding:0!important;text-align:left!important;min-width:0}
 .type-settings td:first-child{font-weight:600;color:#173f3a}
 .type-settings td:nth-child(2)::before{content:"可用 "}
 .type-settings td:nth-child(3)::before{content:"抽取数量";font-size:12px}
 .type-settings td:nth-child(4)::before{content:"每题分值";font-size:12px}
 .type-settings td:last-child::before{content:"小计 "}
 .type-settings .el-input-number{width:100%;display:flex;margin-top:4px}
 .ratios,.required{gap:9px}.required .knowledge-picker{flex-basis:100%}
}
.summary-jump { display:none }
@media (max-width:1150px) {
  .rule-check { position:static }
  .summary-jump { display:flex; justify-content:space-between; gap:6px; flex-wrap:wrap; background:white; color:var(--el-color-primary); padding:10px 12px; border:1px solid #e1ebe9; border-radius:10px }
  .rule-check .summary-jump { margin-bottom:12px }
}
</style>

<template>
  <section class="guide-focus" data-testid="guide-focus">
    <header class="focus-header">
      <div>
        <p class="kicker">下一步建议</p>
        <h2>{{ focus ? focus.kpName : '暂无推荐' }}</h2>
      </div>
      <div v-if="focus" class="focus-tags">
        <el-tag :type="focus.source === 'llm' ? 'success' : focus.source === 'fallback' ? 'warning' : 'info'" effect="dark">
          {{ focus.source==='llm'?'AI 分析':'规则建议' }}
        </el-tag>
      </div>
    </header>

    <template v-if="focus">
      <details class="model-note"><summary>建议来源</summary>{{ modelNote }}</details>
      <p class="reason">{{ focus.reason }}</p>
      <p v-if="focus.hypothesis && focus.source === 'llm'" class="hypothesis">{{ focus.hypothesis }}</p>
      <div v-if="focus.evidenceIds.length" class="evidence-row">
        <span class="row-label">依据</span>
        <el-tag
          v-for="item in evidenceItems"
          :key="item.id"
          size="small"
          effect="plain"
          :title="item.id"
        >
          {{ item.label }}
        </el-tag>
      </div>

      <div class="steps">
        <button
          v-for="(step,index) in focus.steps"
          :key="step.stepId"
          type="button"
          class="step-button"
          :class="{ primary: index === 0 }"
          :data-testid="`step-${step.stepId}`"
          @click="openStep(step)"
        >
          <span class="step-index">{{ index+1 }}</span>
          <span class="step-copy">
            <small>{{ index === 0 ? `开始 · ${stepTypeLabel(step.type)}` : stepTypeLabel(step.type) }}</small>
            <strong>{{ step.title || step.id }}</strong>
          </span>
          <span class="step-arrow">→</span>
        </button>
      </div>

      <div v-if="focus.alternative" class="alternative-row">
        <span class="row-label">备选</span>
        <el-button size="small" plain @click="openAlternative">
          {{ alternativeText }}
        </el-button>
      </div>

      <p v-if="focus.check" class="check-line">{{ focus.check }}</p>

      <footer class="focus-actions">
        <el-button size="small" :loading="refreshing" @click="$emit('refresh', focus.kpId)">刷新建议</el-button>
        <el-button size="small" @click="feedback('helpful')">有用</el-button>
        <el-button size="small" @click="feedback('unhelpful')">无用</el-button>
        <el-button size="small" type="warning" plain @click="feedback('skip')">跳过这个建议</el-button>
        <span v-if="localMessage" class="local-message">{{ localMessage }}</span>
      </footer>
    </template>
    <template v-else>
      <p class="reason">暂时没有新的建议，可以先查看知识图谱。</p>
    </template>
  </section>
</template>

<script setup>
import { computed, ref } from 'vue'
import { describeEvidence, modelStatusText, sourceLabel, stepTypeLabel } from '../model'
import { resolveAlternativeLocation, resolveStepLocation } from '../destinations'

const props = defineProps({
  focus: { type: Object, default: null },
  trend: { type: Array, default: () => [] },
  urgentTasks: { type: Array, default: () => [] },
  context: { type: Object, default: () => ({}) },
  refreshing: { type: Boolean, default: false },
  refreshTimedOut: { type: Boolean, default: false }
})
const emit = defineEmits(['navigate', 'feedback', 'refresh'])

const localMessage = ref('')
const evidenceItems = computed(() => (props.focus?.evidenceIds || []).map(id => ({
  id,
  label: describeEvidence(id, { focus: props.focus, trend: props.trend, urgentTasks: props.urgentTasks })
})))
const modelNote = computed(() => {
  if (!props.focus) return ''
  const base = modelStatusText(props.focus.modelStatus, props.focus.source)
  if (props.refreshTimedOut) return 'AI 暂时没有回复，先看看根据学习记录给出的建议。'
  return base
})
const alternativeText = computed(() => {
  const alt = props.focus?.alternative
  if (!alt) return ''
  const label = stepTypeLabel(alt.type)
  return label
})

const notifyFeedback = async (actionId, event, stepId) => {
  if (!props.focus?.recId) return
  emit('feedback', { recId: props.focus.recId, actionId, event, stepId })
}

const openStep = step => {
  const location = resolveStepLocation(step, { ...props.context, recId: props.focus?.recId })
  if (!location) {
    localMessage.value = '目标资源不可用，已保留当前建议'
    return
  }
  // 点击才记为 open，完成情况由真实学习记录验证
  notifyFeedback(step.stepId, 'open', step.stepId)
  emit('navigate', location, step)
}

const openAlternative = () => {
  const alt = props.focus?.alternative
  if (!alt) return
  const location = resolveAlternativeLocation(alt, { ...props.context, recId: props.focus?.recId })
  if (!location) {
    localMessage.value = '备选行动暂不可用'
    return
  }
  notifyFeedback(alt.actionId || 'alt', 'open', null)
  emit('navigate', location, { ...alt, stepId: alt.actionId || 'alt' })
}

const feedback = event => {
  if (!props.focus) return
  const targetStep = props.focus.steps?.[0]?.stepId || 's0'
  notifyFeedback(targetStep, event, targetStep)
  localMessage.value = ''
}
</script>

<style scoped>
.guide-focus { padding: 18px 20px; border: 1px solid rgba(232, 184, 91, .36); border-radius: 10px; background: linear-gradient(150deg, rgba(83, 45, 25, .92), rgba(15, 14, 17, .94)); box-shadow: 0 18px 40px rgba(0, 0, 0, .3); }
.focus-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.kicker { margin: 0 0 6px; color: #dfa54f; font-size: 11px; font-weight: 800; letter-spacing: .14em; }
h2 { margin: 0; color: #fff5d6; font-family: Georgia, serif; font-size: clamp(22px, 3vw, 30px); }
.focus-tags { display: flex; flex-wrap: wrap; gap: 6px; justify-content: flex-end; }
.model-note { margin: 10px 0 0; color: #cdb58e; font-size: 12px; }
.reason { margin: 12px 0 0; color: #f5e4c0; line-height: 1.75; }
.hypothesis { margin: 8px 0 0; padding: 8px 10px; border-radius: 6px; background: rgba(143, 214, 148, .1); color: #c9e9c9; font-size: 13px; line-height: 1.6; }
.evidence-row, .alternative-row { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; margin-top: 12px; }
.row-label { color: #cdb58e; font-size: 12px; }
.steps { display: grid; gap: 9px; margin-top: 14px; }
.step-button { display: flex; align-items: center; gap: 12px; width: 100%; padding: 11px 12px; border: 1px solid rgba(232, 184, 91, .3); border-radius: 8px; color: #fff5d6; background: rgba(255, 255, 255, .06); cursor: pointer; text-align: left; transition: background .15s ease, border-color .15s ease; }
.step-button:hover { background: rgba(232, 184, 91, .16); border-color: rgba(232, 184, 91, .62); }
.step-button.primary { border-color: rgba(232, 184, 91, .58); background: linear-gradient(120deg, rgba(232, 184, 91, .18), rgba(232, 184, 91, .05)); }
.step-button.primary:hover { background: linear-gradient(120deg, rgba(232, 184, 91, .28), rgba(232, 184, 91, .1)); border-color: rgba(232, 184, 91, .82); }
.step-index { display: grid; place-items: center; width: 28px; height: 28px; flex: none; border-radius: 50%; color: #2b170e; background: #e8b85b; font-weight: 800; }
.step-copy { display: grid; gap: 3px; flex: 1; min-width: 0; }
.step-copy small { color: #dfa54f; font-size: 11px; }
.step-copy strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.step-arrow { color: #e8b85b; }
.check-line { margin: 12px 0 0; color: #d6c19d; font-size: 12px; line-height: 1.6; }
.focus-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; margin-top: 14px; padding-top: 12px; border-top: 1px solid rgba(232, 184, 91, .16); }
.local-message { color: #a7d7a9; font-size: 12px; }
@media (max-width: 760px) { .focus-header { flex-direction: column; } .focus-tags { justify-content: flex-start; } }
</style>

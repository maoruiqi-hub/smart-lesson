<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { ArrowDown } from '@element-plus/icons-vue'
import type { ExamAdvice } from '../../api/grading'
import { pointReason } from './examReview'

const props = defineProps<{
  advice: ExamAdvice
  maxScore: number
  comment?: string
  editable: boolean
  busy: boolean
}>()
const emit = defineEmits<{ adoptScore: []; adoptComment: [] }>()

const detailId = useId()
const expanded = ref<number | 'summary'>()
watch(() => props.advice, () => { expanded.value = undefined })
function toggle(item: number | 'summary') {
  expanded.value = expanded.value === item ? undefined : item
}

const point = computed(() => typeof expanded.value === 'number' ? props.advice.gradingPoints[expanded.value] : undefined)
const reason = computed(() => point.value ? pointReason(point.value) : '')
const suggested = computed(() => props.advice.comment?.trim() !== props.comment?.trim() ? props.advice.comment : '')
const notes = computed(() => {
  const { basis, analysis, missingPoints, improvements, comment } = props.advice
  return [
    { label: '依据', items: [basis] },
    { label: '分析', items: analysis !== comment ? [analysis] : [] },
    { label: '缺失', items: missingPoints },
    { label: '建议', items: improvements },
    { label: '评语', items: !props.editable ? [suggested.value] : [] },
  ].map(row => ({
    label: row.label,
    items: [...new Set(row.items?.map(text => text?.trim()).filter(text => text && text !== '无'))],
  })).filter(row => row.items.length)
})
</script>

<template>
  <section class="ai-grading-reason" aria-label="AI 评分">
    <div class="advice-title">
      <strong>AI 建议分</strong>
      <span class="total"><b>{{ advice.score }}</b> / {{ maxScore }} 分</span>
      <div class="advice-actions">
        <el-button v-if="notes.length" link class="summary-toggle"
          :aria-expanded="expanded === 'summary'" :aria-controls="expanded === 'summary' ? detailId : undefined"
          @click="toggle('summary')">
          {{ expanded === 'summary' ? '收起说明' : '评分说明' }}<el-icon class="el-icon--right"><ArrowDown /></el-icon>
        </el-button>
        <el-button v-if="editable" link type="primary" :disabled="busy" @click="emit('adoptScore')">采用建议分</el-button>
      </div>
    </div>

    <div v-if="advice.gradingPoints?.length" class="point-buttons" role="group" aria-label="分项得分">
      <el-button v-for="(item, index) in advice.gradingPoints" :key="index" class="grading-point" size="small"
        :aria-expanded="expanded === index" :aria-controls="expanded === index ? detailId : undefined"
        @click="toggle(index)">
        <span class="point-name">{{ item.name }}</span>
        <b :class="{ partial: item.score < item.maxScore }">{{ item.score }}/{{ item.maxScore }}</b>
        <el-icon><ArrowDown /></el-icon>
      </el-button>
    </div>

    <div v-if="point" :id="detailId" class="point-detail" role="region" :aria-label="point.name">
      <p v-if="reason">{{ reason }}</p>
      <p v-if="point.evidence">作答依据　<q>{{ point.evidence }}</q></p>
      <p v-if="!reason && !point.evidence">暂无评分说明</p>
    </div>
    <dl v-else-if="expanded === 'summary' && notes.length" :id="detailId" class="advice-notes">
      <template v-for="row in notes" :key="row.label">
        <dt>{{ row.label }}</dt>
        <dd><p v-for="item in row.items" :key="item">{{ item }}</p></dd>
      </template>
    </dl>

    <div v-if="advice.reviewFlags?.length" class="review-flags">
      <strong>需复核</strong>
      <div><p v-for="(flag, index) in advice.reviewFlags" :key="index">{{ flag }}</p></div>
    </div>
    <div v-if="editable && suggested" class="suggested-comment">
      <strong>建议评语</strong>
      <p>{{ suggested }}</p>
      <el-button link type="primary" :disabled="busy" @click="emit('adoptComment')">仅采用评语</el-button>
    </div>
  </section>
</template>

<style scoped>
.ai-grading-reason {
  display:grid;
  grid-template-columns:minmax(0, 1fr);
  gap:10px;
  border-top:1px solid #e1e9e9;
  padding-top:14px;
  color:#263d45;
  font-variant-numeric:tabular-nums;
}
.advice-title, .advice-actions, .point-buttons, .suggested-comment { display:flex; align-items:center; flex-wrap:wrap; gap:8px; }
.advice-title { line-height:24px; }
.total { white-space:nowrap; color:#52686d; font-size:14px; }
.total b { font-size:19px; color:#09695d; }
.advice-actions { gap:14px; margin-left:auto; }
.ai-grading-reason .el-button { margin:0; }
.summary-toggle { --el-button-text-color:#50666e; }
.el-button[aria-expanded="true"] .el-icon { transform:rotate(180deg); }
.point-buttons .grading-point {
  max-width:100%;
  height:auto;
  padding:6px 10px;
  font-size:14px;
  color:#30474f;
  border-color:#d7e2e2;
  border-radius:5px;
}
.grading-point :deep(> span) { min-width:0; gap:8px; }
.point-name { min-width:0; white-space:normal; text-align:left; line-height:1.35; }
.grading-point b { flex:none; color:#146b60; }
.grading-point .el-icon { color:#66807e; flex:none; }
.grading-point:hover, .grading-point[aria-expanded="true"] { background:#f3f9f8; border-color:#79ada5; }
.grading-point b.partial, .review-flags { color:#a44d10; }
p, dl, dd { margin:0; }
p { white-space:pre-wrap; }
.point-detail, .advice-notes { color:#405762; }
.point-detail q { quotes:'“' '”'; color:#105e55; }
.advice-notes, .review-flags { display:grid; grid-template-columns:auto minmax(0,1fr); gap:4px 14px; }
dt { color:#65767d; }
.suggested-comment { align-items:baseline; gap:4px 12px; }
.suggested-comment p { flex:1; min-width:min(12em,100%); }
.suggested-comment .el-button { margin-left:auto; }
</style>

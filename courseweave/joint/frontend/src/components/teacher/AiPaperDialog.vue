<script setup lang="ts">
import { computed, inject, reactive, ref } from 'vue'
import { sceneStatus } from '../../stores/portable'
import { generateAiPaper } from '../../api/papers'
import { authState } from '../../stores/authStorage'
import KnowledgeTagInput from './KnowledgeTagInput.vue'

const emit = defineEmits<{ close: []; done: [] }>()
const showTeacherToast = inject<(message: string) => void>('showTeacherToast')
const aiPaperGenerating = ref(false)
const shortQuiz={singleCount:2,multipleCount:0,fillCount:0,shortCount:0,
  totalScore:10,durationMinutes:15,easyRatio:0,mediumRatio:100,hardRatio:0}
const aiPaperForm = reactive({
  title: 'Python 课程测验',
  ...shortQuiz,
  includePublic:true,
  knowledgeNodeIds: [] as number[],
})

const aiPaperQuestionTotal = computed(() => aiPaperForm.singleCount + aiPaperForm.multipleCount + aiPaperForm.fillCount + aiPaperForm.shortCount)
const aiPaperDifficultyTotal = computed(() => aiPaperForm.easyRatio + aiPaperForm.mediumRatio + aiPaperForm.hardRatio)

function useShortQuiz(){
  Object.assign(aiPaperForm,shortQuiz)
}
const unavailable = computed(() => sceneStatus.value && !sceneStatus.value.PAPER)
const submitAiPaper = async () => {
  if (unavailable.value) return
  const createdBy = authState.user?.id
  if (!createdBy || aiPaperGenerating.value) return
  if (!Number.isInteger(aiPaperQuestionTotal.value) || aiPaperQuestionTotal.value <= 0 || aiPaperQuestionTotal.value > 100) {
    showTeacherToast?.('请设置 1 到 100 道题')
    return
  }
  if (aiPaperDifficultyTotal.value !== 100) {
    showTeacherToast?.('难度比例合计需要等于 100%')
    return
  }

  aiPaperGenerating.value = true
  try {
    await generateAiPaper({
      paperTitle: aiPaperForm.title.trim() || 'Python 课程测验',
      totalScore: Number(aiPaperForm.totalScore) || 100,
      durationMinutes: Number(aiPaperForm.durationMinutes) || 60,
      questionTypeCounts: {
        single: Number(aiPaperForm.singleCount) || 0,
        multiple: Number(aiPaperForm.multipleCount) || 0,
        fill: Number(aiPaperForm.fillCount) || 0,
        short: Number(aiPaperForm.shortCount) || 0,
      },
      difficultyRatios: {
        easy: Number(aiPaperForm.easyRatio) / 100,
        medium: Number(aiPaperForm.mediumRatio) / 100,
        hard: Number(aiPaperForm.hardRatio) / 100,
      },
      knowledgeNodeIds: [...aiPaperForm.knowledgeNodeIds],
      includePublic:aiPaperForm.includePublic,
      createdBy,
    })
    emit('done')
    showTeacherToast?.('已生成试卷，请核对后发布')

} catch (error: unknown) {
    const backendMessage =
      (error as { response?: { data?: { message?: string } } })?.response?.data?.message ||
      (error as { message?: string })?.message ||
      '生成失败，请检查题库数量或使用规则组卷'
    showTeacherToast?.(backendMessage)
  } finally {
    aiPaperGenerating.value = false
  }
}

</script>

<template>
    <el-dialog append-to-body :model-value="true" title="AI 组卷" :show-close="!aiPaperGenerating" :close-on-click-modal="false" :close-on-press-escape="!aiPaperGenerating" @close="emit('close')" style="margin-block:auto" align-center width="min(920px,96vw)" class="editor-dialog exam-dialog ai-paper-dialog">
      <el-form class="ai-paper-form" label-position="top" :disabled="aiPaperGenerating">
        <el-alert v-if="unavailable" title="AI 组卷暂不可用，可返回题库使用自动组卷或手动选题。" type="info" :closable="false" />
        <div class="starter"><span>从个人题库选题，生成后可核对修改。</span>
          <el-button type="primary" plain size="small" @click="useShortQuiz">使用小测预设 · 2 道中等单选</el-button></div>
        <el-checkbox v-model="aiPaperForm.includePublic">同时使用本课程公共题库（只读）</el-checkbox>
        <div class="ai-paper-grid">
          <el-form-item label="试卷名称">
            <el-input v-model="aiPaperForm.title" maxlength="120" placeholder="Python 基础测验" />
          </el-form-item>
          <el-form-item label="题目总数">
            <output class="total">{{ aiPaperQuestionTotal }} 道</output>
          </el-form-item>
          <el-form-item label="时长（分钟）">
            <el-input-number v-model="aiPaperForm.durationMinutes" :min="10" :max="240" />
          </el-form-item>
          <el-form-item label="总分">
            <el-input-number v-model="aiPaperForm.totalScore" :min="10" :max="200" />
          </el-form-item>
        </div>

        <section class="ai-paper-section">
          <div class="ai-section-title">
            <strong>题目类型</strong>
            <span>按题数均分总分</span>
          </div>
          <div class="ai-type-grid">
            <label><span>单选题</span><el-input-number v-model="aiPaperForm.singleCount" :min="0" :max="50" /></label>
            <label><span>多选题</span><el-input-number v-model="aiPaperForm.multipleCount" :min="0" :max="50" /></label>
            <label><span>填空题</span><el-input-number v-model="aiPaperForm.fillCount" :min="0" :max="50" /></label>
            <label><span>简答题</span><el-input-number v-model="aiPaperForm.shortCount" :min="0" :max="50" /></label>
          </div>
        </section>

        <section class="ai-paper-section">
          <div class="ai-section-title">
            <strong>难度比例</strong>
            <span :class="{ 'is-warning': aiPaperDifficultyTotal !== 100 }">合计 {{ aiPaperDifficultyTotal }}%{{ aiPaperDifficultyTotal === 100 ? '' : '，请调整至 100%' }}</span>
          </div>
          <div class="ai-type-grid difficulty-ratio-grid">
            <label><span>简单（%）</span><el-input-number v-model="aiPaperForm.easyRatio" :min="0" :max="100" /></label>
            <label><span>中等（%）</span><el-input-number v-model="aiPaperForm.mediumRatio" :min="0" :max="100" /></label>
            <label><span>困难（%）</span><el-input-number v-model="aiPaperForm.hardRatio" :min="0" :max="100" /></label>
          </div>
        </section>

        <section class="ai-paper-section">
          <div class="ai-section-title">
            <strong>知识点</strong>
            <span>留空则不限知识点</span>
          </div>
          <KnowledgeTagInput v-model="aiPaperForm.knowledgeNodeIds" placeholder="请选择知识点范围" />
        </section>
      </el-form>
      <template #footer>
        <el-button :disabled="aiPaperGenerating" @click="emit('close')">取消</el-button>
        <el-button type="primary" :loading="aiPaperGenerating" :disabled="unavailable || aiPaperQuestionTotal <= 0 || aiPaperDifficultyTotal !== 100" @click="submitAiPaper">生成试卷</el-button>
      </template>
    </el-dialog>
</template>
<style scoped>
.ai-paper-form { display:grid; gap:var(--editor-gap); grid-template-columns:minmax(0,1fr) }
.ai-paper-grid, .ai-type-grid { display:grid; gap:16px; grid-template-columns:repeat(4,minmax(0,1fr)); }
.ai-paper-grid :deep(.el-input-number), .ai-type-grid :deep(.el-input-number) { width:100%; }
.ai-paper-section { padding-top:var(--editor-gap); border-top:1px solid #e0e9e7; }
.ai-section-title { display:flex; gap:16px; margin:0 0 12px; }
.ai-type-grid label { display:grid; gap:6px; align-items:center; min-width:0 }
.total { width:100%; line-height:36px; padding-inline:12px; border-radius:7px; background:#f4f7f8; font-variant-numeric:tabular-nums }
.ai-section-title span:not(.is-warning) { font-size:13px; color:#637083 }
.difficulty-ratio-grid { grid-template-columns:repeat(3,minmax(0,1fr)) }
.is-warning { color:#a04a0c; }
.starter{display:flex;flex-wrap:wrap;gap:10px;align-items:center;justify-content:space-between;color:#46645e;background:#edf7f5;padding:10px 12px;border-radius:8px;font-size:13px;line-height:1.6}
@media(max-width:800px){.ai-paper-grid,.ai-type-grid{grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}.ai-type-grid label{display:grid;gap:4px}.ai-section-title{flex-wrap:wrap;gap:6px}}
</style>

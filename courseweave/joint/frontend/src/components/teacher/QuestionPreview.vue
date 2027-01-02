<script setup lang="ts">
import QuestionContent from './QuestionContent.vue'
import type { QuestionSource } from './questionData'

defineProps<{ question: QuestionSource & { stem: string }; ordinal: number; appendToBody?: boolean }>()
const emit = defineEmits<{ close: [] }>()
</script>

<template>
  <el-dialog :append-to-body="appendToBody" :model-value="true" title="题目预览" width="760px" align-center style="margin-block:auto" @close="emit('close')">
    <template #header><span>题目详情</span></template>
    <QuestionContent class="preview-body" :question="question" :ordinal="ordinal" show-analysis>
      <template v-if="$slots.knowledge" #knowledge><slot name="knowledge"/></template>
    </QuestionContent>
    <template v-if="$slots.footer" #footer><slot name="footer"/></template>
  </el-dialog>
</template>

<style scoped>
.preview-body { padding:8px 24px 16px 12px; }
</style>

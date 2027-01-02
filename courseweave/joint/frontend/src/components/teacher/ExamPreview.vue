<script setup lang="ts">
import { ref } from 'vue'
import PaperPreviewContent from './PaperPreviewContent.vue'
import type { PaperRow } from './paperEditor'

defineProps<{
  rows: PaperRow[]
  title: string
  minutes: number
  instructions?: string
  paperId?: number
  publishable?: boolean
}>()
const emit = defineEmits<{ close: []; publish: [] }>()
const answers = ref(false)
</script>

<template>
  <el-dialog :model-value="true" title="试卷预览" width="1080px" style="margin-block:auto" align-center @close="emit('close')">
    <PaperPreviewContent :rows="rows" :title="title" :minutes="minutes" :instructions="instructions"
      :paper-id="paperId" :answers="answers" />
    <template #footer>
      <div class="sc-head">
        <el-switch v-model="answers" active-text="教师视图" inactive-text="学生预览" aria-label="显示教师视图" />
        <div class="sc-tools">
          <el-button @click="emit('close')">关闭预览</el-button>
          <el-button v-if="publishable" type="primary" @click="emit('publish')">发布考试</el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ArrowLeft } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'

defineProps<{
  active: 'manual' | 'auto'
}>()

const router = useRouter()

const goToPaperList = () => router.push({ path: '/teacher/exams', query: { tab: 'papers' } })
const goToManualCompose = () => router.push('/teacher/exams/compose')
const goToAutoCompose = () => router.push('/teacher/exams/compose/auto')
</script>

<template>
  <nav class="sc-tools" aria-label="试卷组卷页面导航">
    <el-button :icon="ArrowLeft" @click="goToPaperList">返回题库组卷</el-button>
    <el-radio-group :model-value="active" aria-label="组卷方式" @change="$event==='manual'?goToManualCompose():goToAutoCompose()">
      <el-radio-button value="manual">手动组卷</el-radio-button>
      <el-radio-button value="auto">自动组卷</el-radio-button>
    </el-radio-group>
  </nav>
</template>

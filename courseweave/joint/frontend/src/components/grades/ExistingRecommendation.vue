<script setup lang="ts">
import { taskTitle } from '../../utils/taskTitle'
import { computed } from 'vue'
import { MagicStick } from '@element-plus/icons-vue'
import { generateStudentLearningRecommendation, savedLearningRecommendation, type LearningRecommendation } from '../../api/teacherGrades'

const props=defineProps<{classId:number;studentId:number}>()
import { useRecommendation } from './useRecommendation'
const normalizeLearningRecommendation = (value: Partial<LearningRecommendation> | null | undefined): LearningRecommendation => ({
  summary: String(value?.summary || '暂未生成学习概述'),
  priority: String(value?.priority || ''),
  weakPoints: Array.isArray(value?.weakPoints) ? value.weakPoints.map(String) : [],
  resources: Array.isArray(value?.resources) ? value.resources.map((item) => ({
    resourceId: item.resourceId,
    title: String(item.title || '推荐资源'),
    type: item.type ? String(item.type) : undefined,
    reason: String(item.reason || ''),
  })) : [],
  tasks: Array.isArray(value?.tasks) ? value.tasks.map((item) => ({
    taskId: item.taskId,
    title: String(item.title || '建议任务'),
    reason: String(item.reason || ''),
  })) : [],
  actions: Array.isArray(value?.actions) ? value.actions.map(String) : [],
})

const { result: selectedStudentRecommendation, busy, error, generate: generateLearningRecommendation } =
  useRecommendation(computed(() => ({ classId: props.classId, studentId: props.studentId })),
    savedLearningRecommendation, generateStudentLearningRecommendation, normalizeLearningRecommendation)
</script>

<template>
<section class="detail-panel ai-panel learning-recommendation-panel">
  <div class="section-head ai-recommendation-head">
    <h2>AI 学习建议</h2>
    <el-button
      type="primary"
      plain
      :icon="MagicStick"
      :loading="busy"
      @click="generateLearningRecommendation"
    >
      {{ selectedStudentRecommendation ? '重新生成' : '生成推荐' }}
    </el-button>
  </div>
  <p v-if="error" role="status">{{ error }}</p>
  <template v-if="selectedStudentRecommendation">
    <article class="recommendation-summary">
      <strong>{{ selectedStudentRecommendation.summary }}</strong>
      <p v-if="selectedStudentRecommendation.priority">{{ selectedStudentRecommendation.priority }}</p>
    </article>
    <div v-if="selectedStudentRecommendation.weakPoints.length" class="recommendation-tags">
      <span v-for="item in selectedStudentRecommendation.weakPoints" :key="item">{{ item }}</span>
    </div>
    <div class="recommendation-grid">
      <section v-if="selectedStudentRecommendation.resources.length">
        <h3>推荐资源</h3>
        <article v-for="resource in selectedStudentRecommendation.resources" :key="`${resource.resourceId || resource.title}`">
          <strong>{{ resource.title }}</strong>
          <em v-if="resource.type">{{ resource.type }}</em>
          <p v-if="resource.reason">{{ resource.reason }}</p>
        </article>
      </section>
      <section v-if="selectedStudentRecommendation.tasks.length">
        <h3>建议任务</h3>
        <article v-for="task in selectedStudentRecommendation.tasks" :key="`${task.taskId || task.title}`">
          <strong>{{ taskTitle(task.title) }}</strong>
          <p v-if="task.reason">{{ task.reason }}</p>
        </article>
      </section>
    </div>
    <ol v-if="selectedStudentRecommendation.actions.length" class="recommendation-actions">
      <li v-for="action in selectedStudentRecommendation.actions" :key="action">{{ action }}</li>
    </ol>
  </template>
</section>
</template>
<style scoped>
.ai-panel{line-height:1.7;padding:12px 0;font-size:14px;color:#405963}
.ai-panel h2,.ai-panel h3{margin:0;font-size:16px;color:#203b3b}
.section-head,.recommendation-grid,.recommendation-tags{display:flex;gap:14px;flex-wrap:wrap}
.section-head{align-items:center;justify-content:space-between}
.recommendation-grid section{flex:1;min-width:240px}
.recommendation-tags{margin:14px 0}
</style>

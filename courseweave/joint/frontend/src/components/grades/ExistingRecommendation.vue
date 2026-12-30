<script setup lang="ts">
import { computed } from 'vue'
import { MagicStick } from '@element-plus/icons-vue'
import { generateStudentLearningRecommendation, savedLearningRecommendation, type LearningRecommendation } from '../../api/teacherGrades'

const props=defineProps<{classId:number;studentId:number}>()
import { useRecommendation } from './useRecommendation'
const normalizeLearningRecommendation = (value: Partial<LearningRecommendation> | null | undefined): LearningRecommendation => ({
  summary: String(value?.summary || '暂未生成学习概述'),
  priority: String(value?.priority || '建议结合成绩构成、低分任务和薄弱知识点安排复习。'),
  weakPoints: Array.isArray(value?.weakPoints) ? value.weakPoints.map(String) : [],
  resources: Array.isArray(value?.resources) ? value.resources.map((item) => ({
    resourceId: item.resourceId,
    title: String(item.title || '推荐资源'),
    type: item.type ? String(item.type) : undefined,
    reason: String(item.reason || '与当前薄弱点相关'),
  })) : [],
  tasks: Array.isArray(value?.tasks) ? value.tasks.map((item) => ({
    taskId: item.taskId,
    title: String(item.title || '建议任务'),
    reason: String(item.reason || '建议复习或订正'),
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
    <div>
      <h2>AI 学习建议</h2>
      <span>请对照任务记录和知识点表现核实建议。生成后仅供教师查看。</span>
    </div>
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
      <p>{{ selectedStudentRecommendation.priority }}</p>
    </article>
    <div v-if="selectedStudentRecommendation.weakPoints.length" class="recommendation-tags">
      <span v-for="item in selectedStudentRecommendation.weakPoints" :key="item">{{ item }}</span>
    </div>
    <div class="recommendation-grid">
      <section>
        <h3>推荐资源</h3>
        <article v-for="resource in selectedStudentRecommendation.resources" :key="`${resource.resourceId || resource.title}`">
          <strong>{{ resource.title }}</strong>
          <em>{{ resource.type || 'RESOURCE' }}</em>
          <p>{{ resource.reason }}</p>
        </article>
        <p v-if="!selectedStudentRecommendation.resources.length" class="empty-note">暂无匹配资源推荐</p>
      </section>
      <section>
        <h3>建议任务</h3>
        <article v-for="task in selectedStudentRecommendation.tasks" :key="`${task.taskId || task.title}`">
          <strong>{{ task.title }}</strong>
          <p>{{ task.reason }}</p>
        </article>
        <p v-if="!selectedStudentRecommendation.tasks.length" class="empty-note">暂无任务订正建议</p>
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
.recommendation-grid section{flex:1;min-width:min(240px,100%);padding:12px;border:1px solid #dbe9e6;border-radius:10px}
.recommendation-tags{margin:14px 0}
.recommendation-summary{margin:16px 0;padding:14px 16px;background:#eef8f5;border-radius:12px}
.recommendation-summary p,.recommendation-grid p{margin:5px 0 0}
.recommendation-actions{padding-left:22px;margin:14px 0}
.recommendation-grid article{margin-top:8px}
.empty-note{color:#60717a}
</style>

<script setup lang="ts">
import { CircleCheckFilled, StarFilled, Timer, TrendCharts } from '@element-plus/icons-vue'
import {clock} from '../../api/videoStudy'
import MyVideos from '../../components/video/MyVideos.vue'
import { studentScope } from '../../stores/studentClass'
import { onMounted, ref } from 'vue'
import { getStudentReport } from '../../api/student'
import type { StudentReport } from '../../api/student'

const loading = ref(true)
const report = ref<StudentReport | null>(null)

async function fetchReport() {
  loading.value = true
  try {
    const res = await getStudentReport(studentScope.classId)
    report.value = res.data
  } catch {
    // handled by interceptor
  } finally {
    loading.value = false
  }
}

function formatDate(dateStr: string): string {
  if (!dateStr) return ''
  return dateStr.replace('T', ' ').substring(0, 16)
}

onMounted(fetchReport)

</script>

<template>
  <section class="report-page">
    <header class="report-header">
      <h1>个人学习报告</h1>
      <time v-if="report?.generatedAt" :datetime="report.generatedAt">
        更新于 {{ formatDate(report.generatedAt) }}
      </time>
    </header>

    <el-skeleton v-if="loading" :rows="3" animated />
    <dl v-else-if="report" class="overview" aria-label="学习概览">
      <div>
        <dt><el-icon class="success" aria-hidden="true"><CircleCheckFilled /></el-icon>任务完成率</dt>
        <dd v-if="report.totalTasks">
          {{ report.completionRate }}%
          <span>{{ report.completedTasks }} / {{ report.totalTasks }} 项</span>
        </dd>
        <dd v-else class="muted">暂无任务</dd>
      </div>
      <div>
        <dt><el-icon class="warning" aria-hidden="true"><StarFilled /></el-icon>阶段成绩</dt>
        <dd v-if="report.gradedCount && report.averageScore != null">{{ report.averageScore }}</dd>
        <dd v-else class="muted">暂无成绩</dd>
      </div>
      <div>
        <dt><el-icon class="primary" aria-hidden="true"><Timer /></el-icon>视频学习时长</dt>
        <dd>{{ report.studySeconds != null ? clock(report.studySeconds) : report.studyHours + ' 小时' }}</dd>
      </div>
      <div>
        <dt><el-icon class="primary" aria-hidden="true"><TrendCharts /></el-icon>已发布成绩</dt>
        <dd>{{ report.gradedCount }} <span>项</span></dd>
      </div>
    </dl>
    <el-empty v-else description="未能加载学习报告">
      <el-button @click="fetchReport">重试</el-button>
    </el-empty>
    <MyVideos v-if="studentScope.classId" :class-id="studentScope.classId"/>
  </section>
</template>

<style scoped>
.report-page {
  width: 100%;
  max-width: 1400px;
  margin: 0 auto;
  color: #1d2129;
}
.report-header, .overview > div, .report-page :deep(.my-videos) {
  background: white;
  border: 1px solid #edf0f6;
  border-radius: 18px;
  box-shadow: var(--card-shadow);
}
.report-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 18px;
  padding: 20px 26px;
}
h1 { margin: 0; font-size: 22px; font-weight: 700; }
time, dt, dd span { font-size: 14px; font-weight: 400; color: #5d6a7e; }
.overview {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin: 0 0 18px;
}
.overview > div {
  position: relative;
  display: grid;
  align-content: center;
  padding: 18px 12px 18px 78px;
}
dt .el-icon {
  display: grid;
  position: absolute;
  place-items: center;
  left: 18px;
  top: calc(50% - 22px);
  width: 44px;
  height: 44px;
  border-radius: 12px;
  font-size: 22px;
}
.primary { color: var(--primary-color); background: #f0f4ff; }
.success { color: #00a877; background: #e6fff7; }
.warning { color: #e67700; background: #fff7e8; }
dd { display: flex; flex-wrap: wrap; align-items: baseline; gap: 2px 9px; font-size: 24px; font-weight: 700; margin: 5px 0 0; }
dd.muted { font-size: 16px; line-height: 32px; color: #5d6a7e; }
.report-page :deep(.my-videos .next) { background: #f0f4ff; color: #29499a; }
.report-page :deep(.my-videos a) { color: #2955d9; }
@media (max-width: 1190px) {
  .overview { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 620px) {
  .overview { grid-template-columns: 1fr; gap: 10px; }
  .report-header { padding-inline: 18px; }
}
</style>

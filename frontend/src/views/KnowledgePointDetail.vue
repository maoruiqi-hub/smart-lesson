<template>
  <StudyMap v-if="isLearner" :key="$route.fullPath" detail/>
  <template v-else>
  <div v-loading="loading" class="knowledge-point-page">
    <el-button @click="$router.back()" style="margin-bottom:12px">← 返回图谱</el-button>
    <el-result v-if="pageState === 'not_found'" icon="warning" title="知识点不存在" :sub-title="pageError || '请检查知识点编号是否正确。'">
      <template #extra><el-button type="primary" @click="$router.back()">返回知识图谱</el-button></template>
    </el-result>
    <el-result v-else-if="pageState === 'forbidden'" icon="warning" title="无权访问该知识点" :sub-title="pageError || '当前账号无权查看该知识点。'">
      <template #extra><el-button type="primary" @click="$router.back()">返回知识图谱</el-button></template>
    </el-result>
    <el-result v-else-if="pageState === 'error'" icon="error" title="知识点加载失败" :sub-title="pageError || '请稍后重试。'">
      <template #extra><el-button type="primary" @click="loadPoint">重新加载</el-button></template>
    </el-result>
    <el-card v-else-if="pageState === 'ready'" class="point-card">
      <template #header><b>{{ point.name }}</b></template>
      <el-descriptions :column="1" border>
        <el-descriptions-item label="章节">{{ point.chapter || '-' }}</el-descriptions-item>
        <el-descriptions-item label="说明">{{ point.description || '暂无说明' }}</el-descriptions-item>
        <el-descriptions-item label="前置知识"><el-tag v-for="item in prerequisites" :key="item.knowledgePointId" type="info" style="margin-right:6px" @click="$router.push('/knowledge-point/' + item.knowledgePointId)">{{ item.name }}</el-tag><span v-if="!prerequisites.length">无</span></el-descriptions-item>
        <el-descriptions-item label="关联知识"><el-tag v-for="item in relatedPoints" :key="item.knowledgePointId" type="success" style="margin-right:6px" @click="$router.push('/knowledge-point/' + item.knowledgePointId)">{{ item.name }}</el-tag><span v-if="!relatedPoints.length">无</span></el-descriptions-item>
        <el-descriptions-item label="相关资源"><el-link v-for="item in resources" :key="item.resourceId" style="margin-right:8px" type="primary" @click="$router.push('/course-resource/' + item.resourceId + '/preview')">{{ item.title }}</el-link><span v-if="!resources.length">暂无关联资源</span></el-descriptions-item>
        <el-descriptions-item label="关联任务与练习">暂无关联任务与练习（等待模块2、模块3接入知识点关联）</el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
  </template>
</template>
<script setup>
import StudyMap from '../student/study/StudyMap.vue'
import {getCurrentUser as studyUser} from '../utils/authContext'
const isLearner=studyUser().role==='student'

import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getCourseResources, getKnowledgeGraph, getKnowledgePointDetail, getKnowledgePointPrerequisites } from '../api'
const route = useRoute(); const point = ref(null); const prerequisites = ref([]); const relatedPoints = ref([]); const resources = ref([]); const loading = ref(true); const pageState = ref('loading'); const pageError = ref('')
const classifyError = message => /未分配|无权限|禁止|权限/.test(message || '') ? 'forbidden' : 'not_found'
const loadPoint = async () => { loading.value = true; pageState.value = 'loading'; pageError.value = ''; point.value = null; try { const detail = await getKnowledgePointDetail(route.params.knowledgePointId); if (detail.data.code !== 200 || !detail.data.data) { pageError.value = detail.data.msg || '知识点不存在'; pageState.value = classifyError(pageError.value); return } point.value = detail.data.data; pageState.value = 'ready'; const [pre, graph, resource] = await Promise.all([getKnowledgePointPrerequisites(route.params.knowledgePointId), getKnowledgeGraph(point.value.courseCode), getCourseResources(point.value.courseCode, { knowledgePointId: point.value.knowledgePointId })]); if (pre.data.code === 200) prerequisites.value = pre.data.data || []; if (resource.data.code === 200) resources.value = resource.data.data || []; if (graph.data.code === 200) { const byId = Object.fromEntries((graph.data.data.nodes || []).map(item => [item.knowledgePointId, item])); relatedPoints.value = (graph.data.data.edges || []).filter(edge => edge.relationType === 'related' && (edge.fromKnowledgePointId === point.value.knowledgePointId || edge.toKnowledgePointId === point.value.knowledgePointId)).map(edge => byId[edge.fromKnowledgePointId === point.value.knowledgePointId ? edge.toKnowledgePointId : edge.fromKnowledgePointId]).filter(Boolean) } } catch (error) { pageError.value = error?.response?.data?.msg || '知识点加载失败，请稍后重试。'; pageState.value = error?.response?.status === 403 ? 'forbidden' : 'error' } finally { loading.value = false } }
onMounted(()=>{ if(!isLearner) return loadPoint() })
</script>

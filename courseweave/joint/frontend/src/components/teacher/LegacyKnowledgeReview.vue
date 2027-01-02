<script setup lang="ts">
import KnowledgeTags from '../KnowledgeTags.vue'
import { computed, ref } from 'vue'
import { teaching } from '../../stores/teaching'
import type { KnowledgeNodeRecord } from '../../api/knowledge'
import { chapterTitle } from '../../stores/knowledgeHub'

const props = defineProps<{nodes: KnowledgeNodeRecord[]}>()
const visible = ref(false)
const archive = {
  nodes: localStorage.getItem('smart-course-knowledge-nodes-v1'),
  associations: localStorage.getItem('smart-course-knowledge-associations-v1'),
}
function parse(raw: string | null): Record<string, unknown>[] {
  try {
    const items = JSON.parse(raw || '[]')
    if (Array.isArray(items)) return items.filter(item => item && typeof item === 'object')
  } catch { /* Invalid JSON remains available for export. */ }
  return []
}
const rows = computed(() => parse(archive.nodes).map(item => {
  const found = props.nodes.filter(node => item.courseName === teaching.course?.courseName && item.code
    && node.nodeCode === item.code && node.nodeName === item.name && chapterTitle(node.catalogNodeId) === item.chapter)
  return { name: item.name, code: item.code, chapter: item.chapter, course: item.courseName,
    target: found.length === 1 ? '候选 #' + found[0].id : '待核对' }
}))
function download() {
  const url = URL.createObjectURL(new Blob([JSON.stringify({ version: 1, archive, review: rows.value }, null, 2)],
    { type: 'application/json' }))
  const link = document.createElement('a')
  link.href = url
  link.download = '知识点历史缓存-v1.json'
  link.click()
  URL.revokeObjectURL(url)
}
</script>

<template>
  <template v-if="archive.nodes !== null || archive.associations !== null">
    <el-button @click="visible = true">复核旧缓存</el-button>
    <el-dialog class="editor-dialog" v-model="visible" title="本机旧版知识点缓存 · v1" width="min(820px, 94vw)" append-to-body>
      <p>旧缓存没有账号标识。只有课程、章节、编码和名称均一致时才列出候选，所有关联都需人工核对。</p>
      <el-table class="teacher-table" :data="rows" max-height="330" empty-text="未识别到节点，可导出原始记录">
        <el-table-column prop="course" label="旧课程" show-overflow-tooltip />
        <el-table-column prop="chapter" label="旧章节" show-overflow-tooltip />
        <el-table-column prop="code" label="旧编码" show-overflow-tooltip />
        <el-table-column label="旧名称"><template #default="{row}"><KnowledgeTags :items="[row.name]"/></template></el-table-column>
        <el-table-column label="正式节点"><template #default="{row}"><KnowledgeTags :items="[row.target]"/></template></el-table-column>
      </el-table>
      <p>已读取 {{ parse(archive.associations).length }} 条旧关联。请在对应页面核对业务内容，再按正式编码选择知识点。原始缓存保持不变。</p>
      <template #footer>
        <el-button @click="visible = false">关闭</el-button>
        <el-button type="primary" @click="download">导出原始记录与核对清单</el-button>
      </template>
    </el-dialog>
  </template>
</template>

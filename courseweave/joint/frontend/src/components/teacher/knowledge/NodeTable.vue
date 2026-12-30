<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { chapterTitle, useCourseKnowledge } from '../../../stores/knowledgeHub'
import { teaching } from '../../../stores/teaching'
import type { KnowledgeNodeRecord as Node } from '../../../api/knowledge'
import { statusNames } from './graph'

const props = defineProps<{ rows: Node[]; busy: boolean; selected?: number }>()
const page = defineModel<number>('page', { required: true })
const emit = defineEmits<{ edit: [node: Node]; select: [node: Node]; disable: [nodes: Node[]] }>()
const { counts, edges } = useCourseKnowledge()
const perPage = 15
const batch = ref<Node[]>([])
const shown = computed(() => props.rows.slice((page.value - 1) * perPage, page.value * perPage))
watch(() => props.rows.length, size => { page.value = Math.min(page.value, Math.max(1, Math.ceil(size / perPage))) }, { immediate: true })
const prerequisites = computed(() => {
  const incoming = new Map<number, number>()
  for (const edge of edges.value) {
    if (edge.relationType === 'PREREQUISITE') incoming.set(edge.targetNodeId, (incoming.get(edge.targetNodeId) ?? 0) + 1)
  }
  return incoming
})
</script>

<template>
  <div class="node-table">
    <el-table :data="shown" :current-row-key="selected" highlight-current-row row-key="id" height="100%"
      empty-text="没有匹配的知识点" @selection-change="batch = $event">
      <el-table-column v-if="teaching.course?.canEdit" type="selection" width="42" :selectable="(n: Node) => n.status !== 'DISABLED'" />
      <el-table-column label="编码" prop="nodeCode" width="91" show-overflow-tooltip />
      <el-table-column label="知识点名称" min-width="123" show-overflow-tooltip>
        <template #default="{ row }">
          <button class="node-name" @click="emit('select', row)">{{ row.nodeName }}</button>
        </template>
      </el-table-column>
      <el-table-column label="所属章节" min-width="123" show-overflow-tooltip>
        <template #default="{ row }">{{ row.catalogNodeId ? chapterTitle(row.catalogNodeId) : '待核对' }}</template>
      </el-table-column>
      <el-table-column label="难度" prop="difficulty" width="58" />
      <el-table-column label="前置" align="right" width="55">
        <template #default="{ row }">{{ prerequisites.get(row.id) ?? 0 }}</template>
      </el-table-column>
      <el-table-column label="题目" align="right" width="55">
        <template #default="{ row }">{{ counts[row.id]?.questions ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="资源" align="right" width="55">
        <template #default="{ row }">{{ counts[row.id]?.resources ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="78">
        <template #default="{ row }">
          <span :class="{ active: row.status === 'CONFIRMED' }">{{ statusNames[(row as Node).status] }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" :width="teaching.course?.canEdit ? 146 : 74" align="center" fixed="right">
        <template #default="{ row }">
          <div class="table-actions">
            <el-button type="primary" link @click="emit('select', row)">详情</el-button>
            <template v-if="teaching.course?.canEdit">
              <el-button type="primary" link @click="emit('edit', row)">编辑</el-button>
              <el-button v-if="row.status !== 'DISABLED'" link type="danger" :disabled="busy" @click="emit('disable', [row])">停用</el-button>
            </template>
          </div>
        </template>
      </el-table-column>
    </el-table>
    <footer>
      <el-button v-if="teaching.course?.canEdit" :disabled="!batch.length || busy" @click="emit('disable', batch)">
        批量停用{{ batch.length ? '（' + batch.length + '）' : '' }}
      </el-button>
      <el-pagination v-model:current-page="page" :page-size="perPage" :pager-count="5" :total="rows.length" layout="total, prev, pager, next" />
    </footer>
  </div>
</template>

<style scoped>
.node-table { display: grid; grid-template-rows: minmax(0, 1fr) auto; height: 100% }
.node-name { padding: 0; border: 0; background: transparent; text-align: left; font-size: inherit; color: #1d3b42 }
.node-name:hover, .active { color: #067268 }
footer { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; padding: 14px 18px }
.node-table footer .el-pagination { margin: 0 0 0 auto }
</style>

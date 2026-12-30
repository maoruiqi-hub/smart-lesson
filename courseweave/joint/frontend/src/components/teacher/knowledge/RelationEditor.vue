<script setup lang="ts">
import ContextNote from '../../shared/ContextNote.vue'
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createKnowledgeEdge, deleteKnowledgeEdge, type KnowledgeEdgeRecord as Edge } from '../../../api/knowledge'
import { useCourseKnowledge } from '../../../stores/knowledgeHub'
import { teaching } from '../../../stores/teaching'
import { confirmDanger } from '../../../utils/confirm'
import { relationNames, validateRelation, type Relation } from './graph'

const props = defineProps<{ nodeId?: number }>()
const emit = defineEmits<{ close: [] }>()
const { byId, nodes, edges, error, refreshKnowledge } = useCourseKnowledge()
const busy = ref(false)
const source = ref(props.nodeId)
const target = ref<number>()
const type = ref<Relation>('PREREQUISITE')
const validation = ref('')
const hints = {
  CONTAINS: '起始知识点是目标的父知识点，每个知识点只能有一个父知识点。',
  PREREQUISITE: '起始知识点是目标的前置知识点，箭头指向后续内容。',
  RELATED: '相关关系为双向，只需创建一次。',
}
const options = computed(() => nodes.value.map(n => ({
  value: n.id, label: [n.nodeCode, n.nodeName].filter(Boolean).join(' · '),
})))
const rows = computed(() => edges.value.filter(e => !source.value || e.sourceNodeId === source.value || e.targetNodeId === source.value))
function label(id: number) {
  const node = byId.value.get(id)
  return node ? [node.nodeName, node.nodeCode].filter(Boolean).join(' · ') : '待核对 #' + id
}
async function save() {
  if (busy.value || !teaching.course?.canEdit) return
  if (!source.value || !target.value) {
    validation.value = '请选择起始知识点和目标知识点。'
    return
  }
  if ([source.value, target.value].some(id => byId.value.get(id)?.status === 'DISABLED')) {
    validation.value = '已停用的知识点不能新增关系。'
    return
  }
  validation.value = validateRelation(edges.value, type.value, source.value, target.value)
  if (validation.value) return
  busy.value = true
  try {
    await createKnowledgeEdge({ sourceNodeId: source.value, targetNodeId: target.value, relationType: type.value })
    target.value = undefined
    ElMessage.success('知识关系已添加')
    await refreshKnowledge()
  } catch { validation.value = '关系未保存，请核对节点和关系后重试。' }
  finally { busy.value = false }
}
function remove(edge: Edge) {
  if (busy.value || !teaching.course?.canEdit) return
  confirmDanger('确认删除“' + label(edge.sourceNodeId) + '”与“' + label(edge.targetNodeId) + '”之间的'
    + relationNames[edge.relationType as Relation] + '关系吗？两个知识点将保留。', async () => {
    busy.value = true
    try {
      await deleteKnowledgeEdge(edge.id)
      validation.value = ''
      ElMessage.success('知识关系已删除')
      await refreshKnowledge()
    } finally { busy.value = false }
  }, '删除关系')
}
</script>

<template>
  <el-dialog class="editor-dialog" :model-value="true" title="关系管理" width="790px" align-center style="margin-block: auto" @close="emit('close')"
    :show-close="!busy" :close-on-press-escape="!busy" :close-on-click-modal="false">
    <el-form class="edge-form" label-position="top" :disabled="busy || !!error" @submit.prevent="save">
      <el-form-item label="起始知识点">
        <el-select-v2 v-model="source" filterable clearable :options="options" placeholder="按名称或编码搜索" />
      </el-form-item>
      <el-form-item label="关系类型">
        <el-select v-model="type">
          <el-option v-for="(name, key) in relationNames" :key="key" :value="key" :label="name" />
        </el-select>
      </el-form-item>
      <el-form-item label="目标知识点">
        <el-select-v2 v-model="target" filterable clearable :options="options" placeholder="按名称或编码搜索" />
      </el-form-item>
      <el-button type="primary" :loading="busy" @click="save">添加关系</el-button>
    </el-form>
    <ContextNote style="margin-block:12px">{{ hints[type] }}</ContextNote>
    <p v-if="validation" role="alert">{{ validation }}</p>
    <div v-if="error" role="alert">{{ error }} <el-button link type="primary" @click="refreshKnowledge">重试</el-button></div>
    <template v-else>
      <h3>{{ source ? '与起始知识点相关的关系' : '全部关系' }}（{{ rows.length }}）</h3>
      <el-table :data="rows" max-height="340" empty-text="暂无知识关系">
        <el-table-column label="起始知识点" min-width="175" show-overflow-tooltip>
          <template #default="{row}">{{ label(row.sourceNodeId) }}</template>
        </el-table-column>
        <el-table-column label="关系" width="88">
          <template #default="{row}">{{ relationNames[row.relationType as Relation] }}</template>
        </el-table-column>
        <el-table-column label="目标知识点" min-width="175" show-overflow-tooltip>
          <template #default="{row}">{{ label(row.targetNodeId) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="74">
          <template #default="{row}"><el-button link type="danger" :disabled="busy" @click="remove(row)">删除</el-button></template>
        </el-table-column>
      </el-table>
    </template>
    <template #footer><el-button :disabled="busy" @click="emit('close')">关闭</el-button></template>
  </el-dialog>
</template>

<style scoped>
.edge-form { display: grid; grid-template-columns: minmax(0, 1fr) 106px minmax(0, 1fr) auto; gap: 12px; align-items: end }
.edge-form :deep(.el-form-item) { margin-bottom: 0; min-width: 0 }
p { margin: 10px 0; font-size: 13px; color: #546e75 }
[role="alert"] { color: #b63e38 }
h3 { font-size: 15px; margin: 22px 0 12px }
@media(max-width: 720px) { .edge-form { grid-template-columns: 1fr } }
</style>

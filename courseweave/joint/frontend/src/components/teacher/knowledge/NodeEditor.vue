<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createKnowledgeNode, updateKnowledgeNode, type KnowledgeNodeRecord as Node, type KnowledgeInput, type KnowledgeStatus } from '../../../api/knowledge'
import { teaching } from '../../../stores/teaching'
import { changedKnowledgeIds, useCourseKnowledge } from '../../../stores/knowledgeHub'
import { difficulties, neighbors, statusNames, validateRelation } from './graph'

const props = defineProps<{ node?: Node; chapterId?: number }>()
const emit = defineEmits<{ close: []; saved: [node: Node] }>()
const { nodes, edges } = useCourseKnowledge()
const original = props.node
const initial = neighbors(original?.id ?? 0, edges.value)
const busy = ref(false)
const form = reactive({
  nodeName: original?.nodeName ?? '',
  nodeCode: original?.nodeCode ?? '',
  catalogNodeId: original ? original.catalogNodeId : props.chapterId,
  difficulty: original?.difficulty ?? '基础',
  status: original?.status ?? 'CONFIRMED' as KnowledgeStatus,
  description: original?.description ?? '',
  parentId: original?.parentId,
  prerequisiteIds: [...initial.before],
  relatedIds: [...initial.related],
})
const options = computed(() => nodes.value.filter(n => n.id !== original?.id).map(n => ({
  value: n.id, label: [n.nodeCode, n.nodeName].filter(Boolean).join(' · '), disabled: n.status === 'DISABLED',
})))
const validation = ref('')
function validate() {
  if (!form.nodeName.trim()) return '请输入知识点名称。'
  if (!form.catalogNodeId) return '请选择所属章节。'
  if (form.nodeCode.trim() && !/^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$/.test(form.nodeCode.trim())) {
    return '编码请以字母或数字开头，可使用字母、数字、点、连字符和下划线。'
  }
  if (original) {
    if (form.parentId && form.parentId !== original.parentId) {
      const remaining = edges.value.filter(e => e.relationType !== 'CONTAINS' || e.targetNodeId !== original.id)
      const problem = validateRelation(remaining, 'CONTAINS', form.parentId, original.id)
      if (problem) return problem
    }
    for (const id of form.prerequisiteIds) {
      if (initial.before.includes(id)) continue
      const problem = validateRelation(edges.value, 'PREREQUISITE', id, original.id)
      if (problem) return problem
    }
  }
  return ''
}
async function save() {
  if (busy.value || !teaching.course?.canEdit) return
  validation.value = validate()
  if (validation.value || !form.catalogNodeId) return
  const input: KnowledgeInput = {
    courseId: teaching.course.id,
    catalogNodeId: form.catalogNodeId,
    nodeName: form.nodeName.trim(),
    nodeCode: form.nodeCode.trim() || undefined,
    status: form.status,
    difficulty: form.difficulty,
    description: form.description.trim(),
    // Omitting unchanged sets protects unrelated edits made in another window.
    parentId: original?.parentId === form.parentId ? undefined : form.parentId ?? null,
    prerequisiteIds: changedKnowledgeIds(initial.before, form.prerequisiteIds),
    relatedIds: changedKnowledgeIds(initial.related, form.relatedIds),
  }
  busy.value = true
  try {
    const { data } = original ? await updateKnowledgeNode(original.id, input) : await createKnowledgeNode(input)
    emit('saved', data)
    ElMessage.success(original ? '知识点已更新' : '知识点已创建')
  } catch {
    validation.value = '保存失败，请核对名称、编码和知识关系后重试。'
  } finally { busy.value = false }
}
</script>

<template>
  <el-dialog :model-value="true" :title="original ? '编辑知识点' : '新增知识点'" width="680px" class="editor-dialog"
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" @close="emit('close')" align-center>
    <el-form class="editor-grid" label-position="top" :disabled="busy" @submit.prevent="save">
      <el-form-item label="知识点名称" required>
        <el-input v-model="form.nodeName" maxlength="128" placeholder="请输入知识点名称" />
      </el-form-item>
      <el-form-item label="知识点编码">
        <el-input v-model="form.nodeCode" maxlength="64" :placeholder="original ? '留空保留原编码' : '留空自动生成'" />
      </el-form-item>
      <el-form-item label="所属章节" required>
        <el-select v-model="form.catalogNodeId" filterable placeholder="请选择所属章节">
          <el-option v-for="c in teaching.course?.catalogNodes" :key="c.id" :value="c.id" :label="c.title" />
        </el-select>
      </el-form-item>
      <div class="editor-grid">
        <el-form-item label="难度">
          <el-select v-model="form.difficulty">
            <el-option v-for="name in difficulties" :key="name" :value="name" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status">
            <el-option v-for="(name, key) in statusNames" :key="key" :value="key" :label="name"
              :disabled="key === 'DISABLED' && original?.status !== 'DISABLED'" />
          </el-select>
        </el-form-item>
      </div>
      <el-form-item label="知识点描述" class="editor-wide">
        <el-input v-model="form.description" type="textarea" :rows="3" maxlength="4000" placeholder="说明学习内容或目标" />
      </el-form-item>
      <el-form-item label="父知识点" class="editor-wide">
        <el-select-v2 v-model="form.parentId" :options="options" clearable filterable :disabled="form.status === 'DISABLED'" placeholder="留空设为独立知识点" />
      </el-form-item>
      <el-form-item label="前置知识点">
        <el-select-v2 v-model="form.prerequisiteIds" :options="options" multiple filterable clearable
          :disabled="form.status === 'DISABLED'" placeholder="选择先修内容" />
      </el-form-item>
      <el-form-item label="相关知识点">
        <el-select-v2 v-model="form.relatedIds" :options="options" multiple filterable clearable
          :disabled="form.status === 'DISABLED'" placeholder="选择相关内容" />
      </el-form-item>
      <span v-if="validation" role="alert" class="editor-wide">{{ validation }}</span>
    </el-form>
    <template #footer>
      <el-button :disabled="busy" @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="busy" @click="save">{{ original ? '保存修改' : '确认创建' }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
[role="alert"] { color: #b63e38; font-size: 13px }
</style>

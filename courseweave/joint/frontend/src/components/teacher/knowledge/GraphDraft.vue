<script setup lang="ts">
import ContextNote from '../../shared/ContextNote.vue'
import { ref } from 'vue'
import { MagicStick } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { saveKnowledgeDraft, generateKnowledgeGraphDraft, type AiKnowledgeGraphDraft } from '../../../api/knowledge'
import { useCourseKnowledge } from '../../../stores/knowledgeHub'
import { teaching } from '../../../stores/teaching'

const { nodes, loading, error, refreshKnowledge } = useCourseKnowledge()
const visible = ref(false)
const busy = ref(false)
const draft = ref<AiKnowledgeGraphDraft>()
const chapterId = ref<number>()
const failure = ref('')

async function generate() {
  if (busy.value || nodes.value.length || !teaching.course?.canEdit) return
  failure.value = ''
  busy.value = true
  try {
    const { data } = await generateKnowledgeGraphDraft(teaching.course.id)
    if (!data?.nodes?.length) failure.value = '未返回可用的知识点草稿。'
    else draft.value = data
  } catch (e) { failure.value = e instanceof Error && /[一-龥]/.test(e.message) ? e.message : '生成失败，请稍后重试或手动添加知识点。' }
  finally { busy.value = false }
}

async function save() {
  if (!draft.value || busy.value || nodes.value.length || !teaching.course?.canEdit || !chapterId.value) return
  busy.value = true
  failure.value = ''
  try {
    await saveKnowledgeDraft(teaching.course.id, chapterId.value, draft.value)
    ElMessage.success('已保存为草稿，请逐项核对所属章节和关系。')
    visible.value = false
  } catch {
    failure.value = '草稿保存未确认，请刷新列表并核对编码和关系。'
  } finally {
    await refreshKnowledge()
    busy.value = false
  }
}
</script>

<template>
  <el-tooltip content="仅空图谱可生成课程草稿" :disabled="!nodes.length">
    <span><el-button :icon="MagicStick" :disabled="!!nodes.length || loading || !!error" @click="visible = true">生成图谱草稿</el-button></span>
  </el-tooltip>
  <el-dialog class="editor-dialog" v-model="visible" title="AI 图谱草稿" width="590px" style="margin-block: auto" :show-close="!busy" :close-on-click-modal="false"
    :close-on-press-escape="!busy" align-center>
    <ContextNote v-if="!draft">生成草稿会调用 AI，预览后可选择保存。</ContextNote>
    <template v-else>
      <ContextNote>选择暂存章节。逐项确认后，知识点才可使用。</ContextNote>
      <el-select v-model="chapterId" placeholder="请选择所属章节">
        <el-option v-for="chapter in teaching.course?.catalogNodes" :key="chapter.id" :label="chapter.title" :value="chapter.id" />
      </el-select>
      <el-table :data="draft.nodes" max-height="300">
        <el-table-column label="编码" prop="code" />
        <el-table-column label="名称" prop="name" />
        <el-table-column label="难度" prop="difficulty" width="80" />
      </el-table>
    </template>
    <p v-if="failure" role="alert">{{ failure }}</p>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">取消</el-button>
      <el-button v-if="!draft" type="primary" :loading="busy" @click="generate">生成草稿</el-button>
      <el-button v-else type="primary" :loading="busy" :disabled="!chapterId || !!nodes.length || !!error" @click="save">保存草稿</el-button>
    </template>
  </el-dialog>
</template>

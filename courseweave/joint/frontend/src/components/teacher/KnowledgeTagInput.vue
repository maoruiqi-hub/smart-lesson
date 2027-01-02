<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { teaching } from '../../stores/teaching'
import { chapterTitle, useCourseKnowledge } from '../../stores/knowledgeHub'

const props = defineProps<{
  chapterId?: number | null
  disabled?: boolean
  compact?: boolean
  chapterToggle?: boolean
  followChapter?: boolean
  activeOnly?: boolean
  placeholder?: string
  // Catalog moves require a separate confirmation and a single target node.
  moveTo?: number
}>()
const selected = defineModel<number[]>({ required: true })
const emit = defineEmits<{ created: [id: number] }>()
const { nodes, confirmed, knowledgeNames, loading, error, refreshKnowledge, addKnowledge } = useCourseKnowledge()
const chapters = computed(() => teaching.course?.catalogNodes ?? [])
const chapter = ref<number>()
watch(() => props.chapterId, id => { chapter.value = id ?? undefined }, { immediate: true })

const search = ref('')
const filter = (value: string) => { search.value = value }
const choices = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  const source = props.moveTo ? nodes.value.filter(n => n.status !== 'DISABLED' && n.catalogNodeId !== props.moveTo)
    : props.compact && !props.activeOnly ? nodes.value.filter(n => n.status !== 'DRAFT') : confirmed.value
  return source.filter(node => (!chapter.value || node.catalogNodeId === chapter.value)
    && [node.nodeName, node.nodeCode].some(text => text?.toLowerCase().includes(keyword)))
})
const retained = computed(() => selected.value.filter(id => !choices.value.some(node => node.id === id)))
function select(values: number[]) {
  const allowed = new Set([...choices.value.map(node => node.id), ...selected.value])
  selected.value = [...new Set(values)].filter(id => allowed.has(id))
}
const dialog = ref(false)
const saving = ref(false)
const failure = ref('')
const form = reactive({ nodeName: '', catalogNodeId: undefined as number | undefined, difficulty: '基础', description: '' })
function openCreate() {
  Object.assign(form, { nodeName: search.value.trim(), catalogNodeId: props.moveTo ?? chapter.value ?? props.chapterId ?? undefined,
    difficulty: '基础', description: '' })
  failure.value = ''
  dialog.value = true
}
async function create() {
  const course = teaching.course
  const name = form.nodeName.trim()
  if (!course?.canEdit || saving.value) return
  if (!form.catalogNodeId || !name) {
    failure.value = '请填写知识点名称并选择章节'
    return
  }
  saving.value = true
  try {
    const node = await addKnowledge({ ...form, nodeName: name, catalogNodeId: form.catalogNodeId,
      courseId: course.id, status: 'CONFIRMED' })
    if (!props.moveTo) selected.value = [...new Set([...selected.value, node.id])]
    dialog.value = false
    emit('created', node.id)
  } catch {
    failure.value = '未能确认新增结果，请检查章节、名称或刷新图谱。'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="knowledge-picker" :class="{ compact }">
    <div v-if="error" class="retry" role="alert">{{ error }}
      <el-button link type="primary" @click="refreshKnowledge">重新加载</el-button>
    </div>
    <div class="picker-row">
      <el-select v-if="!compact && !disabled && !followChapter" v-model="chapter" clearable filterable placeholder="按章节筛选知识点"
        class="picker-chapter" aria-label="按章节筛选知识点">
        <el-option v-for="c in chapters" :key="c.id" :value="c.id" :label="c.title" />
      </el-select>
      <el-select :model-value="selected" multiple filterable clearable :multiple-limit="moveTo ? 1 : 0"
        :loading="loading" :disabled="disabled || !!error" :filter-method="filter" :reserve-keyword="false"
        :collapse-tags="compact" collapse-tags-tooltip :max-collapse-tags="1" aria-label="知识点"
        :placeholder="placeholder || (compact ? '全部知识点' : '搜索名称或编码')"
        @visible-change="(visible: boolean) => { if (!visible) search = '' }" @update:model-value="select">
        <el-option v-for="id in retained" v-show="false" :key="id" :value="id" :label="knowledgeNames([id])[0]" />
        <el-option v-for="node in choices" :key="node.id" :value="node.id" :label="knowledgeNames([node.id])[0]">
          {{ knowledgeNames([node.id])[0] }}
          <small class="option-info">{{ node.nodeCode }} · {{ chapterTitle(node.catalogNodeId) }}</small>
        </el-option>
        <template #empty><div class="picker-empty">{{ loading ? '正在加载知识点…' : '暂无匹配的知识点' }}</div></template>
        <template v-if="!choices.length && retained.length && !loading" #footer>暂无匹配的知识点</template>
      </el-select>
    </div>
    <div v-if="!compact && !disabled" class="picker-meta">
      <el-checkbox v-if="chapterToggle && followChapter && chapterId" :model-value="chapter === chapterId" @change="chapter = $event ? (chapterId ?? undefined) : undefined">只看本章</el-checkbox>
      <el-button v-else-if="followChapter && chapterId" link type="primary" :aria-pressed="!chapter"
        @click="chapter = chapter ? undefined : chapterId">{{ chapter ? '跨章节选择' : '只看本章' }}</el-button>
      <span v-else>已选 {{ selected.length }} 个{{ chapter ? ' · 清除章节可跨章选择' : '' }}</span>
      <slot name="hint" />
      <el-button class="create-node" v-if="teaching.course?.canEdit" link type="primary" :disabled="loading || !!error" @click="openCreate">＋新增知识点</el-button>
    </div>
    <el-dialog v-if="dialog" v-model="dialog" class="editor-dialog" title="新增知识点" append-to-body width="min(480px, 94vw)" :close-on-click-modal="false">
      <el-form class="editor-stack" label-position="top" @submit.prevent>
        <el-form-item label="知识点名称" required><el-input v-model="form.nodeName" maxlength="100" /></el-form-item>
        <el-form-item label="所属章节" required>
          <el-select v-model="form.catalogNodeId" :disabled="!!moveTo" filterable>
            <el-option v-for="c in chapters" :key="c.id" :value="c.id" :label="c.title" />
          </el-select>
        </el-form-item>
        <el-form-item label="难度">
          <el-radio-group v-model="form.difficulty">
            <el-radio v-for="level in ['入门', '基础', '进阶', '综合']" :key="level" :value="level">{{ level }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" maxlength="500" /></el-form-item>
      </el-form>
      <p class="editor-hint">提交后立即加入课程公共图谱，编码由系统分配。</p>
      <div v-if="failure" role="alert" class="retry">{{ failure }}</div>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="create">{{ moveTo ? '确认新增' : '新增并选中' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.knowledge-picker { width: 100%; min-width: 0; line-height: 1.5; }
.picker-row, .picker-meta, .retry { display: flex; gap: 8px; align-items: center; }
.picker-row { flex-wrap: wrap; }
.picker-row > .el-select { flex: 2 1 180px; min-width: 0; width: auto; }
.picker-row > .picker-chapter { flex: 1 1 140px; }
.picker-meta, .retry { flex-wrap: wrap }
.create-node { margin-left: auto }
.editor-dialog .picker-row:has(.picker-chapter) {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: start;
  gap: var(--editor-gap);
}
@container editor (max-width: 480px) {
  .editor-dialog .picker-row:has(.picker-chapter) { grid-template-columns: minmax(0, 1fr); gap: 8px }
}
.picker-meta { font-size: 12px; color: #607385; margin-top: 5px; }
.retry { font-size: 13px; color: #984229; margin-bottom: 4px; }
.option-info { margin-left: 12px; color: #607385; font-weight: 400; }
.picker-empty { text-align: center; padding: 12px; color: #607385; font-size: 13px; }
.knowledge-picker :deep(.el-select__selected-item .el-tag) {
  --el-tag-text-color: #07594f;
  --el-tag-bg-color: #e8f6f2;
  --el-tag-border-color: #bfdfd8;
  color: var(--el-tag-text-color);
  font-weight: 500;
}
.knowledge-picker :deep(.el-select__input:focus-visible) { outline: none; }
.knowledge-picker :deep(.el-select__wrapper.is-focused) { outline: 2px solid var(--el-color-primary); outline-offset: -1px; }
</style>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { EditPen, View } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { path, problem, read, saveRubric, type Rubric } from '../../api/grading'

const props = defineProps<{ tid: number; current?: Rubric; editable: boolean; busy?: boolean }>()
const emit = defineEmits<{ saved: [] }>()
const rubric = ref<Rubric>()
const editing = ref<Rubric>()
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const changed = computed(() => !!editing.value && editing.value.requirements.trim() !== rubric.value?.requirements)
const preview = computed(() => {
  if (!rubric.value) return loading.value ? '正在读取…' : '读取失败，点击重试'
  return rubric.value.requirements || (props.editable ? '设置本任务的 AI 批改要求' : '未设置')
})

// The selected student's desk may refresh after a change in the full rubric editor.
function sync(value?: Rubric) {
  if (value && (!rubric.value || value.version > rubric.value.version)) rubric.value = value
}
watch(() => props.current, sync, { immediate: true })

async function load() {
  loading.value = true
  try {
    sync(await read<Rubric>(path(props.tid) + '/rubric'))
  } catch (e) {
    if (!rubric.value) ElMessage.error(problem(e))
  } finally {
    loading.value = false
  }
}
// Requirements are also available before the first student submits.
onMounted(load)

async function open() {
  if (!rubric.value || error.value) await load()
  if (!rubric.value) return
  error.value = ''
  editing.value = { ...rubric.value }
}
async function save() {
  if (!props.editable || props.busy || saving.value || !editing.value || !changed.value) return
  const requirements = editing.value.requirements.trim()
  saving.value = true
  error.value = ''
  try {
    const { data } = await saveRubric(props.tid, { ...editing.value, requirements })
    sync(data)
    editing.value = undefined
    emit('saved')
    ElMessage.success(requirements ? '已保存任务批改要求' : '已清空任务批改要求')
  } catch (e) {
    error.value = problem(e)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="task-requirements">
    <span>批改要求</span>
    <button type="button" class="preview" aria-haspopup="dialog" :aria-label="editable ? '编辑任务批改要求' : '查看任务批改要求'"
      :disabled="busy || (loading && !rubric)" @click="open">
      <span :class="{ empty: !rubric?.requirements }">{{ preview }}</span>
      <el-icon><EditPen v-if="editable"/><View v-else/></el-icon>
    </button>
    <el-dialog :model-value="!!editing" append-to-body title="任务批改要求" width="min(560px, 94vw)"
      :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving" @close="editing = undefined">
      <template v-if="editing">
        <p class="scope">AI 对本任务的所有提交统一使用这些要求，单份和批量批改均适用。</p>
        <el-input v-model="editing.requirements" type="textarea" aria-label="任务批改要求" :rows="6"
          :readonly="!editable || saving" maxlength="2500" :show-word-limit="editable"
          :placeholder="editable ? '例如，重点检查解题过程和结果验证，接受等价的正确解法。' : '未设置'"/>
        <p v-if="editable && changed" class="change-notice">
          修改后，原有 AI 建议需重新生成，已确认的分数不变。
        </p>
        <p v-if="error" role="alert">{{ error }}</p>
      </template>
      <template #footer>
        <el-button :disabled="saving" @click="editing = undefined">{{ editable ? '取消' : '关闭' }}</el-button>
        <el-button v-if="editable" type="primary" :loading="saving"
          :disabled="busy || !changed" @click="save">保存批改要求</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.task-requirements { display:flex; align-items:center; min-width:0; gap:12px; color:#425b64; font-size:14px; }
.task-requirements > span { flex:none; font-weight:500; }
.preview {
  display:flex; align-items:center; gap:10px; flex:1; min-width:0; height:34px; padding:0 11px;
  background:white; border:1px solid var(--el-border-color); border-radius:6px; color:var(--el-text-color-regular);
}
.preview span { flex:1; overflow:hidden; white-space:nowrap; text-overflow:ellipsis; text-align:left; }
.preview .empty { color:var(--el-text-color-placeholder); }
.preview .el-icon { color:var(--el-color-primary); font-size:16px; }
.preview:hover, .preview:focus-visible { border-color:var(--el-color-primary); }
.preview:disabled { cursor:wait; background:var(--el-fill-color-light); }
.scope, .change-notice, [role=alert] { line-height:1.65; margin:0 0 12px; }
.change-notice, [role=alert] { margin:10px 0 0; color:#88470d; }
</style>

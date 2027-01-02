<script setup lang="ts">
import TablePagination from '../TablePagination.vue'
import { useTablePage } from '../../composables/useTablePage'
import { useListTable } from '../../composables/useListTable'
import { computed, ref } from 'vue'
import { questionWorkbook, importQuestions, type ImportReport } from '../../api/questions'
import { typeName } from './questionData'
import { stemText } from '../shared/statement'
const emit = defineEmits<{ close: []; imported: [] }>()
const file = ref<File>()
const report = ref<ImportReport>()
const {page,pageSize,visibleRows}=useTablePage(()=>report.value?.rows??[])
useListTable(page,pageSize,report)
const busy = ref(false)
const finished = ref(false)
const error = ref('')
const failed = computed(() => report.value?.rows.filter(row => row.errors.length).length || 0)
async function upload(event: Event) {
  const input = event.target as HTMLInputElement
  file.value = input.files?.[0]
  input.value = ''
  if (!file.value) return
  report.value = undefined
  finished.value = false
  if (!file.value.name.toLowerCase().endsWith('.xlsx')) { error.value = '请选择 .xlsx 工作簿。'; return }
  await run(false)
}
async function run(confirm: boolean) {
  if (busy.value || !file.value) return
  busy.value = true
  error.value = ''
  try {
    report.value = (await importQuestions(file.value, confirm)).data
    if (confirm) {
      finished.value = true
      if (report.value.imported > 0) emit('imported')
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '导入失败，请检查文件内容。'
  } finally { busy.value = false }
}
async function template() {
  try { await questionWorkbook() }
  catch (e) { error.value = e instanceof Error ? e.message : '无法获取模板。' }
}
</script>

<template>
  <el-dialog append-to-body class="editor-dialog" :model-value="true" title="导入题目" width="860px" :close-on-click-modal="false" align-center
    style="margin-block:auto" :close-on-press-escape="!busy" :show-close="!busy" @close="emit('close')">
    <div class="sc-tools">
      <el-button @click="template">下载导入模板</el-button>
      <el-button type="primary" plain :loading="busy" @click="($refs.workbook as HTMLInputElement).click()">选择文件</el-button>
      <input ref="workbook" type="file" accept=".xlsx" hidden @change="upload" />
      <span>{{ file?.name || '仅支持 .xlsx 工作簿' }}</span>
    </div>
    <p v-if="!report">知识点请填写编码。</p>
    <p v-else-if="!finished && report.valid < report.rows.length">仅导入校验通过的题目。</p>
    <el-alert v-if="error" type="error" :closable="false" :title="error" />
    <template v-if="report">
      <div class="overview">
        <span>校验通过 {{ report.valid }} 行</span>
        <span :class="{ warning: failed }">待修正 {{ failed }} 行</span>
        <strong v-if="finished">实际导入 {{ report.imported }} 题</strong>
      </div>
      <el-table ref="listTable" class="teacher-table" :data="visibleRows" max-height="360">
        <el-table-column prop="row" label="行号" width="68" align="center" />
        <el-table-column label="题型" width="90" align="center"><template #default="{ row }"><el-tag size="small">{{ typeName(row.questionType) }}</el-tag></template></el-table-column>
        <el-table-column label="题干" min-width="180" show-overflow-tooltip><template #default="{ row }">{{ stemText(row.stem) }}</template></el-table-column>
        <el-table-column label="校验结果" min-width="250">
          <template #default="{ row }">
            <el-tag size="small" :type="row.errors?.length ? 'warning' : 'success'">{{ row.errors?.length ? '待修正' : '通过' }}</el-tag>
            <span v-if="row.errors?.length" class="warning"> {{ row.errors.join('、') }}</span>
          </template>
        </el-table-column>
      </el-table>
      <TablePagination v-model:current-page="page" v-model:page-size="pageSize" :total="report.rows.length" unit="行"/>
    </template>
    <template #footer>
      <el-button :disabled="busy" @click="emit('close')">{{ finished ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!finished" :disabled="!report?.valid || !!error" type="primary" :loading="busy" @click="run(true)">确认导入</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.overview { border-radius:10px; margin-block: 16px; padding: 12px; background: #f3f8f7; display: flex; flex-wrap: wrap; gap: 24px; color: #20655a; }
.warning { color: #a54815; }
</style>

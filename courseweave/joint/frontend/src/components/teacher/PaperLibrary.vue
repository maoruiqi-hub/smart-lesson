<script setup lang="ts">
import TablePagination from '../TablePagination.vue'
import { useListTable } from '../../composables/useListTable'
import { useContentWidth } from '../../composables/useContentWidth'
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { CopyDocument, Delete, Download, MoreFilled, Refresh, Search } from '@element-plus/icons-vue'
import { copyPaper, deletePaper, getPapers, type PaperItem, type PaperStatus } from '../../api/papers'
import { confirmDanger } from '../../utils/confirm'
import { queryKnowledgeIds, matchesKnowledge } from '../../stores/knowledgeHub'
import { formatClock, hasPublishableKnowledge } from './questionData'
import { paperRow } from './paperEditor'
import ExamPreview from './ExamPreview.vue'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
import ExamPublishDialog from './ExamPublishDialog.vue'
import PaperTopics from './PaperTopics.vue'

const route = useRoute()
const router = useRouter()
const libraryWidth = useContentWidth('library')
const narrow = computed(() => libraryWidth.value > 0 && libraryWidth.value < 440)
const compact = computed(() => libraryWidth.value > 0 && libraryWidth.value < 1260)
const items = ref<PaperItem[]>([])
const selected = ref<PaperItem[]>([])
const kw = ref('')
const nodes = ref<number[]>([])
type PaperState = PaperStatus | 'REVIEW'
const status = ref<PaperState | 'ALL'>('ALL')
const method = ref<string>()
const usage = ref<'used' | 'unused'>()
const reviewing = ref(false)
const page = ref(1)
const size = ref(10)
const preview = ref<PaperItem>()
const publishId = ref<number>()
const publishRevision = ref<number>()
const publish = ref(false)
const records = ref(false)
const loading = ref(false)
const error = ref(false)
const methods: Record<string,string> = { MANUAL:'手动组卷', AUTO:'自动组卷', AI:'AI 组卷', RANDOM:'旧版自动组卷', DRAFT:'旧版草稿' }
const states = { READY:'可发布', DRAFT:'草稿', REVIEW:'待复核', ARCHIVED:'已归档' }
const tones = { READY:'success', DRAFT:'primary', REVIEW:'warning', ARCHIVED:'info' } as const

function eligible(row: PaperItem) {
  return row.status === 'READY' && row.hasContentSnapshot && hasPublishableKnowledge(row)
}
function state(row: PaperItem) {
  return row.status === 'READY' && !eligible(row) ? 'REVIEW' : row.status
}
const matches = computed(() => {
  const term = kw.value.trim().toLowerCase()
  const paperId = /^#\d+$/.test(term) ? Number(term.slice(1)) : undefined
  return items.value.filter(row =>
    (!method.value || row.generateType === method.value) &&
    (!usage.value || !!row.publicationCount === (usage.value === 'used')) &&
    (paperId == null ? row.paperTitle.toLowerCase().includes(term) : row.id === paperId) &&
    matchesKnowledge(row.knowledgeNodeIds ?? [], nodes.value))
})
const groups = computed(() => {
  const result: Record<PaperState, PaperItem[]> = { READY:[], DRAFT:[], REVIEW:[], ARCHIVED:[] }
  for (const row of matches.value) result[state(row)]?.push(row)
  return result
})
const filtered = computed(() => status.value === 'ALL' ? matches.value : groups.value[status.value])
const visible = computed(() => reviewing.value ? selected.value : filtered.value)
const slice = computed(() => visible.value.slice((page.value - 1) * size.value, page.value * size.value))
const table = useListTable(visible, page, size)
function clearSelection() {
  table.value?.clearSelection()
  selected.value = []
  reviewing.value = false
}
function onSelection(rows: PaperItem[]) {
  selected.value = rows
  if (!rows.length) reviewing.value = false
}
function reset() {
  kw.value = ''
  nodes.value = []
  status.value = 'ALL'
  method.value = undefined
  usage.value = undefined
}
watch(() => route.query.knowledgeNodeId, id => { nodes.value = queryKnowledgeIds(id) }, { immediate:true })
watch([kw, status, method, nodes, usage], () => { page.value = 1; clearSelection() })
watch([reviewing, size], () => { page.value = 1 })
watch(() => visible.value.length, count => {
  page.value = Math.min(page.value, Math.max(1, Math.ceil(count / size.value)))
})
let revision = 0
async function load() {
  const ticket = ++revision
  loading.value = true
  error.value = false
  try {
    const { data } = await getPapers()
    if (ticket !== revision) return
    clearSelection()
    items.value = data.sort((a,b) => (b.updatedAt || '').localeCompare(a.updatedAt || '') || b.id - a.id)
    if (preview.value) preview.value = items.value.find(item => item.id === preview.value?.id)
  } catch { if (ticket === revision) error.value = true }
  finally { if (ticket === revision) loading.value = false }
}
onMounted(load)
defineExpose({ load })

function edit(row: PaperItem) {
  router.push({ path:'/teacher/exams/compose' + (row.generateType === 'AUTO' ? '/auto' : ''), query:{ paperId:row.id } })
}
async function copy(row: PaperItem) {
  loading.value = true
  try {
    const { data } = await copyPaper(row.id)
    await load()
    const draft = items.value.find(r => r.id === data.id)
    if (draft) edit(draft)
  } catch { /* API reports why the current questions cannot be copied. */ }
  finally { loading.value = false }
}
function publication(row: PaperItem, history=false) {
  publishId.value = row.id
  publishRevision.value = row.revision
  records.value = history
  preview.value = undefined
  publish.value = true
}
function remove(rows: PaperItem[]) {
  if (!rows.length || rows.some(row => row.publicationCount)) return
  confirmDanger('确认删除 ' + rows.length + ' 份未使用的试卷？', async () => {
    let n = 0
    try {
      for (const row of rows) { await deletePaper(row.id); n++ }
      ElMessage.success('已删除 ' + n + ' 份试卷')
    } catch { ElMessage.warning('删除中断，已完成 ' + n + ' 份。') }
    finally { await load() }
  })
}
function exportPapers() {
  const file = new Blob([JSON.stringify(selected.value.length ? selected.value : filtered.value, null, 2)], {type:'application/json'})
  const link = document.createElement('a')
  link.href = URL.createObjectURL(file)
  link.download = '试卷.json'
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 30000)
}
</script>

<template>
  <section ref="library" v-loading="loading" class="paper-library assessment-scope">
    <el-card class="filter-card" shadow="never">
      <el-form class="paper-filter" label-position="top" @submit.prevent>
        <el-form-item>
          <el-input v-model="kw" :prefix-icon="Search" aria-label="搜索试卷" clearable :placeholder="narrow ? '试卷名称或 #编号' : '搜索试卷名称或 #编号'" />
        </el-form-item>
        <el-form-item><KnowledgeTagInput v-model="nodes" compact /></el-form-item>
        <el-form-item>
          <el-select v-model="method" aria-label="组卷方式" clearable :placeholder="narrow ? '组卷方式' : '全部组卷方式'">
            <el-option v-for="(text,key) in methods" :key="key" :label="text" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-select v-model="usage" aria-label="发布情况" clearable :placeholder="narrow ? '发布情况' : '全部发布情况'">
            <el-option label="已发布" value="used" />
            <el-option label="尚未发布" value="unused" />
          </el-select>
        </el-form-item>
        <el-button :icon="narrow ? undefined : Refresh" @click="reset">重置</el-button>
      </el-form>
    </el-card>

    <div class="analysis-block">
      <header class="library-header">
        <el-tabs v-model="status" class="state-tabs" aria-label="试卷状态" @tab-click="reviewing = false">
          <el-tab-pane name="ALL">
            <template #label><span data-paper-state="ALL">全部 <span>{{ matches.length }}</span></span></template>
          </el-tab-pane>
          <el-tab-pane v-for="(text,key) in states" :key="key" :name="key">
            <template #label><span :data-paper-state="key">{{ text }} <span>{{ groups[key].length }}</span></span></template>
          </el-tab-pane>
        </el-tabs>
        <div class="sc-tools">
          <el-button :icon="Download" :disabled="!filtered.length || error" @click="exportPapers">
            {{ selected.length ? '导出选中' : '导出试卷' }}
          </el-button>
        </div>
      </header>
      <el-alert v-if="error" type="error" :closable="false" title="试卷列表加载失败">
        <el-button link @click="load">重试</el-button>
      </el-alert>
      <div v-if="selected.length && !error" class="sc-tools selection-tools">
        <el-button link type="primary" :aria-pressed="reviewing" @click="reviewing = !reviewing">
          {{ reviewing ? '返回列表' : '查看已选' }}（{{ selected.length }}）
        </el-button>
        <el-button plain size="small" type="danger" :disabled="selected.some(p => !!p.publicationCount)" @click="remove([...selected])">批量删除</el-button>
        <el-button link @click="clearSelection">清除选择</el-button>
      </div>
      <el-table v-if="!error" ref="listTable" class="teacher-table paper-table" :max-height="size > 10 ? '75vh' : undefined" scrollbar-always-on
        :data="slice" row-key="id" row-class-name="paper-row" @selection-change="onSelection">
        <template #empty>{{ items.length ? '暂无符合条件的试卷' : '暂无试卷' }}</template>
        <el-table-column type="selection" label-class-name="select-page" width="38" align="center" reserve-selection />
        <el-table-column label="试卷名称" min-width="174">
          <template #default="{row, $index}">
            <div class="heading" :data-paper-id="row.id">
              <span class="ordinal">{{ (page - 1) * size + $index + 1 }}.</span>
              <el-button link type="primary" class="title" :title="'#' + row.id + ' 预览试卷'" @click="preview = row">{{ row.paperTitle }}</el-button>
            </div>
            <div v-if="compact" class="paper-meta">
              <span>{{ methods[row.generateType] || row.generateType }}</span>
              <span>{{ row.durationMinutes }} 分钟</span>
              <time :datetime="row.updatedAt" :title="'更新于 ' + formatClock(row.updatedAt) + '，创建于 ' + formatClock(row.createdAt)">{{ formatClock(row.updatedAt) }}</time>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="!compact" label="组卷方式" width="92" align="center">
          <template #default="{row}">{{ methods[row.generateType] || row.generateType }}</template>
        </el-table-column>
        <el-table-column label="知识点" min-width="150">
          <template #default="{row}"><PaperTopics :paper="row" /></template>
        </el-table-column>
        <el-table-column label="题数" width="60" align="center">
          <template #default="{row}">{{ row.questions?.length || 0 }}</template>
        </el-table-column>
        <el-table-column label="总分" width="64" align="center" prop="totalScore" />
        <el-table-column v-if="!compact" label="时长" width="86" align="center">
          <template #default="{row}">{{ row.durationMinutes }} 分钟</template>
        </el-table-column>
        <el-table-column label="状态" width="86" align="center">
          <template #default="{row}">
            <el-tag size="small" :type="tones[state(row)] || 'info'" disable-transitions
              :title="state(row) === 'REVIEW' ? '缺少快照或题目不可用，请复制复核' : ''">
              {{ states[state(row)] || '旧版试卷' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发布记录" width="106" align="center">
          <template #default="{row}">
            <el-button class="publication" plain size="small" type="primary" title="查看发布记录" @click="publication(row,true)">
              {{ row.publicationCount ? row.publicationCount + ' 次' : '尚未发布' }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column v-if="!compact" label="更新时间" width="150">
          <template #default="{row}">
            <time :datetime="row.updatedAt" :title="'创建于 ' + formatClock(row.createdAt)">{{ formatClock(row.updatedAt) }}</time>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="186" align="center">
          <template #default="{row}">
            <div class="paper-actions sc-tools">
              <el-button plain size="small" type="primary" @click="preview = row">预览</el-button>
              <el-button v-if="row.status === 'DRAFT'" plain size="small" type="primary" @click="edit(row)">编辑草稿</el-button>
              <el-button v-else plain size="small" type="primary" :disabled="!eligible(row)" @click="publication(row)">发布考试</el-button>
              <el-dropdown trigger="click">
                <el-button class="more-actions" plain size="small" type="primary" :icon="MoreFilled" aria-label="更多操作" />
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item :icon="CopyDocument" @click="copy(row)">复制试卷</el-dropdown-item>
                    <el-dropdown-item :icon="Delete" :disabled="!!row.publicationCount" @click="remove([row])">删除试卷</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <TablePagination v-if="!error" v-model:current-page="page" v-model:page-size="size" :total="visible.length" />
    </div>
    <ExamPreview v-if="preview" :rows="preview.questions.map(q => paperRow(q,q.questionScore))" :title="preview.paperTitle"
      :paper-id="preview.id" :minutes="preview.durationMinutes" :instructions="preview.instructions"
      :publishable="eligible(preview)" @close="preview = undefined" @publish="publication(preview)" />
    <ExamPublishDialog v-model="publish" :paper-id="publishId" :revision="publishRevision" :records="records" @published="load" />
  </section>
</template>

<style scoped>
.paper-library { container-type: inline-size; color: #20363e }
.filter-card { --el-card-padding: 16px; margin-bottom: 16px; --el-card-border-radius: 8px; --el-card-border-color: #dfe7f0 }
.paper-filter { display: grid; grid-template-columns: 1.5fr 1.2fr 1fr 1fr auto; gap: 14px; align-items: center }
.paper-filter .el-form-item { min-width: 0; margin: 0 }
.paper-library > .analysis-block { padding-top: 12px }
.library-header { display: flex; gap: 20px; align-items: center; border-bottom: 1px solid #dce6e6 }
.library-header .sc-tools { flex: none; gap: 18px; margin-right: 8px }
.state-tabs { min-width: 0; flex: 1; --el-tabs-header-height: 46px }
.state-tabs :deep(.el-tabs__header) { margin: 0 }
.state-tabs :deep(.el-tabs__nav-wrap::after) { display: none }
.state-tabs [data-paper-state] > span { margin-left: 5px; font-weight: 400 }
.selection-tools { padding-block: 10px; gap: 16px }
.paper-table :deep(.cell) { padding-inline: 8px }
.heading { display: flex; align-items: baseline; gap: 6px }
.ordinal { color: var(--el-text-color-secondary) }
.title { min-width: 0; padding: 0; font: inherit; text-align: left; white-space: normal; overflow-wrap: anywhere }
.paper-meta { display: flex; flex-wrap: wrap; gap: 2px 10px; font-size: 12px; color: var(--el-text-color-secondary); margin-top: 3px }
.title:hover { text-decoration: underline; text-underline-offset: 3px }
.paper-actions { justify-content: center; flex-wrap: nowrap; gap: 7px }
.more-actions { padding-inline: 7px }
@media (max-height: 800px) {
  .filter-card { --el-card-padding: 12px; margin-bottom: 10px }
}
@container (max-width: 890px) {
  .paper-filter { grid-template-columns: 1fr 1fr auto; gap: 10px }
  .paper-filter .el-button { grid-area: 1 / 3 }
  .state-tabs :deep(.el-tabs__item) { padding-inline: 10px }
}
@container (max-width: 700px) {
  .library-header { flex-wrap: wrap; gap: 6px; padding-bottom: 6px }
  .state-tabs { flex-basis: 100% }
  .library-header .sc-tools { flex: 1; justify-content: space-between }
}
@container (max-width: 530px) {
  .paper-filter { grid-template-columns: 1fr 1fr 1fr auto }
  .paper-filter > :first-child { grid-column: 1 / 4 }
  .paper-filter > :nth-child(2) { grid-column: 1 / -1 }
  .paper-filter > :nth-child(3), .paper-filter > :nth-child(4) { grid-column: span 2 }
  .paper-filter .el-button { grid-area: 1 / 4 }
}
@container (max-width: 440px) {
  .paper-library > .analysis-block { padding-inline: 10px }
  .filter-card { --el-card-padding: 10px }
  .paper-filter { grid-template-columns: 1fr 1fr 1fr 1fr }
  .paper-filter .el-button { padding: 0 }
  .selection-tools { gap: 6px }
}
</style>

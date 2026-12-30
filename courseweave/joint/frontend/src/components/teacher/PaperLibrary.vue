<script setup lang="ts">
import { useListTable, useTableWidth } from '../../composables/useListTable'
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { copyPaper, deletePaper, getPapers, type PaperItem, type PaperStatus } from '../../api/papers'
import { confirmDanger } from '../../utils/confirm'
import { queryKnowledgeIds, matchesKnowledge, chapterTitle } from '../../stores/knowledgeHub'
import { formatClock, hasPublishableKnowledge } from './questionData'
import { paperRow } from './paperEditor'
import ExamPreview from './ExamPreview.vue'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
import ExamPublishDialog from './ExamPublishDialog.vue'

const route = useRoute()
const router = useRouter()
const items = ref<PaperItem[]>([])
const selected = ref<PaperItem[]>([])
const kw = ref('')
const nodes = ref<number[]>([])
const status = ref<PaperStatus | 'REVIEW'>()
const method = ref<string>()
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
const states = { DRAFT:'草稿', READY:'可发布', REVIEW:'待复核', ARCHIVED:'已归档' }

function eligible(row: PaperItem) {
  return row.status === 'READY' && row.hasContentSnapshot && hasPublishableKnowledge(row)
}
function state(row: PaperItem) {
  return row.status === 'READY' && !eligible(row) ? 'REVIEW' : row.status
}
function chapters(row: PaperItem) {
  return [...new Set((row.questions ?? []).map(q => q.catalogNodeId).filter(Boolean))].map(chapterTitle).join('、')
}
const filtered = computed(() => items.value.filter(r =>
  (!status.value || state(r) === status.value) && (!method.value || r.generateType === method.value)
  && r.paperTitle.toLowerCase().includes(kw.value.trim().toLowerCase()) && matchesKnowledge(r.knowledgeNodeIds ?? [], nodes.value)))
const slice = computed(() => filtered.value.slice((page.value - 1) * size.value, page.value * size.value))
watch(() => route.query.knowledgeNodeId, id => { nodes.value = queryKnowledgeIds(id) }, { immediate:true })
watch([kw, status, method, nodes], () => { page.value = 1 })
async function load() {
  loading.value = true
  error.value = false
  try {
    items.value = (await getPapers()).data.sort((a,b) => (b.updatedAt || '').localeCompare(a.updatedAt || '') || b.id - a.id)
    if (preview.value) preview.value = items.value.find(item => item.id === preview.value?.id)
  } catch { error.value = true }
  finally { loading.value = false }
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
const tableWidth = useTableWidth(useListTable(slice))
</script>

<template>
  <section v-loading="loading" class="sc-panel list-stack">
    <div class="paper-filter">
      <label>试卷名称<el-input v-model="kw" clearable placeholder="搜索试卷名称" /></label>
      <label>知识点<KnowledgeTagInput v-model="nodes" compact /></label>
      <label>组卷方式<el-select v-model="method" clearable placeholder="全部方式">
        <el-option v-for="(text,key) in methods" :key="key" :label="text" :value="key" />
      </el-select></label>
      <label>试卷状态<el-select v-model="status" clearable placeholder="全部状态">
        <el-option v-for="(text,key) in states" :key="key" :label="text" :value="key" />
      </el-select></label>
      <el-button @click="kw = ''; status = undefined; method = undefined; nodes = []">重置</el-button>
    </div>
    <header class="sc-head">
      <h2>试卷列表 <small>共 {{ filtered.length }} 份</small></h2>
      <div class="sc-tools">
        <el-button v-if="selected.length" :disabled="selected.some(p => !!p.publicationCount)" @click="remove(selected)">批量删除</el-button>
        <el-button :disabled="!filtered.length" @click="exportPapers">导出{{ selected.length ? '选中' : '试卷' }}</el-button>
      </div>
    </header>
    <el-alert v-if="error" type="error" :closable="false" title="试卷列表加载失败"><el-button link @click="load">重试</el-button></el-alert>
    <el-table ref="listTable" class="list-table" height="100%" scrollbar-always-on :data="slice" row-key="id" empty-text="暂无符合条件的试卷" @selection-change="selected = $event">
      <el-table-column type="selection" width="38" />
      <el-table-column label="试卷名称" :min-width="tableWidth < 640 ? 140 : 185">
        <template #default="{row}">
          <button class="title" @click="preview = row">{{ row.paperTitle }}</button>
          <span class="sc-secondary">#{{ row.id }} · {{ methods[row.generateType] || row.generateType }} · {{ row.durationMinutes }} 分钟</span>
          <span v-if="tableWidth >= 640 && tableWidth < 915" class="sc-secondary">{{ row.questions?.length }} 题 · {{ row.totalScore }} 分</span>
          <span v-if="tableWidth >= 640 && tableWidth < 1030" class="sc-secondary">{{formatClock(row.updatedAt)}}</span>
          <template v-if="tableWidth < 640">
            <span class="sc-secondary">{{ states[state(row)] || '旧版试卷' }} · {{ row.questions?.length }} 题 · {{ row.totalScore }} 分</span>
            <span class="sc-secondary" :title="chapters(row)">{{ row.knowledgeNodeIds?.length || 0 }} 个知识点 · 发布 {{ row.publicationCount || 0 }} 次</span>
            <span class="sc-secondary">{{ formatClock(row.updatedAt) }}</span>
          </template>
        </template>
      </el-table-column>
      <template v-if="tableWidth >= 640">
      <el-table-column v-if="tableWidth >= 915" label="题量 / 总分" width="134" align="center">
        <template #default="{row}">{{ row.questions?.length }} 题 / {{ row.totalScore }} 分</template>
      </el-table-column>
      <el-table-column label="知识点覆盖" min-width="130">
        <template #default="{row}">
          {{ row.knowledgeNodeIds?.length || 0 }} 个
          <span class="sc-secondary chapters" :title="chapters(row)">{{ chapters(row) || '未记录章节' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="88">
        <template #default="{row}"><span :class="{status:eligible(row)}" :title="row.status === 'READY' && !eligible(row) ? '缺少快照或题目不可用，请复制复核' : ''">{{ states[state(row)] || '旧版试卷' }}</span></template>
      </el-table-column>
      <el-table-column label="发布情况" width="106">
        <template #default="{row}"><el-button link type="primary" @click="publication(row,true)">发布记录</el-button>
          <span class="sc-secondary">{{ row.publicationCount ? row.publicationCount+' 次发布' : '尚未发布' }}</span></template>
      </el-table-column>
      <el-table-column v-if="tableWidth >= 1030" label="最近修改" width="116">
        <template #default="{row}"><span :title="'创建于 ' + formatClock(row.createdAt)">{{ formatClock(row.updatedAt) }}</span></template>
      </el-table-column>
      </template>
      <el-table-column label="操作" fixed="right" :width="tableWidth < 800 ? 88 : 232" align="center">
        <template #default="{row}">
          <div v-if="tableWidth < 800" class="compact-actions">
            <el-button link type="primary" @click="preview = row">预览</el-button>
            <el-dropdown trigger="click">
              <el-button link aria-label="更多试卷操作">更多</el-button>
              <template #dropdown><el-dropdown-menu>
                <el-dropdown-item v-if="row.status === 'DRAFT'" @click="edit(row)">编辑草稿</el-dropdown-item>
                <el-dropdown-item v-else :disabled="!eligible(row)" @click="publication(row)">发布考试</el-dropdown-item>
                <el-dropdown-item v-if="tableWidth < 640" @click="publication(row,true)">发布记录</el-dropdown-item>
                <el-dropdown-item @click="copy(row)">复制</el-dropdown-item>
                <el-dropdown-item divided :disabled="!!row.publicationCount" @click="remove([row])">删除</el-dropdown-item>
              </el-dropdown-menu></template>
            </el-dropdown>
          </div>
          <div v-else class="table-actions">
            <el-button link type="primary" @click="preview = row">预览</el-button>
            <el-button v-if="row.status === 'DRAFT'" link type="primary" @click="edit(row)">编辑草稿</el-button>
            <el-button v-else link type="primary" :disabled="!eligible(row)" @click="publication(row)">发布考试</el-button>
            <el-button link type="primary" @click="copy(row)">复制</el-button>
            <el-button link type="danger" :disabled="!!row.publicationCount" @click="remove([row])">删除</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" v-model:page-size="size" :layout="tableWidth < 480 ? 'total,sizes,prev,next' : 'total,sizes,prev,pager,next'" :total="filtered.length" />
    <ExamPreview v-if="preview" :rows="preview.questions.map(q => paperRow(q,q.questionScore))" :title="preview.paperTitle"
      :paper-id="preview.id" :minutes="preview.durationMinutes" :instructions="preview.instructions"
      :publishable="eligible(preview)" @close="preview = undefined" @publish="publication(preview)" />
    <ExamPublishDialog v-model="publish" :paper-id="publishId" :revision="publishRevision" :records="records" @published="load" />
  </section>
</template>

<style scoped>
.compact-actions{display:grid;justify-items:center;gap:10px}
.paper-filter { display:grid; grid-template-columns:1.4fr 1.2fr 1fr 1fr auto; align-items:end; gap:14px; margin-bottom:22px; }
.paper-filter label { display:grid; gap:7px; font-size:13px; color:#526870; min-width:0; }
.title { padding:0; border:none; text-align:left; cursor:pointer; font:inherit; font-weight:600; color:#1c3438; background:none; }
.title:hover,.status { color:#06766b; }
small { color:#60737d; font-size:13px; margin-left:8px; font-weight:400; }
.chapters { white-space:nowrap; text-overflow:ellipsis; overflow:hidden; }
@container (max-width:700px) {
  .paper-filter{grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin-bottom:10px}
  .paper-filter .el-button{justify-self:start}
}
@media(max-height:600px) {
  .paper-filter{gap:8px;margin-bottom:6px}
  .paper-filter label{gap:3px}
  .sc-head{margin-bottom:6px}
  .title{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
  .list-table :deep(.cell){line-height:17px}
  .list-table :deep(td.el-table__cell){padding-block:4px}
}
</style>

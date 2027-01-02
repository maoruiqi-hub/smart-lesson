<script setup lang="ts">
import TablePagination from '../TablePagination.vue'
import KnowledgeTags from '../KnowledgeTags.vue'
import { useListTable } from '../../composables/useListTable'
import { computed, ref, watch } from 'vue'
import { ArrowDown, Check, CopyDocument, EditPen, Plus, Refresh, Search, MoreFilled } from '@element-plus/icons-vue'
import { useRoute } from 'vue-router'
import type { QuestionDto } from '../../api/questions'
import ChapterSelect from './ChapterSelect.vue'
import { matchesKnowledge, queryKnowledgeIds, useCourseKnowledge } from '../../stores/knowledgeHub'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
import { diffLabels, displayType, typeKeys, typeLabels, typeName } from './questionData'
import { stemText } from '../shared/statement'
import QuestionContent from './QuestionContent.vue'
import QuestionMeta from './QuestionMeta.vue'

const props = defineProps<{ questions: QuestionDto[]; compose?: boolean; picked?: number[] }>()
const emit = defineEmits<{
  edit: [q: QuestionDto]; copy: [q: QuestionDto]; delete: [q: QuestionDto]
  exportQuestion: [id: number]
  picked: [q: QuestionDto]; filter: [rows: QuestionDto[]]; selected: [rows: QuestionDto[]]
}>()
const route = useRoute()
const { knowledgeNames, validKnowledge, byId } = useCourseKnowledge()
const query = ref('')
const chapter = ref<number>()
const nodes = ref<number[]>([])
type Kind = typeof typeKeys[number]
const type = ref<Kind | 'all'>()
const more = ref(false)
const reviewing = ref(false)
const difficulty = ref('')
const source = ref('')
const status = ref('')
const match = ref<'all' | 'any' | 'unlinked'>('any')
const size = ref(10)
const page = ref(1)
const selected = ref<QuestionDto[]>([])
const isPicked = (q: QuestionDto) => props.picked?.includes(q.id)
const names = (q: QuestionDto) => knowledgeNames(q.knowledgeNodeIds ?? [])
const usable = (q:QuestionDto) => (!q.status || q.status === 'PUBLISHED') && validKnowledge(q.knowledgeNodeIds ?? []).length > 0
const searchable = computed(() => props.questions.map(q => ({
  q, text: (stemText(q.stem) + ' ' + (q.analysis || '')).toLowerCase(), kind: displayType(q),
})))
function contains(q: QuestionDto, text: string) {
  const term = query.value.trim().toLowerCase()
  if (/^#\d+$/.test(term)) return q.id === Number(term.slice(1))
  return !term || text.includes(term) || !!q.bankCode?.toLowerCase().includes(term)
}
const extraCount = computed(() => [match.value !== 'any', source.value, status.value].filter(Boolean).length)
const groups = computed(() => {
  const result = new Map(typeKeys.map(key => [key, [] as QuestionDto[]]))
  for (const { q, text, kind } of searchable.value) {
    const tags = q.knowledgeNodeIds ?? []
    if (props.compose && !usable(q)) continue
    if (difficulty.value && q.difficulty !== difficulty.value) continue
    if (source.value && (q.bankCode != null) !== (source.value === 'PUBLIC')) continue
    if (status.value && q.status !== status.value) continue
    if (chapter.value && chapter.value !== q.catalogNodeId && !tags.some(id => byId.value.get(id)?.catalogNodeId === chapter.value)) continue
    if (!contains(q, text)) continue
    if (match.value === 'unlinked' ? validKnowledge(tags).length : !matchesKnowledge(tags, nodes.value, match.value)) continue
    result.get(kind)!.push(q)
  }
  return result
})
const all = computed(() => [...groups.value.values()].flat())
const current = computed(() => type.value ?? (query.value.trim() || nodes.value.length
  ? 'all' : typeKeys.find(key => groups.value.get(key)?.length) ?? 'all'))
const filtered = computed(() => {
  if (reviewing.value) return selected.value
  return current.value === 'all' ? all.value : groups.value.get(current.value)!
})
function choose(key: Kind | 'all') {
  reviewing.value = false
  type.value = key
  page.value = 1
}
const slice = computed(() => filtered.value.slice((page.value - 1) * size.value, page.value * size.value))
const selectedOnPage = computed(() => {
  const ids = new Set(selected.value.map(q => q.id))
  return slice.value.filter(q => ids.has(q.id)).length
})
const table = useListTable(page, size, filtered)
function reset() {
  chapter.value = undefined
  nodes.value = []
  clear()
  more.value = false
  type.value = undefined
  difficulty.value = query.value = status.value = source.value = ''
  match.value = 'any'
  page.value = 1
}
function onSelection(value: QuestionDto[]) {
  selected.value = value
  if (!value.length) reviewing.value = false
  emit('selected', value)
}
function clear() { table.value?.clearSelection(); onSelection([]) }
defineExpose({ clear })
watch(() => route.query.knowledgeNodeId, key => { nodes.value = queryKnowledgeIds(key); type.value = undefined }, { immediate:true })
watch(match, value => { if (value === 'unlinked') nodes.value = [] })
// Keep checked rows across type tabs and pages, but clear them when the search scope changes.
watch(groups, () => { page.value = 1; clear() })
watch(reviewing, () => { page.value = 1 })
watch(filtered, rows => emit('filter', rows), { immediate:true })
</script>

<template>
  <section class="question-list list-stack assessment-scope" :class="{ compact: compose }">
    <el-card class="filter-card" shadow="never">
      <slot name="filterHeader" />
      <el-form class="filters" :label-position="compose?'left':'top'" @submit.prevent>
        <el-form-item>
          <el-input v-model="query" :prefix-icon="Search" aria-label="搜索题目" clearable placeholder="题干、解析或 #编号" />
        </el-form-item>
        <el-form-item>
          <ChapterSelect v-model="chapter" aria-label="章节" clearable placeholder="全部章节"/>
        </el-form-item>
        <el-form-item>
          <KnowledgeTagInput v-model="nodes" compact :disabled="match === 'unlinked'" :placeholder="match === 'unlinked' ? '待补充知识点' : undefined"/>
        </el-form-item>
        <el-form-item>
          <el-select v-model="difficulty" aria-label="难度" clearable placeholder="全部难度">
            <el-option v-for="(label, key) in diffLabels" :key="key" :value="key" :label="label"/>
          </el-select>
        </el-form-item>
        <div class="sc-tools">
          <el-button :aria-expanded="more" :type="extraCount ? 'primary' : 'default'" plain @click="more = !more">
            {{ more ? '收起筛选' : '更多筛选' }}{{ extraCount ? ' (' + extraCount + ')' : '' }}
            <el-icon class="el-icon--right" :class="{ rotated: more }"><ArrowDown /></el-icon>
          </el-button>
          <el-button :icon="Refresh" @click="reset">重置</el-button>
        </div>
        <el-form-item v-show="more" label="知识点匹配">
          <el-select v-model="match" aria-label="知识点匹配">
            <el-option label="匹配任一" value="any" /><el-option label="匹配全部" value="all" />
            <el-option v-if="!compose" value="unlinked" label="待补充" />
          </el-select>
        </el-form-item>
        <el-form-item v-show="more" label="来源">
          <el-select v-model="source" aria-label="来源" clearable placeholder="所有来源">
            <el-option label="公共题库" value="PUBLIC" /><el-option label="个人题库" value="PRIVATE" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!compose" v-show="more" label="状态">
          <el-select v-model="status" aria-label="状态" clearable placeholder="全部状态">
            <el-option label="可用" value="PUBLISHED" /><el-option label="已停用" value="DISABLED" />
          </el-select>
        </el-form-item>
      </el-form>
    </el-card>
    <div class="analysis-block list-stack">
      <div v-if="$slots.toolbar" class="sc-head"><slot name="toolbar"/></div>
      <div class="type-bar">
        <el-tabs class="question-groups" :model-value="reviewing ? 'selected' : current" aria-label="按题型查看"
          @tab-click="choose($event.paneName as Kind | 'all')">
          <el-tab-pane v-for="[key, rows] in groups" :key="key" :name="key">
            <template #label><span :data-question-type="key">{{ typeLabels[key] }} <small>{{ rows.length }}</small></span></template>
          </el-tab-pane>
          <el-tab-pane name="all">
            <template #label><span data-question-type="all">全部 <small>{{ all.length }}</small></span></template>
          </el-tab-pane>
        </el-tabs>
        <el-checkbox v-if="slice.length" class="select-page"
          :model-value="selectedOnPage === slice.length" :indeterminate="selectedOnPage > 0 && selectedOnPage < slice.length"
          @change="table?.toggleAllSelection()">全选本页</el-checkbox>
      </div>
      <div v-if="selected.length" class="sc-tools selection-tools">
        <el-button link type="primary" :aria-pressed="reviewing" @click="reviewing = !reviewing">
          {{ reviewing ? '返回列表' : '查看已选' }}（{{ selected.length }}）
        </el-button>
        <slot />
        <el-button link @click="clear">清除</el-button>
      </div>
      <el-table ref="listTable" :data="slice" class="teacher-table bank-table list-table full-questions"
        :show-header="false" height="100%" scrollbar-always-on row-key="id"
        @selection-change="onSelection">
        <template #empty>
          <template v-if="all.length">
            当前题型暂无匹配题目
            <el-button link type="primary" @click="choose('all')">查看全部题型（{{ all.length }}）</el-button>
          </template>
          <template v-else>{{ questions.length ? '没有符合条件的题目' : '题库暂无题目' }}</template>
        </template>
        <el-table-column type="selection" width="38" align="center" reserve-selection />
        <el-table-column label="题目">
          <template #default="{row, $index}">
            <QuestionContent :key="row.id" :data-question-id="row.id" :question="row" :ordinal="(page - 1) * size + $index + 1">
              <template #meta>
                <QuestionMeta :question="row" :score="row.score" score-title="建议分" :title="(row.bankCode || '个人题库') + ' · #' + row.id">
                  <el-tag v-if="row.status === 'DISABLED'" size="small" type="info">已停用</el-tag>
                  <el-tag v-if="reviewing || current === 'all'" size="small">{{ typeName(displayType(row)) }}</el-tag>
                </QuestionMeta>
                <div v-if="compose" class="question-actions">
                  <el-button size="small" plain type="primary" :icon="isPicked(row) ? Check : Plus"
                    :disabled="isPicked(row)" @click="emit('picked', row)">{{ isPicked(row) ? '已加入' : '加入' }}</el-button>
                </div>
                <div v-else class="question-actions">
                  <el-button v-if="row.bankCode == null" plain size="small" type="primary" :icon="EditPen" @click="emit('edit', row)">编辑</el-button>
                  <el-button v-else plain size="small" type="primary" :icon="CopyDocument" title="复制到个人题库" @click="emit('copy', row)">复制</el-button>
                  <el-dropdown trigger="click">
                    <el-button aria-label="更多操作" plain size="small" type="primary" :icon="MoreFilled"/>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item :disabled="row.status !== 'PUBLISHED' || !usable(row)" @click="emit('picked',row)">加入试题篮</el-dropdown-item>
                        <el-dropdown-item @click="emit('exportQuestion',row.id)">导出题目</el-dropdown-item>
                        <el-dropdown-item v-if="row.bankCode == null" @click="emit('copy',row)">复制题目</el-dropdown-item>
                        <el-dropdown-item v-if="row.bankCode == null" divided @click="emit('delete',row)">删除题目</el-dropdown-item>
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </template>
              <template #knowledge>
                <el-tag v-if="!validKnowledge(row.knowledgeNodeIds || []).length" type="warning" size="small">待补充知识点</el-tag>
                <KnowledgeTags v-if="row.knowledgeNodeIds?.length" :items="names(row)" :limit="3" aria-label="知识点"/>
              </template>
            </QuestionContent>
          </template>
        </el-table-column>
      </el-table>
      <TablePagination v-model:current-page="page" v-model:page-size="size" :total="filtered.length" />
    </div>
  </section>
</template>

<style scoped>
.question-list{min-height:0;gap:12px}.filter-card{flex:none}.question-list > .analysis-block{min-height:200px}
.question-list { container-type:inline-size; }
.filter-card { margin-bottom:16px; --el-card-padding:16px; --el-card-border-radius:8px; --el-card-border-color:#dfe7f0; }
.filter-card :deep(.sc-head) { margin-bottom:12px; }
.filters { display:grid; grid-template-columns:minmax(150px,1.5fr) minmax(120px,1.15fr) minmax(128px,1.2fr) minmax(106px,.75fr) auto; gap:14px; align-items:end; }
.filters .el-form-item { min-width:0; margin:0; }
.filters :deep(.el-form-item__label) { margin-bottom:5px; line-height:20px; }
.compact .filters { gap:10px; }
.compact .filters :deep(.el-form-item__label) { display:none; }
.type-bar { display:flex; align-items:flex-start; gap:22px; }
.question-groups { --el-tabs-header-height:40px; min-width:0; flex:1; }
.select-page { flex:none; margin:4px 10px 0 0; }
.question-groups :deep(.el-tabs__header) { margin-bottom:0; }
.selection-tools { margin:10px 0 0; }
.question-groups small { font-size:13px; margin-left:4px; font-weight:400; }
.rotated { transform:rotate(180deg); }
.full-questions :deep(.question-knowledge) { flex-wrap:wrap; align-items:center; }
.bank-table :deep(.cell) { padding: 0 9px; }
.full-questions :deep(td.el-table__cell) { padding-block:16px; vertical-align:top; }
.full-questions :deep(.el-table-column--selection .el-checkbox) { height:27px; }
.full-questions :deep(td:last-child .cell) { padding-right:18px; }
.question-actions { display:flex; flex-wrap:wrap; align-items:center; justify-content:flex-end; gap:8px; margin-top:10px; }
.question-actions .el-dropdown .el-button { padding-inline:7px; }
@media (max-height:800px) {
  .filter-card { --el-card-padding:12px; margin-bottom:10px; }
  .question-groups { --el-tabs-header-height:34px; }
}
@container (max-width:850px) {
  .type-bar { gap:10px; }
  .select-page { margin-right:0; }
  .filters { grid-template-columns: 1fr 1fr auto; gap:10px; }
  .filters > :first-child { grid-column:span 2; }
  .filters .sc-tools { grid-area:1 / 3; }
  .question-groups :deep(.el-tabs__item) { padding:0 10px; }
}
@container (max-width:680px) {
  .question-actions { margin:0; }
  .full-questions :deep(td:last-child .cell) { padding-right:8px; }
}
@container (min-width:500px) and (max-width:850px) {
  .compact .full-questions :deep(td.el-table__cell) { padding-block:12px; }
  .compact .full-questions :deep(.with-meta) {
    grid-template-columns:auto minmax(0,1fr) minmax(180px,30%);
    gap:10px 8px;
    font-size:15px;
  }
  .compact .full-questions :deep(.question-meta) { grid-area:1 / 3; display:block; text-align:right; padding-left:0; }
  .compact .full-questions :deep(.meta-line) { justify-content:flex-end; font-size:13px; gap:4px 8px; }
  .compact .question-actions { margin-top:8px; }
  .compact .full-questions :deep(.question-knowledge) { grid-area:2 / 3; justify-content:flex-end; padding-left:0; }
}
@container (max-width:499px) {
  .filters { grid-template-columns:repeat(2,minmax(0,1fr)); }
  .filters .sc-tools { grid-area:auto; grid-column:span 2; }
}
</style>

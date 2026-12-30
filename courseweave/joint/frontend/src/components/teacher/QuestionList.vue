<script setup lang="ts">
import { useListTable, useTableWidth } from '../../composables/useListTable'
import { computed, ref, watch } from 'vue'
import { Filter, Search } from '@element-plus/icons-vue'
import { useRoute } from 'vue-router'
import type { QuestionDto } from '../../api/questions'
import { teaching } from '../../stores/teaching'
import { chapterTitle, matchesKnowledge, queryKnowledgeIds, useCourseKnowledge } from '../../stores/knowledgeHub'
import KnowledgeTagInput from './KnowledgeTagInput.vue'
import { backendTypes, diffLabels, difficultyName, readQuestionFields, typeKeys, typeLabels, typeName } from './questionData'
import { stemText } from '../shared/statement'
import QuestionRead from './QuestionRead.vue'
import SegmentedControl from '../shared/SegmentedControl.vue'

const props = defineProps<{ questions: QuestionDto[]; compose?: boolean; picked?: number[] }>()
const emit = defineEmits<{
  edit: [q: QuestionDto]; copy: [q: QuestionDto]; delete: [q: QuestionDto]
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
const matchOptions = [
  { id:'any', label:'任一' }, { id:'all', label:'全部' }, { id:'unlinked', label:'待补充' },
] as const
const difficultyOptions = [{ id:'', label:'不限' }, ...Object.entries(diffLabels).map(([id,label])=>({id,label}))]
const size = ref(10)
const page = ref(1)
const active = ref<QuestionDto>()
const selected = ref<QuestionDto[]>([])
const isPicked = (q: QuestionDto) => props.picked?.includes(q.id)
const names = (q: QuestionDto) => knowledgeNames(q.knowledgeNodeIds ?? []).join('、')
const usable = (q:QuestionDto) => (!q.status || q.status === 'PUBLISHED') && validKnowledge(q.knowledgeNodeIds ?? []).length > 0
const displayType = (q: QuestionDto) => backendTypes[readQuestionFields(q).type]
const searchable = computed(() => props.questions.map(q => ({
  q, text: (stemText(q.stem) + ' ' + (q.analysis || '')).toLowerCase(), kind: displayType(q),
})))
function contains(q: QuestionDto, text: string) {
  const term = query.value.trim().toLowerCase()
  if (/^#\d+$/.test(term)) return q.id === Number(term.slice(1))
  return !term || text.includes(term) || !!q.bankCode?.toLowerCase().includes(term)
}
const scopeCount = computed(() => [chapter.value, nodes.value.length].filter(Boolean).length)
const extraCount = computed(() => [match.value !== 'any', source.value, status.value, difficulty.value].filter(Boolean).length)
const groups = computed(() => {
  const result = new Map(typeKeys.map(key => [key, [] as QuestionDto[]]))
  for (const { q, text, kind } of searchable.value) {
    const tags = q.knowledgeNodeIds ?? []
    if (props.compose && !usable(q)) continue
    if (difficulty.value && q.difficulty !== difficulty.value) continue
    if (source.value && Boolean(q.bankCode) !== (source.value === 'PUBLIC')) continue
    if (status.value && q.status !== status.value) continue
    if (chapter.value && chapter.value !== q.catalogNodeId && !tags.some(id => byId.value.get(id)?.catalogNodeId === chapter.value)) continue
    if (!contains(q, text)) continue
    if (match.value === 'unlinked' ? validKnowledge(tags).length : !matchesKnowledge(tags, nodes.value, match.value)) continue
    result.get(kind)!.push(q)
  }
  return result
})
const all = computed(() => [...groups.value.values()].flat())
const typeOptions = computed(() => [
  { id: 'all' as const, label: '全部', count: all.value.length },
  ...Array.from(groups.value, ([id, rows]) => ({ id, label: typeLabels[id], count: rows.length })),
])
const current = computed(() => type.value ?? 'all')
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
const table = useListTable(page, size, filtered)
const tableWidth = useTableWidth(table)
const condensed = computed(() => tableWidth.value < (props.compose ? 530 : 750))
const mergeChapter = computed(() => !props.compose && tableWidth.value < 890)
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
  <section class="question-list list-stack" :class="{ compact: compose }">
    <div class="type-row">
      <slot name="heading" />
      <SegmentedControl class="question-groups" label="按题型查看" variant="bank"
        :model-value="reviewing ? undefined : current" :options="typeOptions" @update:model-value="choose" />
    </div>
    <div class="filters" :class="{ expanded:more }">
      <el-input v-model="query" :prefix-icon="Search" aria-label="搜索题目" clearable placeholder="题干、解析或 #编号" />
      <el-select class="scope-choice" v-model="chapter" aria-label="章节" filterable clearable placeholder="全部章节">
        <el-option v-for="ch in teaching.course?.catalogNodes" :key="ch.id" :label="ch.title" :value="ch.id" />
      </el-select>
      <KnowledgeTagInput class="scope-choice" v-model="nodes" compact :disabled="match === 'unlinked'" :placeholder="match === 'unlinked' ? '待补充知识点' : undefined" />
      <div class="sc-tools">
        <el-button :icon="Filter" :aria-expanded="more" :type="extraCount ? 'primary' : 'default'" plain @click="more = !more">
          {{ more ? '收起筛选' : '更多筛选' }}<span class="advanced-count">{{ extraCount ? ' (' + extraCount + ')' : '' }}</span>
          <span class="all-count">{{ extraCount + scopeCount ? ' (' + (extraCount + scopeCount) + ')' : '' }}</span>
        </el-button>
        <el-button link @click="reset">重置</el-button>
      </div>
    </div>
    <div v-show="more" class="extra-filters">
      <div>难度<SegmentedControl label="难度" variant="panel" v-model="difficulty" :options="difficultyOptions" /></div>
      <div>知识点匹配<SegmentedControl label="知识点匹配" variant="panel" v-model="match"
        :options="compose ? matchOptions.slice(0,2) : matchOptions" /></div>
      <div>来源<SegmentedControl label="来源" variant="panel" v-model="source"
        :options="[{id:'',label:'全部'},{id:'PUBLIC',label:'公共题库'},{id:'PRIVATE',label:'个人题库'}]" /></div>
      <div v-if="!compose">状态<SegmentedControl label="状态" variant="panel" v-model="status"
        :options="[{id:'',label:'全部'},{id:'PUBLISHED',label:'可用'},{id:'DISABLED',label:'已停用'}]" /></div>
    </div>
    <div v-if="selected.length" class="sc-tools selection-tools">
      <el-button link type="primary" :aria-pressed="reviewing" @click="reviewing = !reviewing">
        {{ reviewing ? '返回列表' : '查看已选' }}（{{ selected.length }}）
      </el-button>
      <slot />
      <el-button link @click="clear">清除</el-button>
    </div>
    <el-table ref="listTable" :data="slice" class="bank-table list-table" height="100%" scrollbar-always-on row-key="id"
      @selection-change="onSelection">
      <template #empty>
        <template v-if="all.length">
          当前题型暂无匹配题目
          <el-button link type="primary" @click="choose('all')">查看全部题型（{{ all.length }}）</el-button>
        </template>
        <template v-else>{{ questions.length ? '没有符合条件的题目' : '题库暂无题目' }}</template>
      </template>
      <el-table-column type="selection" width="38" reserve-selection />
      <el-table-column label="题干" :min-width="condensed ? 105 : compose ? 135 : 215">
        <template #default="{row}">
          <button class="stem-link" :title="(row.bankCode || '个人题库') + ' · #' + row.id" :data-question-id="row.id" @click="active = row">
            <span v-if="row.status === 'DISABLED'" class="muted">已停用</span>{{ stemText(row.stem) }}
          </button>
          <span v-if="condensed" class="sc-secondary">{{typeName(displayType(row))}} · {{difficultyName(row.difficulty)}} · {{row.score}} 分</span>
        </template>
      </el-table-column>
      <template v-if="!condensed">
      <el-table-column v-if="reviewing || current === 'all'" label="题型" :width="compose ? 64 : 74">
        <template #default="{row}">{{ typeName(displayType(row)) }}</template>
      </el-table-column>
      <el-table-column label="难度" :width="compose ? 54 : 62" align="center">
        <template #default="{row}">{{ difficultyName(row.difficulty) }}</template>
      </el-table-column>
      <el-table-column v-if="!compose && !mergeChapter" label="章节" min-width="112" show-overflow-tooltip>
        <template #default="{row}">{{ chapterTitle(row.catalogNodeId) }}</template>
      </el-table-column>
      <el-table-column :label="mergeChapter ? '章节 / 知识点' : '知识点'" :min-width="compose ? 102 : 133">
        <template #default="{row}">
          <span v-if="mergeChapter" class="sc-secondary chapter-short" :title="chapterTitle(row.catalogNodeId)">{{ chapterTitle(row.catalogNodeId) }}</span>
          <span v-if="!validKnowledge(row.knowledgeNodeIds || []).length" class="muted">待补充知识点</span>
          <span :title="names(row)" class="tag-names">{{ names(row) }}</span></template>
      </el-table-column>
      <el-table-column prop="score" :label="compose ? '分值' : '建议分'" align="center" :width="compose ? 54 : 74" />
      </template>
      <el-table-column fixed="right" label="操作" :width="compose ? 82 : condensed ? 92 : 146" align="center">
        <template #default="{row}">
          <el-button v-if="compose && row.id" size="small" plain type="primary" :disabled="isPicked(row)" @click="emit('picked', row)">{{ isPicked(row) ? '已加入' : '加入' }}</el-button>
          <template v-else-if="!compose && row.id">
            <el-button v-if="!condensed" link type="primary" @click="active = row">预览</el-button>
            <el-button v-if="!row.bankCode" link type="primary" @click="emit('edit', row)">编辑</el-button>
            <el-button v-else link type="primary" @click="emit('copy', row)">复制</el-button>
            <el-dropdown v-if="!row.bankCode" trigger="click">
              <el-button aria-label="更多操作" link>···</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item @click="emit('copy',row)">复制题目</el-dropdown-item>
                  <el-dropdown-item divided @click="emit('delete',row)">删除题目</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" v-model:page-size="size" :page-sizes="[10,20,50]" :pager-count="5"
      :total="filtered.length" :layout="tableWidth < 480 ? 'total, sizes, prev, next' : 'total, sizes, prev, pager, next'" />
    <el-dialog append-to-body v-if="active" :model-value="true" title="题目详情" class="editor-dialog" width="790px" align-center style="margin-block:auto" @close="active = undefined">
      <div class="meta-line">{{ typeName(displayType(active)) }}　{{ difficultyName(active.difficulty) }}　{{ chapterTitle(active.catalogNodeId) }}</div>
      <QuestionRead :question="active" :points="active.score" answers tags />
      <template #footer>
        <div class="sc-head" style="width:100%">
          <span class="sc-secondary">试卷引用 {{ active.paperCount ?? 0 }} 次　任务引用 {{ active.usageCount ?? 0 }} 次　正确率 {{ active.successRate == null ? '—' : active.successRate + '%' }}</span>
          <div class="sc-tools">
            <el-button @click="active = undefined">关闭</el-button>
            <el-button v-if="compose" type="primary" :disabled="isPicked(active)" @click="emit('picked',active); active = undefined">加入试题篮</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.chapter-short { white-space:nowrap; overflow:hidden; text-overflow:ellipsis }
.question-list { container-type:inline-size; }
.filters { display:grid; grid-template-columns:1.5fr 1fr 1fr auto; gap:12px; margin:16px 0; }
.filters > * { min-width:0; }
.extra-filters { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px 24px; color:#526870; font-size:13px; margin-bottom:12px }
.extra-filters > div { display:grid; grid-template-columns:5.5em minmax(0,1fr); align-items:center; gap:6px }
.extra-filters :deep(.segment-btn) { padding:4px; font-size:13px }
@container(max-width:690px) {
  .extra-filters { grid-template-columns:minmax(0,1fr) }
}
@container(max-width:300px) {
  .extra-filters > div { grid-template-columns:minmax(0,1fr); gap:4px }
}
.selection-tools { margin-bottom:14px; }
.stem-link,.tag-names { text-align:left; display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; overflow-wrap:anywhere; line-height:1.5; }
.stem-link { padding:0; cursor:pointer; border:none; color:#234149; background:none; font:inherit; font-weight:500; }
.stem-link:hover { color:#007663; text-decoration:underline; }
.muted { color:#9c550d; margin-right:6px; }
.meta-line { color:#587178; padding-bottom:12px; border-bottom:1px solid #deebea; margin-bottom:18px; }
.bank-table :deep(.cell) { padding: 0 9px; }
.bank-table :deep(.el-dropdown) { vertical-align:middle; margin-left:10px; }
@media (max-height:800px) {
  .compact .filters { margin:9px 0; }
  .compact .selection-tools, .compact .extra-filters { margin-bottom:8px; }
  .compact .list-table { flex-basis:132px; }
}
@container (max-width:850px) {
  .filters { grid-template-columns: 1fr 1fr auto; gap:10px; }
  .filters > :first-child { grid-column:span 2; }
  .filters .scope-choice { grid-column:span 1 }
  .filters .sc-tools { grid-area:1 / 3; }
}
@container (max-width:600px) {
  .filters { grid-template-columns:repeat(2,minmax(0,1fr)); }
  .filters .sc-tools { grid-area:auto; }
}
.all-count { display:none }
@media (max-height:800px) {
  .compact .filters:not(.expanded) .scope-choice, .compact .advanced-count { display:none }
  .compact .all-count { display:inline }
  .compact .filters:not(.expanded) { grid-template-columns:minmax(0,1fr) auto; gap:6px }
  .compact .filters:not(.expanded) > :first-child, .compact .filters:not(.expanded) .sc-tools { grid-area:auto }
  .compact :deep(td.el-table__cell) { padding-block:5px }
}
@media (max-height:600px), (max-width:760px) {
  .filters:not(.expanded) .scope-choice, .advanced-count { display:none }
  .all-count { display:inline }
  .filters:not(.expanded) { grid-template-columns:minmax(0,1fr) auto; gap:6px; margin:8px 0 }
  .filters:not(.expanded) > :first-child, .filters:not(.expanded) .sc-tools { grid-area:auto }
  .filters .sc-tools { gap:5px }
  .filters .el-button { margin:0; padding-inline:5px }
  .question-list .bank-table { flex-basis:185px }
}
@media (max-height:600px) and (min-width:761px) {
  .question-list .stem-link,.question-list .tag-names { -webkit-line-clamp:1 }
  .question-list :deep(td.el-table__cell){padding-block:3px}
  .compact .type-row { display:flex; flex-direction:row-reverse; align-items:center; gap:12px }
  .compact .question-groups { flex:1; min-width:0 }
  .question-list .bank-table { flex-basis:108px }
  .question-list .filters:not(.expanded) { margin:5px 0 }
  .question-list :deep(.el-table th.el-table__cell) { padding-block:4px }
  .question-list :deep(.el-table td.el-table__cell) { padding-block:5px }
}
</style>

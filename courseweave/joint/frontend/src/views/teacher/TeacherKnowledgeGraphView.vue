<script setup lang="ts">
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'

import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowRight, Expand, Fold, List, Plus, Refresh, Search, Share } from '@element-plus/icons-vue'
import {
  deleteKnowledgeNode, getKnowledgeAssociations, initializeKnowledge, updateKnowledgeNode,
  type KnowledgeAssociations, type KnowledgeNodeRecord as Node, type KnowledgeStatus,
} from '../../api/knowledge'
import { teaching, semesters } from '../../stores/teaching'
import MasteryPanel from '../../components/grades/MasteryPanel.vue'
import { useCourseKnowledge } from '../../stores/knowledgeHub'
import { confirmDanger, confirmPrimary } from '../../utils/confirm'
import LegacyKnowledgeReview from '../../components/teacher/LegacyKnowledgeReview.vue'
import KnowledgeWorld from '../../components/teacher/knowledge/KnowledgeWorld.vue'
import GraphCanvas from '../../components/teacher/knowledge/GraphCanvas.vue'
import GraphImport from '../../components/teaching/GraphImport.vue'
import GraphDraft from '../../components/teacher/knowledge/GraphDraft.vue'
import NodeDetail from '../../components/teacher/knowledge/NodeDetail.vue'
import NodeTable from '../../components/teacher/knowledge/NodeTable.vue'
import NodeEditor from '../../components/teacher/knowledge/NodeEditor.vue'
import RelationEditor from '../../components/teacher/knowledge/RelationEditor.vue'
import { difficulties, groupChapters, relationNames, statusNames, type Relation } from '../../components/teacher/knowledge/graph'

const route = useRoute()
const masteryMode = ref(route.query.view === 'mastery')
// The graph is course-wide. Its report filters stay local to this view.
const reportSemester = ref('')
const reportClass = ref<number>()
const reportClasses = computed(() => teaching.classes.filter(c => c.semester === reportSemester.value))
watch([() => teaching.classId, () => teaching.semester, semesters], () => {
  const current = teaching.classes.find(c => c.id === teaching.classId)
  reportSemester.value = current?.semester || teaching.semester || semesters.value[0] || ''
  reportClass.value = current?.id
}, { immediate: true })
watch(reportSemester, () => {
  if (!reportClasses.value.some(c => c.id === reportClass.value)) reportClass.value = undefined
})
const router = useRouter()
const { nodes, edges, byId, loading, error, refreshKnowledge } = useCourseKnowledge()
const course = computed(() => teaching.course)
const catalog = computed(() => course.value?.catalogNodes ?? [])
type Mode = 'graph' | 'list' | 'globe'
const mode = ref<Mode>(route.query.view === 'globe' ? 'globe' : route.query.view === 'list' ? 'list' : 'graph')
const currentId = ref<number>()
const selected = computed(() => byId.value.get(currentId.value ?? 0))
const detailOpen = ref(false)
const chapterId = ref<number>()
const chapter = computed(() => catalog.value.find(c => c.id === chapterId.value))
const search = ref('')
const difficulty = ref('')
const status = ref<KnowledgeStatus | ''>('CONFIRMED')
const allRelations = Object.keys(relationNames) as Relation[]
const relations = ref([...allRelations])
const page = ref(1)
const collapsed = ref(false)
const expanded = ref(false)
const workspace = ref<HTMLElement>()
const available = ref(window.innerWidth)
const overlayNav = computed(() => available.value <= 980 ||
  (available.value <= 1340 && (mode.value === 'list' || (detailOpen.value && !!selected.value))))
watch(overlayNav, narrow => { collapsed.value = narrow }, { immediate: true })
const opened = ref(new Set<number>())
const editor = ref<{ node?: Node }>()
const manage = ref(false)
const busy = ref(false)
const filtered = computed(() => nodes.value.filter(n =>
  (!difficulty.value || n.difficulty === difficulty.value) && (!status.value || n.status === status.value)))
const groups = computed(() => groupChapters(catalog.value, filtered.value))
const sectionCounts = computed(() => {
  const result = new Map<number, number>()
  for (const n of filtered.value) {
    if (n.catalogNodeId) result.set(n.catalogNodeId, (result.get(n.catalogNodeId) || 0) + 1)
  }
  return result
})
const rows = computed(() => {
  const query = mode.value === 'list' ? search.value.trim().toLowerCase() : ''
  const included = new Set(catalog.value.filter(c => c.id === chapterId.value || c.parentId === chapterId.value).map(c => c.id))
  return filtered.value.filter(node => (!chapter.value || included.has(node.catalogNodeId ?? 0)) && matches(node, query))
})
function matches(node: Node, query: string) {
  return !query || [node.nodeCode, node.nodeName].some(v => v?.toLowerCase().includes(query))
}
function suggestions(value: string, done: (items: Node[]) => void) {
  const query = value.trim().toLowerCase()
  const hits = nodes.value.filter(n => matches(n, query))
  const exact = (n: Node) => Number([n.nodeCode, n.nodeName].some(v => v?.toLowerCase() === query))
  done(hits.sort((a, b) => exact(b) - exact(a)).slice(0, 20))
}
function locate() {
  if (!search.value.trim()) { select(); return }
  suggestions(search.value, hits => {
    if (!hits.length) { ElMessage.info('没有匹配的知识点，请检查名称或编码。'); return }
    select(hits[0])
  })
}
function chooseSuggestion(id: number) {
  const node = byId.value.get(id)
  if (node?.nodeCode && nodes.value.some(n => n.id !== node.id && n.nodeName === node.nodeName)) {
    search.value = node.nodeCode
  }
  select(node)
}
function select(node?: Node) {
  currentId.value = node?.id
  detailOpen.value = !!node && mode.value !== 'globe'
  if (!node) return
  if (mode.value === 'globe' && !rows.value.some(n=>n.id===node.id)) chapterId.value=undefined
  if (mode.value !== 'list') {
    if (difficulty.value && difficulty.value !== node.difficulty) difficulty.value = ''
    if (status.value && status.value !== node.status) status.value = node.status
    if(mode.value==='graph') chapterId.value = node.catalogNodeId ?? undefined
    if (chapter.value?.parentId) opened.value.add(chapter.value.parentId)
  }
}
function changeChapter(id?: number) {
  select()
  search.value = ''
  page.value = 1
  chapterId.value = id
  if (overlayNav.value) collapsed.value = true
}
function changeFilter() {
  select()
  page.value = 1
}
const sphereEdges = computed(()=>edges.value.filter(e=>relations.value.includes(e.relationType as Relation)))
function chooseView(view: Mode | 'mastery') {
  masteryMode.value = view === 'mastery'
  if (view === 'mastery') expanded.value = false
  else switchMode(view)
}
function switchMode(value: Mode) {
  if (mode.value === value) return
  mode.value = value
  if(value==='globe'){chapterId.value=undefined; search.value=selected.value?.nodeName||''}
  page.value = 1
  if (value === 'graph' && selected.value) select(selected.value)
  else detailOpen.value = false
}
function toggleRelation(type: Relation) {
  relations.value = relations.value.includes(type) ? relations.value.filter(t => t !== type) : [...relations.value, type]
}
function reset() {
  status.value = 'CONFIRMED'
  difficulty.value = ''
  relations.value = [...allRelations]
  collapsed.value = false
  changeChapter()
}
async function saved(node: Node) {
  editor.value = undefined
  await refreshKnowledge()
  if (error.value) return
  search.value = ''
  if (status.value && status.value !== node.status) status.value = node.status
  if (difficulty.value && difficulty.value !== node.difficulty) difficulty.value = ''
  if (chapterId.value) chapterId.value = node.catalogNodeId ?? undefined
  if (mode.value !== 'list') select(node)
  else {
    currentId.value = node.id
    page.value = Math.floor(Math.max(0, rows.value.findIndex(n => n.id === node.id)) / 15) + 1
  }
}
function initialize() {
  const target = course.value
  if (!target?.canEdit || busy.value) return
  confirmPrimary('将课程清单中的知识点和关系写入公共图谱，所有教学班共享。已有内容会保留，出现冲突时整批取消。', async () => {
    busy.value = true
    try {
      const { data } = await initializeKnowledge()
      target.knowledgeVersion = data.version
      await refreshKnowledge()
      if (!error.value) ElMessage.success(`已新增 ${data.addedNodes} 个知识点、${data.addedEdges} 条关系`)
    } catch (reason) {
      ElMessage.error(reason instanceof Error ? reason.message : '知识体系初始化失败，请核对课程章节。')
    } finally {
      busy.value = false
    }
  }, '初始化', '初始化 Python 知识体系')
}
function disable(items: Node[]) {
  if (!course.value?.canEdit || busy.value || !items.length) return
  const target = items.length === 1 ? '“' + items[0].nodeName + '”' : '选中的 ' + items.length + ' 个知识点'
  confirmPrimary('确认停用' + target + '吗？历史关联将保留，新增教学内容无法再选择这些知识点。', async () => {
    busy.value = true
    let completed = 0
    try {
      for (const node of items) {
        await updateKnowledgeNode(node.id, { status: 'DISABLED' })
        completed++
        if (node.id === currentId.value) select()
      }
      ElMessage.success('已停用 ' + completed + ' 个知识点')
    } catch {
      if (items.length > 1) ElMessage.warning('批量停用中断，已停用 ' + completed + ' 个知识点。请核对后重试。')
    } finally {
      await refreshKnowledge()
      busy.value = false
    }
  }, '确认停用', '停用知识点')
}
async function remove(node: Node) {
  if (!course.value?.canEdit || busy.value) return
  busy.value = true
  try {
    const { questions, resources, tasks, papers } = (await getKnowledgeAssociations(node.id)).data
    const impact = `当前可见关联有 ${questions.length} 道题目、${resources.length} 个资源、${tasks.length} 个任务和 ${papers.length} 份试卷。`
    if (questions.length || resources.length || tasks.length || papers.length) {
      await ElMessageBox.alert(impact + '为保留历史记录，无法删除已引用的知识点。' + (node.status !== 'DISABLED' ? '可在详情中停用。' : ''),
        '此知识点已被引用', { type: 'warning', confirmButtonText: '知道了' })
      return
    }
    const connections = edges.value.filter(e => [e.sourceNodeId, e.targetNodeId].includes(node.id)).length
    await confirmDanger(impact + `确认删除“${node.nodeName}”并解除 ${connections} 条知识关系吗？`, async () => {
      await deleteKnowledgeNode(node.id)
      select()
      ElMessage.success('知识点已删除')
      await refreshKnowledge()
    }, '删除知识点')
  } catch { /* The API interceptor reports the failure. Never delete if impact could not be verified. */ }
  finally { busy.value = false }
}
async function jump(type: keyof KnowledgeAssociations) {
  const id = currentId.value
  if (!id) return
  await router.replace({ query: {
    view: mode.value, knowledgeNodeId: id, chapter: chapterId.value, q: search.value || undefined,
    difficulty: difficulty.value || undefined, status: status.value || 'ALL', page: page.value,
    relations: relations.value.join(','),
  } })
  const name = type === 'questions' || type === 'papers' ? 'teacher-exams' : 'teacher-' + type
  await router.push({ name, query: { knowledgeNodeId: id, tab: type === 'papers' ? 'papers' : undefined } })
}

function onKey(event: KeyboardEvent) {
  if (event.key === 'Escape' && expanded.value && !document.body.classList.contains('el-popup-parent--hidden')) expanded.value = false
}
let observer: ResizeObserver
onMounted(async () => {
  observer = new ResizeObserver(entries => { available.value = entries[0].contentRect.width })
  if (workspace.value) observer.observe(workspace.value)
  window.addEventListener('keydown', onKey)
  await refreshKnowledge()
  const q = route.query
  const requestedStatus = String(q.status)
  status.value = requestedStatus === 'ALL' ? '' : Object.hasOwn(statusNames, requestedStatus) ? requestedStatus as KnowledgeStatus : 'CONFIRMED'
  if (difficulties.includes(String(q.difficulty))) difficulty.value = String(q.difficulty)
  if (typeof q.relations === 'string') relations.value = allRelations.filter(t => String(q.relations).split(',').includes(t))
  chapterId.value = catalog.value.find(c => c.id === Number(q.chapter))?.id
  page.value = Math.max(1, parseInt(String(q.page)) || 1)
  search.value = String(q.q || q.node || '')
  const requested = byId.value.get(Number(q.knowledgeNodeId))
  if (requested) select(requested)
  else if (q.node) locate()
})
onBeforeUnmount(() => {
  observer.disconnect()
  window.removeEventListener('keydown', onKey)
})
</script>

<template>
  <div class="knowledge-page sc-page" :class="{ expanded }">
    <WorkspaceHeading class="graph-heading" title="知识图谱">
      <div class="sc-tools">
        <el-button v-if="route.query.from==='lesson'" link type="primary"
          @click="router.push({path:'/teacher/assistant',query:{tab:'today',classId:route.query.classId}})">← 返回教学日程</el-button>
        <SegmentedControl class="view-switch" label="知识图谱视图" variant="resource" :model-value="masteryMode ? 'mastery' : mode"
          :options="[
            { id:'graph', label:'图谱', icon:Share }, { id:'globe', label:'3D 知识球' },
            { id:'list', label:'列表', icon:List }, { id:'mastery', label:'掌握情况' },
          ]" @update:model-value="chooseView" />
      </div>
      <div v-if="masteryMode" class="report-scope">
        <label>学期
          <el-select v-model="reportSemester" aria-label="掌握情况学期" placeholder="选择学期">
            <el-option v-for="term in semesters" :key="term" :label="term" :value="term" />
          </el-select>
        </label>
        <label>教学班
          <el-select v-model="reportClass" aria-label="掌握情况教学班" placeholder="选择教学班" clearable>
            <el-option v-for="c in reportClasses" :key="c.id" :label="c.className.replace(/^Python\s*数据分析\s*·\s*/, '') || c.className" :value="c.id" />
          </el-select>
        </label>
      </div>
      <div v-else-if="course?.canEdit" class="sc-tools">
        <LegacyKnowledgeReview :nodes="nodes" />
        <el-button v-if="course.knowledgeVersion == null" :disabled="busy || loading || !!error" @click="initialize">初始化知识体系</el-button>
        <GraphDraft v-if="!nodes.length" /><GraphImport />
        <el-button :disabled="!nodes.length || busy || loading || !!error" @click="manage = true">关系管理</el-button>
        <el-button :icon="Plus" :disabled="!!error || loading || busy" @click="editor = {}">新增知识点</el-button>
      </div>
      <GraphImport v-else-if="course" />
    </WorkspaceHeading>
    <section v-if="masteryMode" class="report">
      <MasteryPanel v-if="reportClass" :class-id="reportClass" initial="graph" graph-only />
      <el-empty v-else description="选择教学班，查看班级或学生掌握情况。" />
    </section>
    <section v-if="course" v-show="!masteryMode" ref="workspace" class="workspace">
      <div class="sc-tools filters">
        <el-button :icon="collapsed ? Expand : Fold" :title="collapsed ? '展开章节目录' : '收起章节目录'"
          class="fold" @click="collapsed = !collapsed">{{ collapsed ? '展开目录' : '章节目录' }}</el-button>
        <div class="graph-search">
          <el-autocomplete v-if="mode !== 'list'" v-model="search" :prefix-icon="Search" placeholder="搜索知识点名称或编码" value-key="nodeName"
            clearable :debounce="60" :fetch-suggestions="suggestions" :trigger-on-focus="false"
            @select="chooseSuggestion($event.id)" @keyup.enter="locate" @clear="select()">
            <template #default="{ item }">
              <span class="search-result">{{ item.nodeName }} <small>{{ item.nodeCode }}</small></span>
            </template>
          </el-autocomplete>
          <el-input v-else v-model="search" :prefix-icon="Search" clearable placeholder="搜索知识点名称或编码" @input="changeFilter" />
        </div>
        <el-select v-model="difficulty" clearable placeholder="全部难度" aria-label="难度筛选" @change="changeFilter">
          <el-option v-for="name in difficulties" :key="name" :value="name" />
        </el-select>
        <el-select v-model="status" placeholder="全部状态" aria-label="状态筛选" @change="changeFilter">
          <el-option value="" label="全部状态" />
          <el-option v-for="(name, key) in statusNames" :key="key" :value="key" :label="name" />
        </el-select>
        <el-button text @click="reset">重置筛选</el-button>
        <el-button class="refresh" text :icon="Refresh" title="刷新图谱" :disabled="loading || busy" @click="refreshKnowledge">刷新</el-button>
        <el-button v-if="expanded && mode === 'list'" @click="expanded = false">退出全屏</el-button>
      </div>
      <div v-loading="loading" class="graph-body" :class="{ 'overlay-nav': overlayNav }">
        <div v-if="error" role="alert" class="empty">{{ error }}，请检查网络后重试。<el-button @click="refreshKnowledge">重试</el-button></div>
        <template v-else>
          <nav v-if="!collapsed" class="chapter-nav" aria-label="课程章节">
            <button :class="{ active: !chapterId }" @click="changeChapter()">全部章节<small>{{ filtered.length }}</small></button>
            <template v-for="group in groups" :key="group.chapter.id">
              <div class="chapter-row">
                <button v-if="group.sections.length" class="disclosure" :aria-expanded="opened.has(group.chapter.id)"
                  :aria-label="(opened.has(group.chapter.id) ? '收起' : '展开') + group.chapter.title + '小节'"
                  :title="opened.has(group.chapter.id) ? '收起小节' : '展开小节'"
                  @click="opened.has(group.chapter.id) ? opened.delete(group.chapter.id) : opened.add(group.chapter.id)">
                  <el-icon><ArrowDown v-if="opened.has(group.chapter.id)" /><ArrowRight v-else /></el-icon>
                </button>
                <button :class="{ active: chapterId === group.chapter.id }" :title="group.chapter.title"
                  :data-chapter-id="group.chapter.id" @click="changeChapter(group.chapter.id)">
                  <span>{{ group.chapter.title }}</span><small>{{ group.count }}</small>
                </button>
              </div>
              <template v-if="opened.has(group.chapter.id)">
                <button v-for="section in group.sections" :key="section.id" class="section" :data-chapter-id="section.id"
                  :class="{ active: chapterId === section.id }" @click="changeChapter(section.id)">
                  <span>{{ section.title }}</span><small>{{ sectionCounts.get(section.id) ?? 0 }}</small>
                </button>
              </template>
            </template>
          </nav>

          <main class="view">
            <NodeTable v-if="mode === 'list'" v-model:page="page" :rows="rows" :selected="currentId" :busy="busy"
              @select="select" @edit="editor = { node: $event }" @disable="disable" />
            <KnowledgeWorld v-else-if="mode==='globe' && rows.length" :nodes="rows" :edges="sphereEdges"
              :selected="currentId" :wide="expanded" @choose="search='';select(byId.get($event))"
              @enter="switchMode('graph')" @expand="expanded=!expanded" @flat="switchMode('graph')" />
            <GraphCanvas v-else-if="rows.length || selected" :groups="groups" :course-name="course.courseName"
              :nodes="selected ? filtered : rows" :edges="edges" :selected="selected" :chapter="chapter?.title"
              :expanded="expanded" :relations="relations" @select="select" @chapter="changeChapter"
              @expand="expanded = !expanded" @reset="reset" @toggle="toggleRelation" />
            <div v-else-if="!loading" class="empty">
              <strong>{{ nodes.length ? '没有匹配的知识点' : '暂无知识点' }}</strong>
              <el-button v-if="nodes.length" @click="reset(); status = ''">查看全部状态</el-button>
              <span v-else>{{ course.canEdit ? '可从上方新增知识点或生成草稿。' : '请联系课程维护教师创建知识点。' }}</span>
              <el-button v-if="expanded" @click="expanded = false">退出全屏</el-button>
            </div>
            <el-button v-if="mode === 'graph' && selected && !detailOpen" class="show-detail" @click="detailOpen = true">展开详情</el-button>
          </main>
          <NodeDetail v-if="selected && detailOpen" :node="selected" :busy="busy" @close="detailOpen = false"
            @select="select" @edit="editor = { node: selected }" @manage="manage = true"
            @disable="disable([selected])" @remove="remove(selected)" @jump="jump" />
        </template>
      </div>
    </section>
    <div v-else class="empty">课程加载失败，请刷新页面。</div>
    <template v-if="course?.canEdit">
      <NodeEditor v-if="editor" :node="editor.node" :chapter-id="chapterId" @saved="saved" @close="editor = undefined" />
      <RelationEditor v-if="manage" :node-id="currentId" @close="manage = false" />
    </template>
  </div>
</template>

<style scoped>
.knowledge-page { --kg-line: #dfe8e8; --nav-width: clamp(232px, 16vw, 272px); height: 100%; min-height: 595px;
  grid-template-rows: auto minmax(0, 1fr); align-content: stretch; gap: 16px }
.knowledge-page { container-type:inline-size }
.graph-heading { justify-content:flex-start; padding:12px 18px }
.graph-heading > :last-child { margin-left:auto }
.graph-heading .view-switch :deep(.segment-btn) { padding-inline:12px }
@container(max-width:1080px) {
  .graph-heading > :last-child { width:100%; margin:0; min-height:32px }
}
@container(max-width:540px) {
  .graph-heading { padding:12px; gap:8px }
  .graph-heading .sc-tools { width:100%; gap:6px }
  .graph-heading .view-switch :deep(.segment-btn) { padding-inline:5px; flex:auto }
  .graph-heading :deep(.el-button) { padding-inline:8px }
  .graph-heading .report-scope { gap:6px }
}
.knowledge-page.expanded { position: fixed; inset: 0; z-index: 100; background: #f5f7f8; padding: 14px !important; gap: 12px; overflow: auto }
.report { overflow:auto; min-width:0; }
.report-scope { display:flex; flex-wrap:wrap; align-items:center; gap:10px 20px; }
.report-scope label { display:flex; align-items:center; gap:10px; font-size:14px; color:#455a60; }
.report-scope .el-select { width:160px; }
.report-scope label:last-child .el-select { width:222px; }
.workspace { background: white; border: 1px solid var(--kg-line); border-radius: 10px; overflow: hidden;
  display: grid; grid-template-rows: auto minmax(0, 1fr); container-type: inline-size }
.filters { border-bottom: 1px solid var(--kg-line); padding: 12px 14px; gap: 10px }
.filters .fold { min-width: 112px }
.graph-search { width: min(32%, 380px); min-width: 220px }
.graph-search :deep(.el-autocomplete) { width: 100% }
.filters .el-select { width: 120px }
.filters .refresh { margin-left: auto }
.search-result { display: flex; align-items: center; gap: 14px; justify-content: space-between }
.search-result small { color: #577278 }
.graph-body { display: flex; overflow: hidden; position: relative }
.view { position: relative; min-width: 0; flex: 1 }
.show-detail { position: absolute; right: 12px; top: 58px }
.chapter-nav { flex: 0 0 var(--nav-width); padding: 8px; border-right: 1px solid var(--kg-line); overflow-y: auto;
  scrollbar-width: thin; scrollbar-color: #bed2d1 transparent }
.chapter-nav button { display: flex; align-items: center; gap: 5px; justify-content: space-between; background: transparent;
  padding: 7px 10px; width: 100%; min-width: 0; min-height: clamp(39px, 5vh, 49px); color: #354f56;
  font-size: 13px; text-align: left; border: 0; border-radius: 6px; line-height: 1.45 }
.chapter-nav button:hover { background: #f2f7f6 }
.chapter-nav button.active { font-weight: 600; color: #076b60; background: #e5f5f1 }
.chapter-nav button:first-child:not(.disclosure) { overflow-wrap: anywhere }
.chapter-nav > button:first-child { font-size: 14px; margin-bottom: 4px }
.chapter-nav small { font-size: 12px; color: #5e7378; padding-left: 4px }
.chapter-nav .active small { color: #076b60 }
.chapter-row { display: flex; align-items: center }
.chapter-nav .disclosure { flex: 0 0 auto; width: 22px; padding: 4px }
.chapter-nav .section { padding-left: 34px }
.node-detail { flex: 0 0 clamp(318px, 22vw, 372px) }
.empty { width: 100%; height: 100%; display: flex; flex-direction: column; align-items: center; justify-content: center;
  gap: 14px; color: #526e74; font-size: 14px }
.empty strong { color: #243f46; font-size: 17px }
.overlay-nav .chapter-nav { position: absolute; inset: 0 auto 0 0; width: min(272px, 92%); z-index: 10; background: white;
  box-shadow: 4px 0 10px #1937340d }
@container (max-width: 1040px) {
  .filters { padding: 10px; gap: 6px }
  .filters .fold { min-width: auto }
  .filters .el-select { width: 110px }
  .node-detail { position: absolute; inset: 0 0 0 auto; width: min(330px, 100%); z-index: 8; box-shadow: -5px 0 15px #19373410 }
}
@media(max-width: 1400px) {
  .knowledge-page { gap: 12px }
  .chapter-nav button { min-height: 37px }
}
@media(max-width:640px){
  .knowledge-page{min-height:740px}
  .filters .graph-search{flex:1;min-width:140px}
  .filters .el-select{width:calc(50% - 4px)}
}
</style>

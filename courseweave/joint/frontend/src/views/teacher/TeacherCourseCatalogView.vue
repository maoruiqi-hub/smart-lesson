<script setup lang="ts">
import DirectoryHeading from '../../components/shared/DirectoryHeading.vue'
import WorkspaceHeading from '../../components/shared/WorkspaceHeading.vue'
import { computed, inject, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { UploadFile, UploadUserFile } from 'element-plus'
import {
  Delete,
  Document,
  Edit,
  FolderOpened,
  Plus,
  Refresh,
  Upload,
} from '@element-plus/icons-vue'
import { generateCourseCatalogDraft, type AiCourseCatalogDraft } from '../../api/courses'
import { linkKnowledgeChapter } from '../../api/knowledge'
import KnowledgeTagInput from '../../components/teacher/KnowledgeTagInput.vue'
import { chapterTitle, useCourseKnowledge } from '../../stores/knowledgeHub'
import { getCourse, saveCatalog } from '../../api/courses'
import { teaching } from '../../stores/teaching'
import { getResources, type CourseResource } from '../../api/resources'
import { getTasks, type LearningTask } from '../../api/tasks'
import { confirmDanger, confirmPrimary } from '../../utils/confirm'

interface CatalogForm {
  title: string
  nodeType: '章' | '节'
  code: string
  parentId: number | null
  published: boolean
}

interface CatalogNode {
  id: number
  parentId: number | null
  courseId: number
  title: string
  nodeType: '章' | '节'
  code: string
  published: boolean
  resources: string[]
  tasks: string[]
  knowledgePoints: string[]

}


const router = useRouter()
const showTeacherToast = inject<(message: string) => void>('showTeacherToast')

const catalogNodes = ref<CatalogNode[]>([])

const courseId = computed(() => teaching.course!.id)
const courseName = computed(() => teaching.course!.courseName)
const canEdit = computed(() => teaching.course!.canEdit)
const currentNodes = computed(() => catalogNodes.value.filter((node) => node.courseId === courseId.value))
const courseResources = ref<CourseResource[]>([])
const courseTasks = ref<LearningTask[]>([])
const { nodes: courseKnowledgeNodes, error: knowledgeError, refreshKnowledge } = useCourseKnowledge()
const rootNodes = computed(() => currentNodes.value.filter((node) => node.parentId === null))
const selectedNodeId = ref<number | null>(null)
const selectedNodeIds = ref<number[]>([])
const catalogDeleting = ref(false)
const catalogSaving = ref(false)
const outlineImporting = ref(false)
const outlinePreview = ref<CatalogNode[]>([])
let outlineController: AbortController | undefined
function cancelOutline() {
  outlineController?.abort()
  outlinePreview.value = []
  selectedOutlineFile.value = null
  selectedOutlineFileName.value = ''
  outlineFileList.value = []
}
const outlineImportDialogVisible = ref(false)
const outlineFileList = ref<UploadUserFile[]>([])
const selectedOutlineFileName = ref('')
const selectedOutlineFile = ref<File | null>(null)
const nodeDialogVisible = ref(false)
const isEditingDetail = ref(false)
const editableTitle = ref('')
const newKnowledgePoint = ref<number[]>([])
const isAddingKnowledgePoint = ref(false)
const nodeForm = reactive<CatalogForm>({
  title: '',
  nodeType: '章',
  code: '',
  parentId: null,
  published: false,
})

const normalizeCatalogNode = (node: Partial<CatalogNode>): CatalogNode => {
  return {
    id: Number(node.id),
    parentId: node.parentId == null ? null : Number(node.parentId),
    courseId: courseId.value,
    title: String(node.title || '未命名节点'),
    nodeType: node.nodeType === '节' ? '节' : '章',
    code: String(node.code || ''),
    published: Boolean(node.published),
    resources: Array.isArray(node.resources) ? node.resources.map(String) : [],
    tasks: Array.isArray(node.tasks) ? node.tasks.map(String) : [],
    knowledgePoints: Array.isArray(node.knowledgePoints) ? node.knowledgePoints.map(String) : [],
  }
}

const loadCatalogNodes = async () => {
  if (!courseId.value) return
  try {
    const [classResult, resourceResult, taskResult] = await Promise.allSettled([
      getCourse(),
      getResources({ page: 1, pageSize: 1000 }),
      getTasks({ page: 1, pageSize: 1000 }),
      refreshKnowledge(),
    ])

    if (classResult.status === 'rejected') throw classResult.reason

    teaching.course = classResult.value.data
    const info = teaching.course
    const storedNodes = Array.isArray(info.catalogNodes)
      ? (info.catalogNodes as Partial<CatalogNode>[]).map(normalizeCatalogNode).filter((node) => Number.isFinite(node.id))
      : []

    courseResources.value = resourceResult.status === 'fulfilled' ? resourceResult.value.data.records : []
    courseTasks.value = taskResult.status === 'fulfilled' ? taskResult.value.data.records : []

    catalogNodes.value = [
      ...catalogNodes.value.filter((node) => node.courseId !== courseId.value),
      ...storedNodes,
    ]
    selectedNodeId.value = currentNodes.value.find((node) => node.id === selectedNodeId.value)?.id ?? currentNodes.value[0]?.id ?? null
  } catch {
    showTeacherToast?.('课程目录加载失败，请刷新重试')
  }
}

const persistCatalogNodes = async () => {
  const draft = currentNodes.value
  const selectedIndex = draft.findIndex(n => n.id === selectedNodeId.value)
  const result = await saveCatalog(teaching.course!.revision, draft.map((n,sortOrder) => ({
    id:n.id,parentId:n.parentId,nodeType:n.nodeType,courseId:courseId.value,title:n.title,
    code:n.code,published:n.published,sortOrder,knowledgePoints:n.id < 0 ? n.knowledgePoints : undefined,
  })))
  teaching.course = result.data
  catalogNodes.value = result.data.catalogNodes.map(normalizeCatalogNode)
  selectedNodeId.value = catalogNodes.value[selectedIndex]?.id ?? null
  await refreshKnowledge()
}

async function move(direction:number) {
  const node=selectedNode.value
  if (!node) return
  const siblings=currentNodes.value.filter(n=>n.parentId === node.parentId)
  const target=siblings[siblings.indexOf(node)+direction]
  if (!target) return
  const before=[...catalogNodes.value]
  const i=before.indexOf(node), j=before.indexOf(target)
  catalogNodes.value[i]=target
  catalogNodes.value[j]=node
  catalogSaving.value=true
  try { await persistCatalogNodes() } catch { catalogNodes.value=before } finally { catalogSaving.value=false }
}

onMounted(loadCatalogNodes)

const selectedNode = computed(() => {
  const fallback = currentNodes.value[0] ?? null
  if (!selectedNodeId.value) return fallback
  return currentNodes.value.find((node) => node.id === selectedNodeId.value) ?? fallback
})

const chapterOptions = computed(() => currentNodes.value.filter((node) => node.nodeType === '章'))
const childNodes = (parentId: number) => currentNodes.value.filter((node) => node.parentId === parentId)

const nextChapterNumber = computed(() => {
  const numbers = rootNodes.value
    .map((node) => Number(node.code.match(/^\d+/)?.[0]))
    .filter((value) => Number.isFinite(value))
  return Math.max(0, ...numbers) + 1
})

const selectedParentChapter = computed(() => chapterOptions.value.find((node) => node.id === nodeForm.parentId))

const nextSectionNumber = computed(() => {
  if (!selectedParentChapter.value) return 1
  const numbers = childNodes(selectedParentChapter.value.id)
    .map((node) => Number(node.code.split('.')[1]))
    .filter((value) => Number.isFinite(value))
  return Math.max(0, ...numbers) + 1
})

const generatedNodeCode = computed(() => {
  if (nodeForm.nodeType === '章') return String(nextChapterNumber.value)
  if (!selectedParentChapter.value) return ''
  const chapterCode = selectedParentChapter.value.code.match(/^\d+/)?.[0] ?? selectedParentChapter.value.code
  return `${chapterCode}.${nextSectionNumber.value}`
})

const chineseNumber = (value: number) => {
  const digits = ['零', '一', '二', '三', '四', '五', '六', '七', '八', '九']
  if (value < 10) return digits[value]
  if (value < 20) return `十${value % 10 ? digits[value % 10] : ''}`
  if (value < 100) return `${digits[Math.floor(value / 10)]}十${value % 10 ? digits[value % 10] : ''}`
  return String(value)
}

const viewingNode = ref(false)
const nodeList = ref<HTMLElement>()
const returnToNodes = ref<HTMLButtonElement>()
function backToNodes() {
  viewingNode.value = false
  nextTick(() => nodeList.value?.querySelector<HTMLButtonElement>('.active')?.focus())
}
const selectNode = (node: CatalogNode) => {
  viewingNode.value = true
  nextTick(() => returnToNodes.value?.focus())
  selectedNodeId.value = node.id
  isEditingDetail.value = false
  newKnowledgePoint.value = []
}

const isNodeSelected = (nodeId: number) => selectedNodeIds.value.includes(nodeId)

const descendantNodes = (nodeId: number) => {
  const result: CatalogNode[] = []
  const queue = currentNodes.value.filter((node) => node.parentId === nodeId)
  while (queue.length) {
    const node = queue.shift()
    if (!node) continue
    result.push(node)
    queue.push(...currentNodes.value.filter((item) => item.parentId === node.id))
  }
  return result
}

const cascadeNodeIds = (nodeId: number) => [nodeId, ...descendantNodes(nodeId).map((node) => node.id)]

const toggleNodeSelection = (nodeId: number, checked: boolean) => {
  const ids = cascadeNodeIds(nodeId)
  selectedNodeIds.value = checked
    ? Array.from(new Set([...selectedNodeIds.value, ...ids]))
    : selectedNodeIds.value.filter((id) => !ids.includes(id))
}

const handleNodeSelectionChange = (nodeId: number, checked: string | number | boolean) => {
  toggleNodeSelection(nodeId, Boolean(checked))
}

let temporaryKey = 0
const nextNodeId = () => --temporaryKey

const uniqueList = (items: string[]) => Array.from(new Set(items.map((item) => item.trim()).filter(Boolean)))

const classLabel = (id?: number | null) => {
  const target = teaching.classes.find(c => c.id === id)
  return target ? ' · ' + target.className + ' · ' + target.semester : ''
}
const resourceLabel = (resource: CourseResource) =>
  (resource.resourceTitle || resource.fileName || '资源 #' + resource.id) + classLabel(resource.classId)
const taskLabel = (task: LearningTask) =>
  (task.taskTitle || '任务 #' + task.id) + classLabel(task.classId)
const nodeIdSet = (nodes: CatalogNode[]) => new Set(nodes.map((node) => node.id))

const selectedDetail = computed(() => {
  if (!selectedNode.value) return null
  const nodes = selectedNode.value.nodeType === '章'
    ? [selectedNode.value, ...descendantNodes(selectedNode.value.id)]
    : [selectedNode.value]
  const ids = nodeIdSet(nodes)
  const linkedResources = courseResources.value
    .filter((resource) => resource.catalogNodeId != null && ids.has(Number(resource.catalogNodeId)))
    .map(resourceLabel)
  const linkedTasks = courseTasks.value
    .filter((task) => task.catalogNodeId != null && ids.has(Number(task.catalogNodeId)))
    .map(taskLabel)
  const linkedKnowledgePoints = courseKnowledgeNodes.value
    .filter(node => node.status === 'CONFIRMED' && node.catalogNodeId != null && ids.has(node.catalogNodeId))


  return {
    ...selectedNode.value,
    published: nodes.every((node) => node.published),
    resources: uniqueList([...nodes.flatMap((node) => node.resources), ...linkedResources]),
    tasks: uniqueList([...nodes.flatMap((node) => node.tasks), ...linkedTasks]),
    knowledgePoints: linkedKnowledgePoints,
  }
})
const resetNodeForm = () => {
  Object.assign(nodeForm, {
    title: '',
    nodeType: '章',
    code: '',
    parentId: null,
    published: false,
  })
}

const openCreateNodeDialog = () => {
  resetNodeForm()
  nodeDialogVisible.value = true
}

const saveNode = async () => {
  const nodeName = nodeForm.title.trim()
  if (!nodeName) {
    showTeacherToast?.('请输入节点名称')
    return
  }
  if (nodeForm.nodeType === '节' && !selectedParentChapter.value) {
    showTeacherToast?.('请选择父级章节')
    return
  }

  const code = generatedNodeCode.value
  const title = nodeForm.nodeType === '章'
    ? `第${code}章 ${nodeName}`
    : `${code} 第${chineseNumber(nextSectionNumber.value)}节 ${nodeName}`

  const newNode: CatalogNode = {
    id: nextNodeId(),
    parentId: nodeForm.nodeType === '章' ? null : nodeForm.parentId,
    courseId: courseId.value,
    title,
    nodeType: nodeForm.nodeType,
    code,
    published: nodeForm.published,
    resources: [],
    tasks: [],
    knowledgePoints: [],
  }
  catalogNodes.value.push(newNode)
  selectedNodeId.value = newNode.id
  catalogSaving.value = true
  try {
    await persistCatalogNodes()
    nodeDialogVisible.value = false
    showTeacherToast?.('章节节点已新增')
  } catch {
    catalogNodes.value = catalogNodes.value.filter((node) => node.id !== newNode.id)
    selectedNodeId.value = currentNodes.value[0]?.id ?? null
    showTeacherToast?.('章节节点保存失败，请重试')
  } finally {
    catalogSaving.value = false
  }
}

const startInlineEdit = () => {
  if (!selectedNode.value) return
  editableTitle.value = selectedNode.value.title
  newKnowledgePoint.value = []
  isEditingDetail.value = true
}

const cancelInlineEdit = () => {
  isEditingDetail.value = false
  editableTitle.value = ''
  newKnowledgePoint.value = []
}

const saveInlineEdit = async () => {
  if (!selectedNode.value) return
  const title = editableTitle.value.trim()
  if (!title) {
    showTeacherToast?.('请输入节点名称')
    return
  }
  const targetNode = selectedNode.value
  const previousTitle = targetNode.title
  targetNode.title = title
  catalogSaving.value = true
  try {
    await persistCatalogNodes()
    isEditingDetail.value = false
    showTeacherToast?.('节点信息已更新')
  } catch {
    targetNode.title = previousTitle
    showTeacherToast?.('节点信息保存失败，请重试')
  } finally {
    catalogSaving.value = false
  }
}

const showKnowledgePointInput = () => {
  newKnowledgePoint.value = []
  isAddingKnowledgePoint.value = true
}

const addKnowledgePoint = async () => {
  const chapter = selectedNode.value
  const point = courseKnowledgeNodes.value.find(n => n.id === newKnowledgePoint.value[0])
  if (!chapter || !point || catalogSaving.value) return
  const source = point.catalogNodeId ? chapterTitle(point.catalogNodeId) : '未归档'
  await confirmPrimary('将“' + point.nodeName + '”从“' + source + '”移至“' + chapter.title + '”？原有题目和资源关联将保留。', async () => {
    catalogSaving.value = true
    try {
      await linkKnowledgeChapter(point.id, chapter.id, point.catalogNodeId)
      newKnowledgePoint.value = []
      isAddingKnowledgePoint.value = false
      await refreshKnowledge()
      showTeacherToast?.(point.status === 'DRAFT' ? '已移动，请在图谱确认草稿' : '知识点已移动')
    } catch {
      showTeacherToast?.('知识点移动失败，请刷新目录重试')
    } finally {
      catalogSaving.value = false
    }
  }, '确认移动', '移动知识点')
}

const toggleSelectedPublishStatus = async () => {
  if (!selectedNode.value) return
  const nextStatus = !selectedDetail.value?.published
  const ids = new Set(cascadeNodeIds(selectedNode.value.id))
  const previousStatuses = new Map(currentNodes.value.map((node) => [node.id, node.published]))
  catalogNodes.value.forEach((node) => {
    if (ids.has(node.id)) node.published = nextStatus
  })
  catalogSaving.value = true
  try {
    await persistCatalogNodes()
    showTeacherToast?.(nextStatus ? '节点已发布' : '已撤销发布')
  } catch {
    catalogNodes.value.forEach((node) => {
      if (previousStatuses.has(node.id)) node.published = previousStatuses.get(node.id) ?? false
    })
    showTeacherToast?.('发布状态保存失败，请重试')
  } finally {
    catalogSaving.value = false
  }
}

const openOutlineImportDialog = () => {
  cancelOutline()
  outlineFileList.value = []
  selectedOutlineFileName.value = ''
  selectedOutlineFile.value = null
  outlineImportDialogVisible.value = true
}

const handleOutlineFileChange = (uploadFile: UploadFile) => {
  outlinePreview.value = []
  selectedOutlineFileName.value = uploadFile.name
  selectedOutlineFile.value = uploadFile.raw ?? null
  outlineFileList.value = [{ name: uploadFile.name, url: '' }]
}

const buildImportedCatalogNodes = (draft: AiCourseCatalogDraft): CatalogNode[] => {
  const codeToId = new Map<string, number>()

  draft.nodes.forEach((node) => {
    codeToId.set(node.code, nextNodeId())
  })

  return draft.nodes.map((node): CatalogNode => ({
    id: codeToId.get(node.code) ?? nextNodeId(),
    parentId: node.parentCode ? (codeToId.get(node.parentCode) ?? null) : null,
    courseId: courseId.value,
    title: node.title,
    nodeType: node.nodeType,
    code: node.code,
    published: false,
    resources: [],
    tasks: [],
    knowledgePoints: uniqueList(node.knowledgePoints ?? []),
  }))
}

const confirmOutlineImport = async () => {
  if (outlineImporting.value) return
  if (!selectedOutlineFile.value || !selectedOutlineFileName.value) {
    showTeacherToast?.('请先选择大纲文件')
    return
  }

  const previousNodes = [...catalogNodes.value]
  outlineImporting.value = true
  try {
    if (!outlinePreview.value.length) {
      outlineController = new AbortController()
      const response = await generateCourseCatalogDraft(courseId.value, selectedOutlineFile.value, outlineController.signal)
      if (outlineController.signal.aborted || !outlineImportDialogVisible.value) return
      outlinePreview.value = buildImportedCatalogNodes(response.data)
      if (!outlinePreview.value.length) showTeacherToast?.('未识别到有效目录，请检查大纲。')
      return
    }
    const importedNodes = outlinePreview.value
    catalogNodes.value.push(...importedNodes)
    selectedNodeId.value = importedNodes[0]?.id ?? null
    await persistCatalogNodes()
    await loadCatalogNodes()
    outlineImportDialogVisible.value = false
    outlineFileList.value = []
    selectedOutlineFile.value = null
    selectedOutlineFileName.value = ''
    showTeacherToast?.(`已识别并导入 ${importedNodes.length} 个目录节点`)
  } catch (error: unknown) {
    catalogNodes.value = previousNodes
    if (outlineController?.signal.aborted) {
      showTeacherToast?.('已取消生成，原有目录未变更。')
      return
    }
    const backendMessage =
      (error as { response?: { data?: { message?: string } } })?.response?.data?.message ||
      (error as { message?: string })?.message ||
      '大纲导入失败，请重试'
    showTeacherToast?.(backendMessage)
  } finally {
    outlineController = undefined
    outlineImporting.value = false
  }
}

const handleBatchPublish = async () => {
  if (!selectedNodeIds.value.length) return
  const ids = collectCascadeIds(selectedNodeIds.value)
  const previousStatuses = new Map(currentNodes.value.map((node) => [node.id, node.published]))
  catalogNodes.value.forEach((node) => {
    if (ids.has(node.id)) node.published = true
  })
  catalogSaving.value = true
  try {
    await persistCatalogNodes()
    showTeacherToast?.(`已发布 ${ids.size} 个节点`)
  } catch {
    catalogNodes.value.forEach((node) => {
      if (previousStatuses.has(node.id)) node.published = previousStatuses.get(node.id) ?? false
    })
    showTeacherToast?.('批量发布失败，请重试')
  } finally {
    catalogSaving.value = false
  }
}

const collectCascadeIds = (nodeIds: number[]) => {
  const ids = new Set(nodeIds)
  let changed = true
  while (changed) {
    changed = false
    catalogNodes.value.forEach((node) => {
      if (node.parentId && ids.has(node.parentId) && !ids.has(node.id)) {
        ids.add(node.id)
        changed = true
      }
    })
  }
  return ids
}

const handleBatchDelete = async () => {
  if (!selectedNodeIds.value.length) return
  const previousNodes = [...catalogNodes.value]
  const previousSelectedIds = [...selectedNodeIds.value]
  const deleteIds = collectCascadeIds(selectedNodeIds.value)
  const deletedSelected = selectedNode.value ? deleteIds.has(selectedNode.value.id) : false
  catalogNodes.value = catalogNodes.value.filter((node) => !deleteIds.has(node.id))
  selectedNodeIds.value = []
  if (deletedSelected) selectedNodeId.value = currentNodes.value[0]?.id ?? null
  catalogDeleting.value = true
  try {
    await persistCatalogNodes()
    showTeacherToast?.(`已删除 ${deleteIds.size} 个节点`)
  } catch {
    catalogNodes.value = previousNodes
    selectedNodeIds.value = previousSelectedIds
    showTeacherToast?.('目录节点删除失败，请重试')
  } finally {
    catalogDeleting.value = false
  }
}

const goBackCourses = () => {
  router.push({ name: 'teacher-courses' })
}

const goCourseHome = () => {
  router.push({ name: 'teacher-courses' })
}
</script>

<template>
  <div class="course-catalog-page">
    <WorkspaceHeading title="课程目录">
      <div class="page-heading">
      <button type="button" class="breadcrumb-link" @click="goBackCourses">课程建设</button>
      <span>/</span>
      <button type="button" class="breadcrumb-title" @click="goCourseHome">{{ courseName }}</button>
      </div>
    </WorkspaceHeading>

    <el-card v-if="canEdit" class="catalog-toolbar-card" shadow="never">
      <div class="catalog-toolbar">
        <el-button type="primary" :icon="Upload" @click="openOutlineImportDialog">从大纲导入</el-button>
        <el-button :icon="Plus" @click="openCreateNodeDialog">新增章节</el-button>
        <el-button :icon="Refresh" :disabled="!selectedNodeIds.length || catalogSaving" :loading="catalogSaving" @click="handleBatchPublish">
          批量发布{{ selectedNodeIds.length ? ` (${selectedNodeIds.length})` : '' }}
        </el-button>
        <el-button
          plain
          type="danger"
          :icon="Delete"
          :disabled="!selectedNodeIds.length || catalogDeleting"
          :loading="catalogDeleting"
          @click="confirmDanger(
            `确认删除选中的 ${selectedNodeIds.length} 个目录节点吗？其子节点也会一起删除。`,
            handleBatchDelete,
            '批量删除目录节点',
          )"
        >
          批量删除{{ selectedNodeIds.length ? ` (${selectedNodeIds.length})` : '' }}
        </el-button>
      </div>
    </el-card>

    <div class="catalog-workspace" :class="{ reading:viewingNode && selectedDetail }">
      <el-card class="catalog-tree-card" shadow="never">
        <DirectoryHeading title="章节" :count="'共 ' + currentNodes.length + ' 个节点'" />
        <div ref="nodeList" class="catalog-tree">
          <section v-for="chapter in rootNodes" :key="chapter.id" class="chapter-group">
            <button
              type="button"
              class="tree-node chapter-node"
              :class="{ active: selectedNode?.id === chapter.id }"
              @click="selectNode(chapter)"
            >
              <span class="node-main">
                <el-checkbox class="node-checkbox" :model-value="isNodeSelected(chapter.id)" @change="handleNodeSelectionChange(chapter.id, $event)" @click.stop />
                <el-icon><FolderOpened /></el-icon>
                <strong>{{ chapter.title }}</strong>
              </span>
              <span class="node-status" :class="chapter.published ? 'published' : 'draft'">
                {{ chapter.published ? '已发布' : '未发布' }}
              </span>
            </button>

            <div class="lesson-list">
              <button
                v-for="lesson in childNodes(chapter.id)"
                :key="lesson.id"
                type="button"
                class="tree-node lesson-node"
                :class="{ active: selectedNode?.id === lesson.id }"
                @click="selectNode(lesson)"
              >
                <span class="node-main">
                  <el-checkbox class="node-checkbox" :model-value="isNodeSelected(lesson.id)" @change="handleNodeSelectionChange(lesson.id, $event)" @click.stop />
                  <el-icon><Document /></el-icon>
                  <span>{{ lesson.title }}</span>
                </span>
                <span class="node-status" :class="lesson.published ? 'published' : 'draft'">
                  {{ lesson.published ? '已发布' : '未发布' }}
                </span>
              </button>
            </div>
          </section>
        </div>
      </el-card>

      <el-card class="catalog-detail-card" shadow="never">
        <template v-if="selectedDetail">
          <button ref="returnToNodes" type="button" class="back-to-nodes" @click="backToNodes">‹ 返回章节列表</button>
          <div class="detail-header">
            <div class="detail-title-area">
              <el-input v-if="isEditingDetail" v-model="editableTitle" class="detail-title-input" />
              <h2 v-else>{{ selectedDetail.title }}</h2>
            </div>
            <div class="detail-actions">
              <template v-if="isEditingDetail">
                <el-button @click="cancelInlineEdit">取消</el-button>
                <el-button type="primary" :loading="catalogSaving" @click="saveInlineEdit">保存</el-button>
              </template>
              <template v-else>
                <el-button v-if="canEdit" :loading="catalogSaving" @click="move(-1)">上移</el-button>
                <el-button v-if="canEdit" :disabled="catalogSaving" @click="move(1)">下移</el-button>
                <el-button v-if="canEdit" :icon="Edit" @click="startInlineEdit">编辑节点</el-button>
                <el-button v-if="canEdit" :type="selectedDetail.published ? 'warning' : 'primary'" :loading="catalogSaving" @click="toggleSelectedPublishStatus">
                  {{ selectedDetail.published ? '撤销发布' : '发布' }}
                </el-button>
              </template>
            </div>
          </div>
          <section class="detail-section">
            <h3>关联资源<span v-if="selectedDetail.resources.length" class="item-count">{{ selectedDetail.resources.length }}</span></h3>
            <div class="tag-list">
              <span v-for="item in selectedDetail.resources" :key="item">{{ item }}</span>
              <span v-if="!selectedDetail.resources.length" class="empty-tag">暂无</span>
            </div>
          </section>
          <section class="detail-section">
            <h3>关联任务<span v-if="selectedDetail.tasks.length" class="item-count">{{ selectedDetail.tasks.length }}</span></h3>
            <div class="tag-list task-list">
              <span v-for="item in selectedDetail.tasks" :key="item">{{ item }}</span>
              <span v-if="!selectedDetail.tasks.length" class="empty-tag">暂无</span>
            </div>
          </section>
          <section class="detail-section">
            <div class="section-title-row">
              <h3>关联知识点<span v-if="selectedDetail.knowledgePoints.length" class="item-count">{{ selectedDetail.knowledgePoints.length }}</span></h3>
              <el-button
                v-if="isEditingDetail && !isAddingKnowledgePoint"
                plain
                type="primary"
                size="small"
                :icon="Plus"
                @click="showKnowledgePointInput"
              >
                添加
              </el-button>
            </div>
            <div v-if="knowledgeError" role="alert">{{ knowledgeError }} <el-button link type="primary" @click="refreshKnowledge">重试</el-button></div>
            <div v-else class="knowledge-list">
              <el-tag
                v-for="item in selectedDetail.knowledgePoints"
                :key="item.id"
                disable-transitions
                :title="chapterTitle(item.catalogNodeId) + ' · ' + item.nodeCode"
              >
                {{ item.nodeName }}
              </el-tag>
              <span v-if="!selectedDetail.knowledgePoints.length && !isEditingDetail" class="empty-tag">暂无</span>
            </div>
            <div v-if="isEditingDetail && isAddingKnowledgePoint" class="knowledge-add-row">
              <KnowledgeTagInput v-model="newKnowledgePoint" :move-to="selectedDetail.id" placeholder="选择其他章节的知识点"
                @created="isAddingKnowledgePoint = false" />
              <el-button size="small" type="primary" :disabled="!newKnowledgePoint.length" :loading="catalogSaving" @click="addKnowledgePoint">移入本章</el-button>
              <el-button size="small" @click="isAddingKnowledgePoint = false">取消</el-button>
            </div>
          </section>
        </template>

        <div v-else class="empty-detail">
          <el-icon><Document /></el-icon>
          <p>暂无章节</p>
        </div>
      </el-card>
    </div>

    <el-dialog v-model="outlineImportDialogVisible" title="从大纲导入" width="560px" align-center :close-on-click-modal="false" :show-close="!outlineImporting" :close-on-press-escape="!outlineImporting" @closed="cancelOutline" class="editor-dialog">
      <div class="catalog-import-panel">
        <template v-if="outlinePreview.length">
          <strong>目录预览 · {{ outlinePreview.length }} 个节点</strong>
          <p>新章节暂不发布，已有目录不变。</p>
          <div style="max-height: 42vh; overflow: auto">
            <div v-for="row in outlinePreview" :key="row.code" :style="{padding: row.parentId ? '6px 22px' : '8px 0'}">
              <b>{{ row.code }}　{{ row.title }}</b>
              <p v-if="row.knowledgePoints?.length">{{ row.knowledgePoints.join(' · ') }}</p>
            </div>
          </div>
        </template>
        <template v-else>
        <el-upload
          v-model:file-list="outlineFileList"
          drag
          :auto-upload="false"
          :limit="1"
          accept=".doc,.docx,.pdf,.txt,.md"
          :on-change="handleOutlineFileChange" :on-remove="cancelOutline" :disabled="outlineImporting"
        >
          <el-icon class="upload-icon"><Upload /></el-icon>
          <div class="el-upload__text">拖放或点击选择大纲文件</div>
          <template #tip>
            <div class="el-upload__tip">支持可提取正文的 Word、PDF、TXT 和 Markdown，最大 6 MB。</div>
          </template>
        </el-upload>
        </template>
      </div>
      <template #footer>
        <el-button :disabled="outlineImporting && outlinePreview.length > 0" @click="cancelOutline(); outlineImportDialogVisible = false">{{ outlineImporting ? '停止生成' : '取消' }}</el-button>
        <el-button type="primary" :loading="outlineImporting" @click="confirmOutlineImport">{{ outlinePreview.length ? "确认追加" : "生成目录" }}</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="nodeDialogVisible"
      title="新增章节"
      width="620px"
      class="editor-dialog"
    >
      <el-form class="editor-stack" label-position="top">
        <el-form-item label="节点名称" required>
          <el-input v-model="nodeForm.title" placeholder="请输入节点名称" />
        </el-form-item>
        <div class="editor-grid">
          <el-form-item label="节点类型" required>
            <el-select v-model="nodeForm.nodeType" placeholder="请选择节点类型">
              <el-option label="章" value="章" />
              <el-option label="节" value="节" />
            </el-select>
          </el-form-item>
          <el-form-item label="父级章节">
            <el-select v-model="nodeForm.parentId" clearable :disabled="nodeForm.nodeType === '章'" placeholder="请选择父级章节">
              <el-option v-for="chapter in chapterOptions" :key="chapter.id" :label="chapter.title" :value="chapter.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="目录编号">
            <el-input :model-value="generatedNodeCode" disabled placeholder="选择父级章节后自动生成" />
          </el-form-item>
          <el-form-item label="发布状态">
            <el-switch v-model="nodeForm.published" active-text="已发布" inactive-text="未发布" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="nodeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="catalogSaving" @click="saveNode">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.course-catalog-page {
  min-height: 100%;
  background: #f5f7f8;
  box-sizing: border-box;
  color: #20363e;
}

.page-heading {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  color: #64748b;
}

.back-to-nodes { display:none }
.course-catalog-page > .lesson-header { margin-bottom:20px }
.breadcrumb-title,.breadcrumb-link,.back-to-nodes {
  margin:0; border:0; padding:0; background:transparent; overflow-wrap:anywhere; color:var(--el-color-primary);
}
.breadcrumb-title,
.breadcrumb-link {
  font-size: 15px;
  font-weight: 500;
  color: #48616a;
  cursor: pointer;
}

.breadcrumb-title:hover,
.breadcrumb-link:hover {
  color: var(--el-color-primary);
}

.catalog-toolbar-card,
.catalog-tree-card,
.catalog-detail-card {
  border: 1px solid #e1ebe9;
  border-radius: 10px;
  box-shadow: none;
}

.catalog-toolbar-card {
  margin-bottom: 20px;
}

.catalog-toolbar-card :deep(.el-card__body) {
  padding: 12px 18px;
}

.catalog-toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
}

.catalog-toolbar :deep(.el-button),
.detail-header :deep(.el-button) {
  height: 36px;
  margin:0;
  border-radius:8px;
  font-weight:500;
}

.catalog-workspace {
  display: grid;
  grid-template-columns: clamp(320px, 38%, 420px) minmax(0, 1fr);
  gap: 20px;
  align-items: stretch;
}

.catalog-tree-card,
.catalog-detail-card {
  height: 100%;
  overflow: hidden;
}

.catalog-tree-card :deep(.el-card__body),
.catalog-detail-card :deep(.el-card__body) {
  padding: 0;
}

.catalog-tree {
  padding: 16px;
}

.chapter-group + .chapter-group {
  margin-top: 4px;
}

.tree-node {
  width: 100%;
  min-height: 44px;
  border: 1px solid transparent;
  border-radius: 6px;
  padding: 0 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: transparent;
  color: #1d2129;
  font: inherit;
  font-size:14px;
  text-align: left;
  cursor: pointer;
}

.lesson-list .tree-node { color:#2955d9 }
.tree-node:hover { background:#f7f8fa }
.tree-node.active {
  color:#005f55;
  background:#def2ed;
}

.chapter-node {
  font-weight: 700;
}

.lesson-list {
  margin: 8px 0 0 22px;
  padding-left: 14px;
  color:#2955d9;
}

.node-main {
  min-width: 0;
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.node-checkbox {
  flex: 0 0 auto;
  height: 18px;
  margin-right: 2px;
}

.node-checkbox :deep(.el-checkbox__label) {
  display: none;
}

.node-main > strong,
.node-main > span {
  min-width: 0;
  padding-block: 6px;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.node-main .el-icon {
  flex: 0 0 auto;
  color: var(--el-color-primary);
}

.node-status {
  flex: 0 0 auto;
  padding: 3px 8px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.node-status.published {
  color: #0f8f7f;
  background: #e7fbf7;
}

.node-status.draft {
  color: #8a6d1d;
  background: #fff7d6;
}

.detail-header {
  min-height: 64px;
  flex-wrap: wrap;
  padding: 20px 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-bottom: 1px solid #edf1f7;
}

.detail-title-area {
  min-width: 0;
  overflow-wrap:anywhere;
  flex: 1 1 260px;
}

.detail-actions {
  flex-wrap:wrap;
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.detail-title-input {
  max-width: 520px;
  margin-top: 6px;
}

.detail-title-input :deep(.el-input__wrapper) {
  min-height: 40px;
  border-radius: 5px;
  box-shadow: 0 0 0 1px #dbe3ee inset;
}

.detail-header h2 {
  margin: 0;
  color: #20363e;
  font-size: 18px;
  line-height: 1.4;
}

.detail-section {
  margin: 0 24px;
  padding: 20px 0;
}

.detail-section + .detail-section {
  border-top: 1px solid #e2eaea;
}

.item-count {
  margin-left: 8px;
  font-size: 14px;
  color: #566b72;
  font-weight: 500;
}

.detail-section h3 {
  margin: 0 0 14px;
  color: #20363e;
  font-size: 16px;
}
.section-title-row {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 10px;
  margin-bottom: 14px;
}

.section-title-row h3 {
  margin: 0;
}

.section-title-row :deep(.el-button) {
  height: 28px;
  padding: 0 10px;
  border-radius: 5px;
}

.tag-list,
.knowledge-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.tag-list span,
.knowledge-list span {
  min-height: 30px;
  padding: 5px 10px;
  border: 1px solid #dbeafe;
  border-radius: 5px;
  background: #f8fbff;
  color: #475569;
  font-size: 13px;
  box-sizing: border-box;
}

.knowledge-list span {
  border-color: #c7ece8;
  background: #f0fdfa;
  color: #0f766e;
  font-weight: 700;
}

.knowledge-list :deep(.el-tag) {
  min-height: 30px;
  padding: 5px 10px;
  border-color: #c7ece8;
  border-radius: 5px;
  background: #f0fdfa;
  color: #0f766e;
  font-size: 13px;
  font-weight: 700;
}

.knowledge-add-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.detail-section .empty-tag {
  padding: 0;
  color: #61747b;
  background: transparent;
  border: none;
  font-weight: 400;
}

.empty-detail {
  min-height: 420px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 12px;
  color: #94a3b8;
}

.empty-detail .el-icon {
  font-size: 42px;
}

.catalog-import-panel {
  padding: 4px 0 2px;
}

.catalog-import-panel strong {
  display: block;
  margin-bottom: 8px;
  color: #20363e;
  font-size: 16px;
}

.catalog-import-panel p {
  margin: 0 0 16px;
  color: #64748b;
  font-size: 14px;
  line-height: 1.7;
}

.catalog-import-panel :deep(.el-upload-dragger) {
  border-radius: 8px;
  background: #f8fbff;
}

.upload-icon {
  margin-bottom: 8px;
  color: var(--el-color-primary);
  font-size: 32px;
}

@media (min-width: 1061px) {
  .course-catalog-page { display:flex; flex-direction:column; height:100%; }
  .catalog-toolbar-card { flex:none; }
  .catalog-workspace { flex:1 0 300px; min-height:0; grid-template-rows:minmax(0, 1fr); }
  .catalog-tree-card :deep(.el-card__body) { height:100%; display:grid; grid-template-rows:auto minmax(0, 1fr); }
  .catalog-detail-card :deep(.el-card__body) { height:100%; overflow:auto; }
  .catalog-tree { overflow:auto; }
  .detail-header { position:sticky; top:0; background:white; z-index:1; }
}
@media (max-width: 1060px) {
  .catalog-workspace { grid-template-columns: minmax(0,1fr); }
  .course-catalog-page { display:flex; flex-direction:column; min-height:0; flex:1 0 460px }
  .catalog-workspace { flex:1; min-height:0; grid-template-rows:minmax(0,1fr) }
  .catalog-workspace.reading .catalog-tree-card,
  .catalog-workspace:not(.reading) .catalog-detail-card { display:none }
  .catalog-tree-card :deep(.el-card__body) { height:100%; display:grid; grid-template-rows:auto minmax(0,1fr) }
  .catalog-tree,.catalog-detail-card :deep(.el-card__body) { overflow:auto }
  .catalog-detail-card :deep(.el-card__body) { height:100% }
  .back-to-nodes { display:block; padding:14px 18px }
  .catalog-toolbar-card { flex:none }
}

@media (max-width: 760px) {

  .page-heading { flex-wrap: wrap; }

  .detail-header,
  .catalog-toolbar {
    align-items: flex-start;
    flex-direction: column;
  }

  .catalog-toolbar :deep(.el-button),
  .detail-header :deep(.el-button) {
    width: 100%;
    justify-content: center;
  }
}

@media(max-width:760px){

 .catalog-toolbar{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
 .catalog-toolbar :deep(.el-button),.detail-header :deep(.el-button){margin:0;padding:8px 4px}
}
@media (max-height:600px) and (min-width:761px) {
  .course-catalog-page { flex:1 0 305px }
  .course-catalog-page > .lesson-header { padding-block:8px; margin-bottom:8px }
  .catalog-toolbar-card { margin-bottom:8px }
  .catalog-toolbar-card :deep(.el-card__body) { padding-block:6px }
  .catalog-toolbar :deep(.el-button) { height:32px }
  .catalog-header { padding-block:9px }
}
</style>

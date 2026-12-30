<script setup lang="ts">
import ListOverview from '../../components/shared/ListOverview.vue'
import ListToolbar from '../../components/shared/ListToolbar.vue'
import SegmentedControl from '../../components/shared/SegmentedControl.vue'
import { useListTable, useTableWidth } from '../../composables/useListTable'
import { computed, inject, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CopyDocument, Download, Plus, Search, Upload, OfficeBuilding, CircleCheck } from '@element-plus/icons-vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import type { UploadUserFile } from 'element-plus'
import {
  archiveClass, createClass, deleteClass, removeClassStudent, updateClass, type TeachingClass,
} from '../../api/classes'
import { getTeachingRoster, type TeacherStudent } from '../../api/teacherStudents'
import { refreshTeaching, semesters, teaching } from '../../stores/teaching'
import { confirmDanger, confirmPrimary } from '../../utils/confirm'
import TeacherCourseClassesView from './TeacherCourseClassesView.vue'

const route = useRoute()
const router = useRouter()
const toast = inject<(text: string) => void>('showTeacherToast')
const busy = ref(false)
const keyword = ref('')
const status = ref('')
const page = ref(1)
const pageSize = ref(10)
const selected = ref<TeachingClass[]>([])
const statuses: Record<string, string> = { OPEN: '开放', ARCHIVED: '已归档', CLOSED: '已关闭' }
const classFilters = [
  { id: '', label: '全部状态' },
  ...Object.entries(statuses).map(([id, label]) => ({ id, label })),
]
const openCount = computed(() => teaching.classes.filter(item => item.status === 'OPEN').length)
const filtered = computed(() => teaching.classes.filter(item =>
  (!status.value || item.status === status.value)
  && item.className.toLowerCase().includes(keyword.value.trim().toLowerCase())
).sort((a, b) => b.id - a.id))
const rows = computed(() => filtered.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
watch([keyword, status, pageSize], () => { page.value = 1 })
watch(filtered, list => { page.value = Math.min(page.value, Math.max(1, Math.ceil(list.length / pageSize.value))) })
const classLabel = (item: TeachingClass) => [item.className, item.semester].join(' · ')
const detailId = ref<number>()
const detail = computed(() => teaching.classes.find(c => c.id === detailId.value))
const showDetails = ref(false)
const addingTo = ref<TeachingClass>()
const editId = ref<number>()
const editing = ref(false)
const form = reactive({ className: '', semester: '', startDate: '', endDate: '' })
function openForm(item?: TeachingClass) {
  editId.value = item?.id
  Object.assign(form, {
    className: item?.className ?? '', semester: item?.semester ?? teaching.semester,
    startDate: item?.startDate || '', endDate: item?.endDate || '',
  })
  editing.value = true
}
watch(() => route.query.action, action => {
  if (action !== 'create') return
  openForm()
  const query = { ...route.query }
  delete query.action
  void router.replace({ query })
}, { immediate: true })

function resetFilters() {
  keyword.value = ''
  status.value = ''
  page.value = 1
}
async function refresh() {
  try {
    await refreshTeaching()
  } catch {
    toast?.('列表刷新失败，请重新加载班级')
  }
}
async function saveClass() {
  if (busy.value) return
  const { startDate, endDate } = form
  const className = form.className.trim()
  const semester = form.semester.trim()
  if (!className || !semester) return toast?.('请填写教学班名称和学期')
  if (startDate && endDate && endDate < startDate) return toast?.('结束日期不能早于开始日期')
  busy.value = true
  try {
    const data = { className, semester, startDate: startDate || undefined, endDate: endDate || undefined }
    editId.value ? await updateClass(editId.value, data) : await createClass(data)
    editing.value = false
    resetFilters()
    toast?.(editId.value ? '教学班已更新' : '教学班已创建')
    await refresh()
  } catch (error) {
    toast?.(error instanceof Error ? error.message : '教学班保存失败，请重试')
  } finally {
    busy.value = false
  }
}
async function copyInvite(item: TeachingClass) {
  try {
    await navigator.clipboard.writeText(item.inviteCode)
    toast?.('已复制班级邀请码')
  } catch {
    toast?.('无法访问剪贴板，请手动复制邀请码')
  }
}
function archive(item: TeachingClass) {
  return confirmPrimary(`归档「${classLabel(item)}」后，学生无法再通过邀请码加入该班。确认归档？`, async () => {
    if (busy.value) return
    busy.value = true
    try {
      await archiveClass(item.id)
      toast?.('教学班已归档')
      await refresh()
    } finally {
      busy.value = false
    }
  }, '归档', '归档教学班')
}
function remove(items: TeachingClass[]) {
  const names = items.map(classLabel).join('、')
  return confirmDanger(`确认删除教学班「${names}」？该班将不再出现在师生列表中。`, async () => {
    if (busy.value) return
    busy.value = true
    try {
      const results = await Promise.allSettled(items.map(item => deleteClass(item.id)))
      const failed = results.filter(result => result.status === 'rejected').length
      toast?.(failed ? `删除 ${items.length - failed} 个教学班，失败 ${failed} 个` : '教学班已删除')
      selected.value = []
      await refresh()
    } finally {
      busy.value = false
    }
  })
}

const members = ref<TeacherStudent[]>([])
const memberPage = ref(1)
const memberKeyword = ref('')
const memberLoading = ref(false)
const memberError = ref(false)
const memberRows = computed(() => members.value.filter(s =>
  [s.name, s.studentNo].some(value => value?.toLowerCase().includes(memberKeyword.value.trim().toLowerCase()))))
watch(memberKeyword, () => { memberPage.value = 1 })
let memberRequest = 0
async function loadMembers() {
  const classId = detailId.value
  if (!classId) return
  const request = ++memberRequest
  members.value = []
  memberError.value = false
  memberLoading.value = true
  try {
    const students = await getTeachingRoster({ classId })
    if (memberRequest === request) members.value = students
  } catch {
    if (memberRequest === request) memberError.value = true
  } finally {
    if (memberRequest === request) memberLoading.value = false
  }
}
function openDetails(item: TeachingClass) {
  detailId.value = item.id
  memberKeyword.value = ''
  memberPage.value = 1
  showDetails.value = true
  void loadMembers()
}
async function refreshMembers() {
  await refresh()
  if (showDetails.value) {
    memberPage.value = 1
    await loadMembers()
  }
}
function removeStudent(student: TeacherStudent) {
  if (!detail.value || student.classId !== detail.value.id) return
  const item = detail.value
  return confirmDanger(`将 ${student.name} 移出「${classLabel(item)}」？`, async () => {
    await removeClassStudent(item.id, student.id)
    toast?.('已移出教学班')
    await refreshMembers()
  }, '移出学生')
}

const buildExcelXml = (columns: string[], rows: Array<Array<string | number>>) => {
  const tableRows = [columns, ...rows]
    .map((row) => `<Row>${row.map((cell) => `<Cell><Data ss:Type="String">${String(cell).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;')}</Data></Cell>`).join('')}</Row>`)
    .join('')
  return `<?xml version="1.0"?><?mso-application progid="Excel.Sheet"?><Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet"><Worksheet ss:Name="班级列表"><Table>${tableRows}</Table></Worksheet></Workbook>`
}
const downloadTextFile = (content: string, filename: string, type: string) => {
  const blob = new Blob([content], { type })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url; link.download = filename
  document.body.appendChild(link); link.click()
  document.body.removeChild(link); URL.revokeObjectURL(url)
}
const parseClassCsvLine = (line: string) => {
  const values: string[] = []
  let current = ''
  let quoted = false
  for (let index = 0; index < line.length; index += 1) {
    const char = line[index]
    if (char === '"' && line[index + 1] === '"') {
      current += '"'
      index += 1
    } else if (char === '"') {
      quoted = !quoted
    } else if (char === ',' && !quoted) {
      values.push(current.trim())
      current = ''
    } else {
      current += char
    }
  }
  values.push(current.trim())
  return values
}

const parseClassTableText = (content: string) => {
  const trimmed = content.replace(/^\uFEFF/, '').trim()
  if (!trimmed) return []
  if (trimmed.startsWith('<?xml') || trimmed.includes('<Workbook')) {
    const documentXml = new DOMParser().parseFromString(trimmed, 'text/xml')
    const rows = Array.from(documentXml.getElementsByTagName('Row'))
    return rows.map((row) => Array.from(row.getElementsByTagName('Data')).map((cell) => cell.textContent?.trim() || ''))
  }
  return trimmed.split(/\r?\n/).map(parseClassCsvLine)
}

const importing = ref(false)
const files = ref<UploadUserFile[]>([])
const columns = ['班级名称', '学期']
const excelType = 'application/vnd.ms-excel;charset=utf-8'
function exportClasses() {
  const data = filtered.value.map(c => [
    c.className, c.semester, statuses[c.status] ?? c.status, c.inviteCode ?? '', c.studentCount ?? '', c.createdAt?.slice(0, 10) ?? '',
  ])
  downloadTextFile(buildExcelXml([...columns, '状态', '邀请码', '人数', '创建时间'], data), '教学班列表.xls', excelType)
}
async function importClasses() {
  const file = files.value[0]?.raw
  if (busy.value || !file) return
  busy.value = true
  try {
    const [header = [], ...data] = parseClassTableText(await file.text())
    const nameIndex = header.indexOf('班级名称')
    const termIndex = header.indexOf('学期')
    if (nameIndex < 0 || termIndex < 0 || !data.length) return toast?.('请使用包含班级名称和学期的模板')
    const pending = data.filter(row => row.some(Boolean)).map(row => ({
      className: row[nameIndex]?.trim() || '', semester: row[termIndex]?.trim() || '',
    }))
    if (!pending.length || pending.some(row => !row.className || !row.semester)) return toast?.('每行都需填写班级名称和学期')
    let success = 0
    for (const item of pending) {
      try {
        await createClass(item)
        success++
      } catch { /* 逐行统计失败数量 */ }
    }
    importing.value = false
    files.value = []
    toast?.(`已导入 ${success} 个教学班，失败 ${pending.length - success} 个`)
    await refresh()
  } catch {
    toast?.('文件读取失败，请检查模板格式')
  } finally {
    busy.value = false
  }
}
const tableWidth = useTableWidth(useListTable(rows))
</script>

<template>
  <div class="sc-page list-page classes-page">
    <ListOverview compact title="班级管理" :stats="[
      { label: '全部教学班', value: teaching.classes.length, icon: OfficeBuilding, tone: 'blue' },
      { label: '开放中', value: openCount, icon: CircleCheck, tone: 'success' },
    ]" />
    <ListToolbar v-model="keyword" placeholder="搜索教学班名称">
      <SegmentedControl v-model="status" label="教学班状态" variant="resource" :options="classFilters" />
    </ListToolbar>
    <section class="sc-panel list-stack list-records">
      <div class="table-toolbar">
        <el-button :icon="Upload" @click="files = []; importing = true">批量导入</el-button>
        <el-button :icon="Download" :disabled="!filtered.length" @click="exportClasses">导出班级</el-button>
        <el-button type="primary" :icon="Plus" @click="openForm()">新建教学班</el-button>
        <el-button @click="resetFilters">重置</el-button>
        <el-button @click="refresh">刷新</el-button>
        <el-button v-if="selected.length" type="danger" plain :disabled="busy" @click="remove([...selected])">删除所选（{{ selected.length }}）</el-button>
        <span v-else class="class-count">共 {{ filtered.length }} 个教学班</span>
      </div>
      <el-table ref="listTable" class="list-table" height="100%" scrollbar-always-on v-loading="busy" :data="rows" row-key="id" empty-text="当前范围暂无教学班" @selection-change="selected = $event">
        <el-table-column type="selection" width="42" />
        <el-table-column :label="tableWidth < 900 ? '教学班 / 学期' : '教学班'" prop="className" min-width="162">
          <template #default="{ row }">{{ row.className }}<span v-if="tableWidth < 900" class="sc-secondary">{{ row.semester }}</span>
            <span v-if="tableWidth < 735" class="sc-secondary">{{statuses[row.status] ?? row.status}} · {{row.studentCount}} 人</span>
            <span v-if="tableWidth < 735 && row.inviteCode" class="sc-secondary">邀请码 {{row.inviteCode}}
              <el-button link :icon="CopyDocument" aria-label="复制邀请码" @click="copyInvite(row)" /></span></template>
        </el-table-column>
        <el-table-column v-if="tableWidth >= 900" label="学期" prop="semester" min-width="140" show-overflow-tooltip />
        <el-table-column v-if="tableWidth >= 735" label="人数" prop="studentCount" width="68" align="center" />
        <el-table-column v-if="tableWidth >= 735" label="邀请码" width="122">
          <template #default="{row}">
            <span>{{ row.inviteCode || '—' }}</span>
            <el-button v-if="row.inviteCode" link :icon="CopyDocument" aria-label="复制邀请码" title="复制邀请码" @click="copyInvite(row)" />
          </template>
        </el-table-column>
        <el-table-column v-if="tableWidth >= 735" label="状态" width="80">
          <template #default="{row}"><el-tag :type="row.status === 'OPEN' ? 'success' : 'info'">{{ statuses[row.status] ?? row.status }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" :width="tableWidth < 735 ? 106 : 251" align="center" fixed="right">
          <template #default="{row}">
            <div v-if="tableWidth < 735" class="class-actions">
              <el-button link type="primary" @click="openDetails(row)">详情</el-button>
              <el-dropdown trigger="click">
                <el-button link aria-label="更多班级操作">更多</el-button>
                <template #dropdown><el-dropdown-menu>
                  <el-dropdown-item @click="openForm(row)">编辑</el-dropdown-item>
                  <el-dropdown-item :disabled="row.status !== 'OPEN'" @click="addingTo=row">添加学生</el-dropdown-item>
                  <el-dropdown-item :disabled="row.status === 'ARCHIVED'" @click="archive(row)">归档</el-dropdown-item>
                  <el-dropdown-item @click="remove([row])">删除</el-dropdown-item>
                </el-dropdown-menu></template>
              </el-dropdown>
            </div>
            <div v-else class="table-actions">
              <el-button link type="primary" @click="openDetails(row)">详情</el-button>
              <el-button link type="primary" @click="openForm(row)">编辑</el-button>
              <el-button link type="primary" :disabled="row.status !== 'OPEN'" @click="addingTo = row">添加学生</el-button>
              <el-button link type="primary" :disabled="row.status === 'ARCHIVED'" @click="archive(row)">归档</el-button>
              <el-button link type="danger" @click="remove([row])">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <el-config-provider :locale="zhCn">
        <el-pagination v-model:current-page="page" v-model:page-size="pageSize" :total="filtered.length"
          :layout="filtered.length > pageSize * 5 ? 'sizes, prev, pager, next, jumper' : 'sizes, prev, pager, next'" :pager-count="5" :page-sizes="[10,20,50]" />
      </el-config-provider>
    </section>

    <el-dialog v-model="editing" class="editor-dialog" :title="editId ? '编辑教学班' : '新建教学班'" width="560px" :close-on-click-modal="false">
      <el-form class="editor-stack" label-position="top" @submit.prevent="saveClass">
        <el-form-item label="教学班名称" required>
          <el-input v-model="form.className" placeholder="请输入教学班名称" maxlength="100" />
        </el-form-item>
        <el-form-item label="学期" required>
          <el-select v-model="form.semester" allow-create filterable default-first-option placeholder="选择学期或输入后按回车">
            <el-option v-for="term in semesters" :key="term" :label="term" :value="term" />
          </el-select>
        </el-form-item>
        <div class="editor-grid">
          <el-form-item label="开始日期"><el-date-picker popper-class="editor-calendar" v-model="form.startDate" value-format="YYYY-MM-DD" :clearable="!editId" placeholder="可选" /></el-form-item>
          <el-form-item label="结束日期"><el-date-picker popper-class="editor-calendar" v-model="form.endDate" value-format="YYYY-MM-DD" :clearable="!editId" placeholder="可选" /></el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button :disabled="busy" @click="editing = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="saveClass">{{ editId ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importing" class="editor-dialog" title="批量导入教学班" width="510px" :close-on-click-modal="false">
      <div class="editor-stack">
        <div class="editor-heading">
          <p class="editor-hint">每行填写班名和学期。</p>
          <el-button :icon="Download" link type="primary" @click="downloadTextFile(buildExcelXml(columns, []), '教学班模板.xls', excelType)">下载导入模板</el-button>
        </div>
        <el-upload v-model:file-list="files" drag :limit="1" accept=".csv,.xls,.xml" :auto-upload="false" :disabled="busy">
          <div>拖放或点击选择文件</div>
          <template #tip><div class="el-upload__tip">支持 Excel XML 模板或 UTF-8 CSV。</div></template>
        </el-upload>
      </div>
      <template #footer>
        <el-button :disabled="busy" @click="importing = false">取消</el-button>
        <el-button type="primary" :loading="busy" :disabled="!files.length" @click="importClasses">确认导入</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="showDetails" title="教学班详情" class="editor-dialog" width="780px">
      <template v-if="detail">
        <div class="class-overview">
          <div><strong>{{detail.className}}</strong><el-tag>{{statuses[detail.status] ?? detail.status}}</el-tag></div>
          <p>{{detail.semester}}　·　{{ detail.startDate || '开课时间未设置' }} 至 {{ detail.endDate || '结课时间未设置' }}</p>
          <div>邀请码 <b>{{detail.inviteCode||'暂无'}}</b><el-button v-if="detail.inviteCode" link type="primary" :icon="CopyDocument" @click="copyInvite(detail)">复制邀请码</el-button></div>
        </div>
        <div class="sc-head member-head">
          <strong>学生名单（{{ detail.studentCount }}）</strong>
          <div class="sc-tools">
            <el-input v-model="memberKeyword" clearable :prefix-icon="Search" placeholder="搜索姓名或学号" style="width:210px" />
            <el-button v-if="detail.status === 'OPEN'" type="primary" @click="addingTo = detail">添加学生</el-button>
          </div>
        </div>
        <el-button v-if="memberError" @click="loadMembers">名单加载失败，点击重试</el-button>
        <el-table v-else v-loading="memberLoading" :data="memberRows.slice((memberPage - 1) * 8, memberPage * 8)" max-height="320" empty-text="暂无符合条件的学生">
          <el-table-column prop="name" label="姓名" min-width="100"/>
          <el-table-column prop="studentNo" label="学号" min-width="130"/>
          <el-table-column prop="major" label="专业" min-width="125" show-overflow-tooltip/>
          <el-table-column prop="email" label="邮箱" min-width="165" show-overflow-tooltip><template #default="{ row }">{{ row.email || '—' }}</template></el-table-column>
          <el-table-column v-if="detail.status === 'OPEN'" label="操作" width="72">
            <template #default="{row}"><el-button type="danger" link @click="removeStudent(row)">移出</el-button></template>
          </el-table-column>
        </el-table>
        <el-pagination v-model:current-page="memberPage" :total="memberRows.length" :page-size="8" hide-on-single-page layout="prev, pager, next" />
      </template>
    </el-dialog>

    <TeacherCourseClassesView v-if="addingTo" :target="addingTo" @close="addingTo = undefined" @changed="refreshMembers" />
  </div>
</template>

<style scoped>
.class-actions { display:grid; justify-items:center; gap:8px }
.classes-page { min-width: 0; }
.class-count { margin-left: auto; color: #64748b; font-size: 14px; }
.member-head { margin: 22px 0 12px; }
.el-pagination { margin-top: 18px; justify-content: flex-end; }
.el-upload { margin-top: 16px; }
.class-overview{background:#f7f8fa;border:1px solid #edf0f5;border-radius:12px;padding:14px 18px;line-height:1.6;color:#355457;overflow-wrap:anywhere}
.class-overview>div{display:flex;align-items:center;gap:12px;flex-wrap:wrap}.class-overview strong{font-size:18px;color:#20363e}.class-overview p{margin:7px 0}.class-overview b{letter-spacing:1px}
@media(max-width:600px){.member-head .sc-tools{width:100%}.member-head .sc-tools .el-input{flex:1;min-width:0}}
</style>

import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus, { ElButton, ElSelect, ElCheckboxGroup, ElInput } from 'element-plus'
import TeacherResourcesView from '../src/views/teacher/TeacherResourcesView.vue'
import TeacherTasksView from '../src/views/teacher/TeacherTasksView.vue'
import KnowledgeTagInput from '../src/components/teacher/KnowledgeTagInput.vue'
import { teaching } from '../src/stores/teaching'
import { authState } from '../src/stores/authStorage'
import { clearKnowledge } from '../src/stores/knowledgeHub'

const request = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }))
const route = vi.hoisted(() => ({ query: {} as Record<string, string> }))
vi.mock('../src/api/request', () => ({ default: request }))
vi.mock('echarts', () => ({}))
vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ replace: vi.fn() }) }))
enableAutoUnmount(afterEach)

const global = { plugins: [ElementPlus], provide: { showTeacherToast: vi.fn() }, stubs: { ElDatePicker: true } }
const records = [
  { id: 2, classId: 20, resourceTitle: '列表课件', resourceType: 'PDF', fileName: '列表.pdf', knowledgeNodeIdsJson: '[13,27]' },
  { id: 8, classId: 20, resourceTitle: '推导式', resourceType: 'PDF', fileName: '推导式.pdf', knowledgeNodeIdsJson: '[27,52]' },
]
const papers = [
  { id: 6, paperTitle: '测验', status: 'READY', revision: 1, hasContentSnapshot: true, hasSnapshot: true, knowledgeNodeIds: [13, 27, 13], questions: [{ knowledgeNodeIds: [13, 27], validKnowledgeNodeIds: [13, 27] }] },
  { id: 9, paperTitle: '综合测验', status: 'READY', revision: 1, hasContentSnapshot: true, hasSnapshot: true, knowledgeNodeIds: [27, 52], questions: [{ knowledgeNodeIds: [27, 52], validKnowledgeNodeIds: [27, 52] }] },
]
beforeEach(() => {
  vi.resetAllMocks()
  clearKnowledge()
  route.query = { knowledgeNodeId: '13' }
  authState.user = { id: 21, username: 'teacher', realName: 'teacher', userType: 'TEACHER',
    email: '', avatarUrl: '', profile: {} }
  teaching.course = {
    id: 28, courseName: 'Python', courseCode: 'P', revision: 1, canEdit: false,
    catalogNodes: [{ id: 101, courseId: 28, title: '基础', nodeType: '章', parentId: null,
      code: 'C', published: true, sortOrder: 1 }],
  }
  teaching.classes = [{ id: 20, teacherId: 21, className: '试验班', semester: '春季', courseInfoJson: '{}',
    startDate: '', endDate: '', status: 'OPEN', inviteCode: '', createdAt: '' }]
  request.get.mockImplementation(async (url: string) => {
    if (url === '/api/knowledge/graph') return { data: {
      nodes: ['列表', '循环', '条件判断'].map((name, i) => ({ id: [13, 27, 52][i], courseId: 28,
        catalogNodeId: 101, status: 'CONFIRMED', nodeName: name })), edges: [], counts: {},
    } }
    if (url === '/api/resources') return { data: { records, total: records.length } }
    if (url === '/api/videos') return { data: [{ id: 2, title: '独立视频', classId: 20, fileName: 'demo.mp4', knowledgeNodeIdsJson: '[13]' }] }
    if (url === '/api/papers') return { data: papers }
    if (url === '/api/tasks') return { data: { records: [
      { id: 1, classId: 20, taskTitle: '试卷关联的任务', taskType: 'EXAM', paperId: 6, knowledgeNodeIdsJson: '[52]' },
      { id: 2, classId: 20, taskTitle: '无关联的任务', taskType: 'HOMEWORK', knowledgeNodeIdsJson: '[]' },
      { id: 3, classId: 20, taskTitle: '视频课', taskType: 'VIDEO', knowledgeNodeIdsJson: '[]' },
      { id: 4, classId: 20, taskTitle: '循环作业', taskType: 'HOMEWORK', knowledgeNodeIdsJson: '[]' },
    ] } }
    if (url.startsWith('/api/tasks/')) return { data: [] }
    throw new Error('Unexpected GET ' + url)
  })
})
it('filters resource and standalone video records sharing a numeric ID and updates only the video', async () => {
  const page = mount(TeacherResourcesView, { global })
  await flushPromises()
  expect(page.text()).toContain('列表课件')
  const headings = page.findAll('th').map(cell => cell.text())
  expect(headings).toContain('教学班')
  expect(headings).toContain('学期')
  const cells = page.find('tbody tr').findAll('td').map(cell => cell.text())
  expect(cells[headings.indexOf('教学班')]).toBe('试验班')
  expect(cells[headings.indexOf('学期')]).toBe('春季')
  expect(page.text()).toContain('独立视频')
  expect(page.text()).not.toContain('推导式.pdf')
  const button = (title: string) => page.findAllComponents(ElButton).find(item => item.text() === title)!
  await button('管理视频知识点').trigger('click')
  await flushPromises()
  const picker = page.findAllComponents(KnowledgeTagInput).find(item => !item.props('compact'))!
  expect(picker.props('modelValue')).toEqual([13])
  picker.vm.$emit('update:modelValue', [13, 52])
  await button('保存').trigger('click')
  await flushPromises()
  expect(request.put).toHaveBeenCalledExactlyOnceWith('/api/videos/2', { knowledgeNodeIds: [13, 52] })
})
it('restores PDF tags and avoids overwriting unchanged associations in a metadata update', async () => {
  const page = mount(TeacherResourcesView, { global })
  await flushPromises()
  const button = (title: string) => page.findAllComponents(ElButton).find(item => item.text() === title)!
  await button('详情').trigger('click')
  await flushPromises()
  await button('编辑').trigger('click')
  const picker = page.findAllComponents(KnowledgeTagInput).find(item => !item.props('compact'))!
  expect(picker.props('modelValue')).toEqual([13, 27])
  page.findAllComponents(ElInput).find(item => item.props('modelValue') === '列表课件')!.vm.$emit('update:modelValue', '新标题')
  await button('保存').trigger('click')
  await flushPromises()
  expect(request.put.mock.calls[0][0]).toBe('/api/resources/2')
  const payload = JSON.parse(JSON.stringify(request.put.mock.calls[0][1]))
  expect(payload.resourceTitle).toBe('新标题')
  expect(payload).not.toHaveProperty('knowledgeNodeIds')
  expect(request.post).not.toHaveBeenCalled()
})
it('filters indirect task links, suggests exam tags and preserves manual choices on paper changes', async () => {
  route.query = { ...route.query, action: 'publish-paper', paperId: '6' }
  const page = mount(TeacherTasksView, { global })
  await flushPromises()
  expect(page.text()).toContain('试卷关联的任务')
  expect(page.text()).not.toContain('无关联的任务')
  const picker = page.findAllComponents(KnowledgeTagInput).find(item => !item.props('compact'))!
  expect(picker.props('modelValue')).toEqual([13, 27])
  picker.vm.$emit('update:modelValue', [13])
  const source = page.findAllComponents(ElSelect).find(item => item.props('placeholder')?.includes('从试卷管理'))!
  source.vm.$emit('update:modelValue', 9)
  await flushPromises()
  expect(picker.props('modelValue')).toEqual([13])
  await page.findAllComponents(ElButton).find(item => item.text() === '追加来源知识点')!.trigger('click')
  expect(picker.props('modelValue')).toEqual([13, 27, 52])
})
it('combines resource tags, then keeps an explicit manual clear', async () => {
  route.query = { action: 'publish' }
  const page = mount(TeacherTasksView, { global })
  await flushPromises()
  await page.findAll('button').find(item => item.text() === '教学资源')!.trigger('click')
  const picker = page.findAllComponents(KnowledgeTagInput).find(item => !item.props('compact'))!
  const resources = page.findAllComponents(ElCheckboxGroup).find(item => item.classes().includes('resource-mini-list'))!
  resources.vm.$emit('update:modelValue', ['2', '8'])
  await flushPromises()
  expect(picker.props('modelValue')).toEqual([13, 27, 52])
  picker.vm.$emit('update:modelValue', [])
  resources.vm.$emit('update:modelValue', ['2'])
  await flushPromises()
  expect(picker.props('modelValue')).toEqual([])
})

it('shows one task type at a time, groups all tasks before paging and counts search matches', async () => {
  route.query = {}
  const page = mount(TeacherTasksView, { global })
  await flushPromises()
  const titles = () => page.findAll('.task-title-cell strong').map(item => item.text())
  const tab = (type: string) => page.get('.task-groups [data-value="' + type + '"]')
  expect(titles()).toEqual(['无关联的任务', '循环作业', '试卷关联的任务', '视频课'])
  await tab('homework').trigger('click')
  expect(titles()).toEqual(['无关联的任务', '循环作业'])
  expect(tab('homework').get('em').text()).toBe('2')
  await tab('exam').trigger('click')
  expect(titles()).toEqual(['试卷关联的任务'])
  await tab('全部').trigger('click')
  expect(titles()).toEqual(['无关联的任务', '循环作业', '试卷关联的任务', '视频课'])
  await page.get('.list-toolbar input[placeholder^="搜索任务"]').setValue('循环作业')
  expect(titles()).toEqual(['循环作业'])
  expect(tab('homework').get('em').text()).toBe('1')
  expect(tab('exam').get('em').text()).toBe('0')
  await tab('video').trigger('click')
  expect(titles()).toEqual([])
  await page.findAllComponents(ElButton).find(item => item.text() === '重置')!.trigger('click')
  expect(titles()).toEqual(['视频课'])
})

it('keeps one shared set of fields while changing the task type and score options', async () => {
  route.query = { action: 'publish' }
  const page = mount(TeacherTasksView, { global })
  await flushPromises()
  const editor = page.get('.task-compose-body')
  const fields = () => editor.findAll('.el-form-item__label').map(item => item.text())
  for (const [type, active] of [
    ['homework', '作业要求'], ['checkin', '签到限时'], ['video', '观看要求'],
    ['exam', '考试限时（分钟）'], ['reading', '完成时长'],
  ]) {
    await editor.get(`[data-value="${type}"]`).trigger('click')
    await flushPromises()
    for (const name of ['任务名称', '开始时间', '目标教学班', '关联知识点', '计分设置', active]) {
      expect(fields().filter(label => label === name)).toHaveLength(1)
    }
    expect(fields().includes('截止时间')).toBe(type !== 'checkin')
    expect(fields().includes('满分')).toBe(type !== 'exam')
    expect(editor.findAll('.knowledge-picker')).toHaveLength(1)
    expect(editor.findAll('.el-upload')).toHaveLength(['reading', 'video', 'homework'].includes(type) ? 1 : 0)
  }
  const toggle = editor.get('[aria-label="计分设置"] .el-switch')
  const counted = fields().includes('成绩构成')
  await toggle.trigger('click')
  expect(fields().includes('成绩构成')).toBe(!counted)
  expect(fields()).toContain('满分')
  expect(request.post).not.toHaveBeenCalled()
  expect(request.put).not.toHaveBeenCalled()
})

it('distinguishes pending and failed task requests from an empty result and retries', async () => {
  route.query = {}
  const api = request.get.getMockImplementation()!
  let reject!: (error: Error) => void
  const pending = new Promise((_, fail) => { reject = fail })
  request.get.mockImplementation((url: string) => url === '/api/tasks' ? pending : api(url))
  const page = mount(TeacherTasksView, { global })
  await flushPromises()
  expect(page.find('[aria-busy="true"]').exists()).toBe(true)
  expect(page.find('.stat-card').exists()).toBe(false)
  reject(new Error('500'))
  await flushPromises()
  expect(page.text()).toContain('任务加载失败')
  expect(page.text()).not.toContain('暂无匹配')
  expect(page.find('.stat-card').exists()).toBe(false)
  request.get.mockImplementation(api)
  await page.findAll('button').find(b => b.text() === '重新加载')!.trigger('click')
  await flushPromises()
  expect(page.text()).toContain('循环作业')
  expect(page.text()).not.toContain('任务加载失败')
})

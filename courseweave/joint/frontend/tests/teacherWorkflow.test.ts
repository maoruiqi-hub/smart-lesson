import { afterEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import TeacherQaView from '../src/views/teacher/TeacherQaView.vue'
import QaHeading from '../src/components/shared/QaHeading.vue'
import AccountSettings from '../src/components/shared/AccountSettings.vue'

const qa = vi.hoisted(() => ({
  getTeacherQaQuestions: vi.fn(),
  getTeacherQaMeetings: vi.fn(),
  getQaQuestionDetail: vi.fn(),
  sendQaMessage: vi.fn(),
  updateQaQuestionStatus: vi.fn(),
  createQaMeeting: vi.fn(),
  deleteQaMeeting: vi.fn(),
}))
vi.mock('../src/api/qa', () => qa)
vi.mock('vue-router', () => ({useRouter: () => ({push:vi.fn(),currentRoute:{value:{query:{}}}})}))
vi.mock('../src/stores/teaching', () => ({
  scopedClasses: {value:[{id:8, className:'一班', semester:'秋'}]},
}))
enableAutoUnmount(afterEach)
afterEach(() => vi.resetAllMocks())
const global = { plugins:[ElementPlus] }

async function mountQa() {
  const questions = [1,2,3].map(id => ({
    id, classId:id === 3 ? 9 : 8, title:'提问 ' + id, status:id === 2 ? 'ANSWERED' : 'OPEN',
  }))
  qa.getTeacherQaQuestions.mockResolvedValue({data:questions})
  qa.getTeacherQaMeetings.mockResolvedValue({data:[]})
  qa.getQaQuestionDetail.mockImplementation(async (id:number) => ({
    data:{question:questions[id-1], messages:[]},
  }))
  const page = mount(TeacherQaView,{global,attachTo:document.body})
  await flushPromises()
  return page
}

it('keeps each reply with its own question and preserves the draft when switching actions', async () => {
  const page = await mountQa()
  expect(page.getComponent(QaHeading).props('stats')).toEqual({open:1, answered:1, scheduled:0})
  const questions = page.findAll('.question-item')
  expect(questions).toHaveLength(2)
  await page.get('.reply-section textarea').setValue('这条只发给第一位学生')
  await page.get('.action-col .segment-btn:last-child').trigger('click')
  expect(page.get('.meeting-section').isVisible()).toBe(true)
  expect(page.get('.complete-btn').isVisible()).toBe(true)
  await questions[1]!.trigger('click')
  await flushPromises()
  expect(page.get<HTMLTextAreaElement>('.reply-section textarea').element.value).toBe('')
  await questions[0]!.trigger('click')
  await flushPromises()
  expect(page.get<HTMLTextAreaElement>('.reply-section textarea').element.value).toBe('这条只发给第一位学生')
  await page.get('.back').trigger('click')
  expect(page.get('.qa-main-grid').classes()).not.toContain('reading')
  expect(qa.sendQaMessage).not.toHaveBeenCalled()
  expect(qa.createQaMeeting).not.toHaveBeenCalled()
})

it('ignores a stale detail after the teacher selects a different question', async () => {
  const page = await mountQa()
  let resolve!: (result:unknown)=>void
  qa.getQaQuestionDetail.mockReturnValueOnce(new Promise(done=>{ resolve=done }))
  const questions = page.findAll('.question-item')
  await questions[1]!.trigger('click')
  await questions[0]!.trigger('click')
  await flushPromises()
  resolve({data:{question:{id:2,title:'迟到的结果',status:'OPEN'},messages:[]}})
  await flushPromises()
  expect(page.get('.detail-title').text()).toBe('提问 1')
})

it.each([true,false])('shares the account form while preserving role fields, teacher=%s',async teacher=>{
  const page = mount(AccountSettings,{global,props:{
    teacher, saving:false, avatarUploading:false,
    classes:[{id:1, className:'班级',inviteCode:'DEMO',status:'OPEN'}],
    profile:{realName:'演示',department:'',school:'',email:'',title:''},
  }})
  expect(page.text()).toContain(teacher?'工号':'学号')
  expect(page.text()).toContain(teacher?'职称':'年级')
  expect(page.text().includes('DEMO')).toBe(teacher)
  expect(page.get<HTMLInputElement>('input[placeholder="请输入邮箱"]').element.disabled).toBe(teacher)
  await page.get('.save-btn').trigger('click')
  expect(page.emitted('save')).toHaveLength(1)
})

it('retains newly typed text while the previous answer is in flight', async () => {
  const page = await mountQa()
  let finish!: ()=>void
  qa.sendQaMessage.mockReturnValueOnce(new Promise<void>(resolve=>{ finish=resolve }))
  const reply = page.get<HTMLTextAreaElement>('.reply-section textarea')
  await reply.setValue('第一条')
  await page.get('.reply-btn').trigger('click')
  await reply.setValue('补充说明')
  finish()
  await flushPromises()
  expect(qa.sendQaMessage).toHaveBeenCalledWith(1,'第一条')
  expect(qa.updateQaQuestionStatus).toHaveBeenCalledWith(1,'ANSWERED')
  expect(page.get<HTMLTextAreaElement>('.reply-section textarea').element.value).toBe('补充说明')
})

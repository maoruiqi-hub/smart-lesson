import { afterEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { battleReport } from './api'
import { getKnowledgePointDetail } from '../../api'
import { reportQuestions, reportSummary, settledReport, settlementActions } from './model'
import BattleReport from './BattleReport.vue'
import StageActions from './StageActions.vue'
import DifficultyPicker from './DifficultyPicker.vue'

vi.mock('./api', () => ({ battleReport: vi.fn() }))
vi.mock('../../api', () => ({ getKnowledgePointDetail: vi.fn() }))
vi.mock('../../utils/authContext', () => ({ getStudentId: () => '7701' }))

afterEach(() => vi.resetAllMocks())

const turn = (index, stem) => ({
  turnIndex: index, kpId: '101', stem, correct: false,
  options: { A: stem + '正确项', B: '干扰项' }, answer: ['B'], correctOptionIds: ['A'],
})
const run = () => ({
  runId: 'r1', courseCode: '1', status: 'active', journey: { difficulty: '' },
  nodes: [{ nodeId: 'n1', status: 'cleared', enemyHp: 30 }],
  battle: {
    phase: 'settled', nodeId: 'n1', evaluationId: 'e1', title: '列表切片', placement: true,
    life: 100, lifeDelta: 0, gold: { base: 10, rush: 0, kill: 0 }, outcome: 'survived',
    answers: [turn(1, '起点'), turn(2, '终点')], correctCount: 0, answeredCount: 2,
  },
})

it('首关答完可选难度，之后进入下一关，失败和复习按实际状态提供退路', () => {
  const r = run()
  expect(settlementActions(r)).toEqual({ action: 'difficulty', label: '下一关', back: '返回地图' })
  expect(reportSummary(r.battle, r).title).toBe('试炼完成')
  expect(reportSummary(r.battle, r).note).toContain('答完即可通过')
  r.battle.outcome = 'failed'
  r.battle.reason = 'abandoned'
  expect(reportSummary(r.battle, r).title).toBe('已撤退')
  expect(settlementActions(r)).toEqual({ action: 'retry', label: '重试本关', back: '返回地图' })
  r.battle = { phase: 'settled', outcome: 'defeated' }
  r.journey.difficulty = 'medium'
  expect(settlementActions(r).action).toBe('advance')
  r.battle.review = true
  expect(settlementActions(r)).toEqual({ action: 'map', label: '返回地图', back: '返回营地' })
  r.battle.phase = 'answering'
  expect(settlementActions(r)).toBeNull()
})

it.each([['completed', '登顶成功', '开启新局'], ['failed', '本局结束', '重新挑战']])(
  '终局 %s 不显示下一关，历史战报不会套用当前局的结果', (status, title, label) => {
    const r = run()
    r.status = status
    expect(settlementActions(r)).toEqual({ action: 'restart', label, back: '返回营地' })
    expect(reportSummary(r.battle, r).title).toBe(title)
    expect(reportSummary(r.battle).note).not.toContain('下一关')
    expect(reportSummary({ outcome: 'defeated' }).title).toBe('挑战记录')
  },
)

it('快照按本次奖励和正式战斗计数，备战与挑战题号独立', () => {
  const r = run()
  r.battle.gold = { base: 10, rush: 0, kill: 5 }
  r.battle.practiceTurns = [{ ...turn(1, '练习'), damageTaken: 6 }]
  Object.assign(r.battle.answers[0], { damageTaken: 4, damageDealt: 12, shieldAbsorbed: 8 })
  const report = settledReport(r)
  expect(report).toMatchObject({ coinsEarned: 15, taken: 4, dealt: 12, absorbed: 8 })
  expect(reportQuestions(report).flatMap(g => g.questions.map(q => q.key))).toEqual(['practice-1', 'battle-1', 'battle-2'])
  r.battle.phase = 'map'
  expect(settledReport(r)).toBeNull()
})

it('即使战报网络请求失败，最后一题也可直接查看，切换题号同步更新本题提示', async () => {
  const r = run()
  battleReport.mockRejectedValue(new Error('offline'))
  getKnowledgePointDetail.mockResolvedValue({ data: { code: 200, data: { courseCode: '2', description: '其他课程' } } })
  const proceed = vi.fn()
  const original = HTMLDialogElement.prototype.showModal
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  const wrapper = mount(BattleReport, {
    props: { run: r, evaluationId: 'e1', currentRun: r },
    slots: { default: () => h(StageActions, { flow: settlementActions(r), onProceed: proceed }) },
  })
  try {
    expect(wrapper.get('h1').text()).toBe('试炼完成')
    await flushPromises()
    expect(wrapper.text()).not.toContain('其他课程')
    await wrapper.findAll('.turns button')[1].trigger('click')
    expect(wrapper.get('.question h3').text()).toContain('终点')
    expect(wrapper.get('.review-advice').text()).toContain('终点正确项')
    await wrapper.get('button.index').trigger('click')
    expect(wrapper.get('.review-advice').text()).toContain('起点正确项')
    await wrapper.get('dialog').trigger('close')
    await wrapper.get('button.continue').trigger('click')
    expect(proceed).toHaveBeenCalledOnce()
  } finally {
    wrapper.unmount()
    if (original) HTMLDialogElement.prototype.showModal = original
    else delete HTMLDialogElement.prototype.showModal
  }
})

it('难度选择隐藏关数和路线规则，切换时不能选择当前或已超过进度的难度', async () => {
  const options = [{ key: 'easy', total: 5 }, { key: 'medium', total: 8 }, { key: 'hard', total: 11 }]
  const wrapper = mount(DifficultyPicker, { props: { journey: { options, difficulty: '' }, cleared: 1 } })
  expect(wrapper.text()).not.toMatch(/\d|预设|随机|固定/)
  expect(wrapper.findAll('button:enabled')).toHaveLength(3)
  await wrapper.setProps({ journey: { options, difficulty: 'medium' }, cleared: 5 })
  expect(wrapper.findAll('button:enabled')).toHaveLength(1)
  await wrapper.get('button:enabled').trigger('click')
  expect(wrapper.emitted('choose')).toEqual([['hard']])
  await wrapper.setProps({ busy: true })
  expect(wrapper.find('button:enabled').exists()).toBe(false)
  wrapper.unmount()
})

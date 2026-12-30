import { describe, it, expect, vi, beforeEach } from 'vitest'
import { ref } from 'vue'

vi.mock('../api', () => ({
  getGuideHome: vi.fn(),
  getGuideGrades: vi.fn(),
  getGuideRecommendation: vi.fn(),
  getLatestTowerRun: vi.fn(),
  postGuideFeedback: vi.fn(),
  refreshGuide: vi.fn()
}))

import {
  getGuideHome,
  getGuideGrades,
  getGuideRecommendation,
  getLatestTowerRun,
  postGuideFeedback,
  refreshGuide
} from '../api'
import { useGuideData } from '../useGuideData'

const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((res, rej) => { resolve = res; reject = rej })
  return { promise, resolve, reject }
}

const homeResponse = (overrides = {}) => ({
  data: {
    code: 200,
    data: {
      progress: { mastered: 1, total: 3, evidenced: 2 },
      taskCounts: { done: 2, total: 3 },
      trend: [],
      urgentTasks: [],
      focus: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'mock', steps: [] },
      version: { key: 'e12|v9|g1|f0' },
      ...overrides
    }
  }
})

const okRun = { data: { code: 200, data: { runId: 'R7', status: 'active', currentNodeId: 'N4', nodes: [] } } }

describe('useGuideData', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getLatestTowerRun.mockResolvedValue(okRun)
  })

  it('Promise.allSettled：闯关失败不影响首页数据', async () => {
    getGuideHome.mockResolvedValue(homeResponse())
    getLatestTowerRun.mockRejectedValue(new Error('run down'))
    const guide = useGuideData(ref('7701'), ref('1'))
    await guide.loadHome()
    expect(guide.home.value.focus.kpId).toBe('102')
    expect(guide.homeError.value).toBe('')
    expect(guide.latestRun.value).toBeNull()
    expect(guide.latestRunError.value).toBe('闯关进度暂未获取')
  })

  it('断网、超时和未知错误都给学生可读的提示', async () => {
    getGuideHome.mockRejectedValueOnce({ code: 'ERR_NETWORK', message: 'Network Error' })
    getGuideGrades.mockRejectedValueOnce({ code: 'ECONNABORTED' }).mockRejectedValueOnce(new Error('invalid payload'))
    const guide = useGuideData(ref('7701'), ref('1'))
    await guide.loadHome()
    expect(guide.homeError.value).toContain('网络连接中断')
    await guide.loadGrades()
    expect(guide.gradesError.value).toContain('连接超时')
    await guide.loadGrades()
    expect(guide.gradesError.value).toBe('暂时读不到成绩，请稍后重试。')
  })

  it('首页失败不影响闯关数据，且不会把空数据当 0', async () => {
    getGuideHome.mockResolvedValue({ data: { code: 503, msg: '学习数据暂不可用' } })
    const guide = useGuideData(ref('7701'), ref('1'))
    await guide.loadHome()
    expect(guide.home.value).toBeNull()
    expect(guide.homeError.value).toBe('学习数据暂不可用')
    expect(guide.latestRun.value.runId).toBe('R7')
  })

  it('切课后忽略旧课程迟到的响应', async () => {
    const course = ref('1')
    const first = deferred()
    const second = deferred()
    getGuideHome.mockImplementationOnce(() => first.promise).mockImplementationOnce(() => second.promise)
    const guide = useGuideData(ref('7701'), course)
    const p1 = guide.loadHome()
    course.value = '2'
    const p2 = guide.loadHome()

    second.resolve(homeResponse({ courseCode: '2', focus: { recId: 'rec-2', kpId: '103', source: 'rule', steps: [] } }))
    await p2
    expect(guide.home.value.courseCode).toBe('2')
    expect(guide.home.value.focus.kpId).toBe('103')

    first.resolve(homeResponse({ courseCode: '1', focus: { recId: 'old', kpId: '102', source: 'rule', steps: [] } }))
    await p1
    expect(guide.home.value.courseCode).toBe('2')
    expect(guide.home.value.focus.kpId).toBe('103')
  })

  it('refresh pending 后轮询到 ready 更新为 AI 结果', async () => {
    getGuideHome.mockResolvedValue(homeResponse())
    refreshGuide.mockResolvedValue({ data: { code: 200, data: { status: 'pending', recId: 'rec-1', focus: homeResponse().data.data.focus } } })
    getGuideRecommendation.mockResolvedValue({
      data: {
        code: 200,
        data: {
          recId: 'rec-1', status: 'ready', modelStatus: 'succeeded', source: 'llm',
          version: { key: 'e12|v9|g1|f0' },
          rec: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'llm', modelStatus: 'succeeded', steps: [], reason: '模型建议' }
        }
      }
    })
    const guide = useGuideData(ref('7701'), ref('1'), { pollIntervalMs: 0, pollTimeoutMs: 50 })
    await guide.loadHome()
    await guide.refresh('s0')
    await vi.waitFor(() => expect(guide.home.value.focus.source).toBe('llm'))
    expect(guide.home.value.focus.reason).toBe('模型建议')
  })

  it('refresh 轮询超时保留规则建议并标记超时', async () => {
    getGuideHome.mockResolvedValue(homeResponse())
    refreshGuide.mockResolvedValue({ data: { code: 200, data: { status: 'pending', recId: 'rec-1', focus: homeResponse().data.data.focus } } })
    getGuideRecommendation.mockResolvedValue({
      data: { code: 200, data: { recId: 'rec-1', status: 'pending', modelStatus: 'pending', version: { key: 'e12|v9|g1|f0' } } }
    })
    const guide = useGuideData(ref('7701'), ref('1'), { pollIntervalMs: 1, pollTimeoutMs: 5 })
    await guide.loadHome()
    await guide.refresh('s0')
    await vi.waitFor(() => expect(guide.refreshTimedOut.value).toBe(true))
    expect(guide.home.value.focus.source).toBe('rule')
    expect(guide.home.value.focus.kpId).toBe('102')
  })

  it('loadHome 收到 pending 时自动开始轮询并更新为 AI 结果', async () => {
    getGuideHome.mockResolvedValue(homeResponse({
      focus: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'pending', steps: [] }
    }))
    getGuideRecommendation.mockResolvedValue({
      data: {
        code: 200,
        data: {
          recId: 'rec-1', status: 'ready', modelStatus: 'succeeded', source: 'llm',
          version: { key: 'e12|v9|g1|f0' },
          rec: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'llm', modelStatus: 'succeeded', steps: [], reason: '模型建议' }
        }
      }
    })
    const guide = useGuideData(ref('7701'), ref('1'), { pollIntervalMs: 0, pollTimeoutMs: 100 })
    await guide.loadHome()
    await vi.waitFor(() => expect(guide.home.value.focus.source).toBe('llm'))
    expect(getGuideRecommendation).toHaveBeenCalledWith('rec-1')
    expect(refreshGuide).not.toHaveBeenCalled()
  })

  it('轮询返回的版本不匹配时不覆盖当前建议', async () => {
    getGuideHome.mockResolvedValue(homeResponse({
      focus: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'pending', steps: [] }
    }))
    getGuideRecommendation.mockResolvedValue({
      data: {
        code: 200,
        data: {
          recId: 'rec-1', status: 'ready', modelStatus: 'succeeded', source: 'llm',
          version: { key: 'e12|v9|g1|f1' },
          rec: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'llm', modelStatus: 'succeeded', steps: [], reason: '模型建议' }
        }
      }
    })
    const guide = useGuideData(ref('7701'), ref('1'), { pollIntervalMs: 0, pollTimeoutMs: 100 })
    await guide.loadHome()
    await vi.waitFor(() => expect(getGuideRecommendation).toHaveBeenCalled())
    await new Promise(r => setTimeout(r, 20))
    expect(guide.home.value.focus.source).toBe('rule')
    expect(guide.home.value.focus.modelStatus).toBe('pending')
  })

  it('轮询返回的 recId 不匹配时不覆盖当前建议', async () => {
    getGuideHome.mockResolvedValue(homeResponse({
      focus: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'pending', steps: [] }
    }))
    getGuideRecommendation.mockResolvedValue({
      data: {
        code: 200,
        data: {
          recId: 'rec-other', status: 'ready', modelStatus: 'succeeded', source: 'llm',
          version: { key: 'e12|v9|g1|f0' },
          rec: { recId: 'rec-other', kpId: '102', kpName: '列表切片', source: 'llm', modelStatus: 'succeeded', steps: [], reason: '模型建议' }
        }
      }
    })
    const guide = useGuideData(ref('7701'), ref('1'), { pollIntervalMs: 0, pollTimeoutMs: 100 })
    await guide.loadHome()
    await vi.waitFor(() => expect(getGuideRecommendation).toHaveBeenCalled())
    await new Promise(r => setTimeout(r, 20))
    expect(guide.home.value.focus.source).toBe('rule')
    expect(guide.home.value.focus.modelStatus).toBe('pending')
  })

  it('refresh 收到业务 409 时重新加载首页', async () => {
    getGuideHome
      .mockResolvedValueOnce(homeResponse())
      .mockResolvedValueOnce(homeResponse({
        focus: { recId: 'rec-2', kpId: '103', kpName: '列表推导式', source: 'rule', modelStatus: 'ready', steps: [] },
        version: { key: 'e12|v9|g1|f1' }
      }))
    refreshGuide.mockResolvedValue({ data: { code: 409, msg: '数据版本已更新，请刷新页面后再试' } })
    const guide = useGuideData(ref('7701'), ref('1'))
    await guide.loadHome()
    const out = await guide.refresh('s0')
    expect(out).toBeNull()
    expect(getGuideHome).toHaveBeenCalledTimes(2)
    expect(guide.home.value.version.key).toBe('e12|v9|g1|f1')
    expect(guide.refreshing.value).toBe(false)
  })

  it('轮询发现 replaced 时立即重新加载首页并展示新版本', async () => {
    getGuideHome
      .mockResolvedValueOnce(homeResponse({
        focus: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'pending', steps: [] }
      }))
      .mockResolvedValueOnce(homeResponse({
        focus: { recId: 'rec-2', kpId: '103', kpName: '列表推导式', source: 'rule', modelStatus: 'ready', steps: [] },
        version: { key: 'e12|v9|g2|f1' }
      }))
    getGuideRecommendation.mockResolvedValue({
      data: {
        code: 200,
        data: {
          recId: 'rec-1', status: 'replaced', modelStatus: 'pending', source: 'rule',
          version: { key: 'e12|v9|g1|f0' },
          rec: { recId: 'rec-1', kpId: '102', kpName: '列表切片', source: 'rule', modelStatus: 'pending', steps: [] }
        }
      }
    })
    const guide = useGuideData(ref('7701'), ref('1'), { pollIntervalMs: 0, pollTimeoutMs: 100 })
    await guide.loadHome()
    await vi.waitFor(() => expect(getGuideHome).toHaveBeenCalledTimes(2))
    await vi.waitFor(() => expect(guide.home.value.focus.recId).toBe('rec-2'))
    expect(guide.home.value.focus.kpId).toBe('103')
    expect(guide.refreshTimedOut.value).toBe(false)
    expect(getGuideRecommendation).toHaveBeenCalledTimes(1)
  })

  it('首页与闯关独立落盘：闯关未返回时首页先展示', async () => {
    const run = deferred()
    getLatestTowerRun.mockReturnValueOnce(run.promise)
    getGuideHome.mockResolvedValueOnce(homeResponse())
    const guide = useGuideData(ref('7701'), ref('1'))
    const pending = guide.loadHome()
    await vi.waitFor(() => expect(guide.home.value?.focus.kpId).toBe('102'))
    expect(guide.latestRun.value).toBeNull()
    expect(guide.loading.value).toBe(false)
    run.resolve(okRun)
    await pending
    expect(guide.latestRun.value.runId).toBe('R7')
  })

  it('reset 清空全部上下文状态并中止在途请求', async () => {
    getGuideHome.mockResolvedValue(homeResponse())
    const guide = useGuideData(ref('7701'), ref('1'))
    await guide.loadHome()
    guide.feedbackState.value = { 'rec-1:s0': 'open' }
    guide.refreshTimedOut.value = true
    guide.reset()
    expect(guide.home.value).toBeNull()
    expect(guide.homeError.value).toBe('')
    expect(guide.latestRun.value).toBeNull()
    expect(guide.latestRunError.value).toBe('')
    expect(guide.refreshing.value).toBe(false)
    expect(guide.refreshTimedOut.value).toBe(false)
    expect(guide.feedbackState.value).toEqual({})
  })

  it('反馈本地记录且不把失败当作成功', async () => {
    postGuideFeedback.mockResolvedValueOnce({ data: { code: 200, data: { event: 'open' } } })
    postGuideFeedback.mockRejectedValueOnce(new Error('down'))
    const guide = useGuideData(ref('7701'), ref('1'))
    await guide.sendFeedback('rec-1', 's0', 'open', 's0')
    expect(guide.feedbackState.value['rec-1:s0']).toBe('open')
    await guide.sendFeedback('rec-1', 's1', 'helpful')
    expect(guide.feedbackState.value['rec-1:s1']).toBeUndefined()
  })
})

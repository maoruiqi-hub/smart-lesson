import { ref, unref } from 'vue'
import {
  getGuideHome,
  getGuideGrades,
  getGuideRecommendation,
  getLatestTowerRun,
  postGuideFeedback,
  refreshGuide
} from './api'
import { normalizeFocus } from './model'

const sleep = ms => new Promise(resolve => {
  if (ms <= 0) resolve()
  else setTimeout(resolve, ms)
})

export const extractErrorMessage = (settled, fallback) => {
  if (!settled) return fallback
  if (settled.status === 'rejected') {
    const error = settled.reason
    if (error?.code === 'ERR_NETWORK') return '网络连接中断，请检查网络后重试。'
    if (['ECONNABORTED', 'ETIMEDOUT'].includes(error?.code)) return '连接超时，请稍后重试。'
    return error?.response?.data?.msg || fallback
  }
  const body = settled.value?.data
  if (body && body.code !== undefined && body.code !== 200) {
    return body.msg || fallback
  }
  return fallback
}

export function useGuideData(studentNo, courseCode, options = {}) {
  const pollIntervalMs = options.pollIntervalMs ?? 800
  const pollTimeoutMs = options.pollTimeoutMs ?? 16000
  const loading = ref(false)
  const home = ref(null)
  const homeError = ref('')
  const latestRun = ref(null)
  const latestRunError = ref('')
  const grades = ref(null)
  const gradesError = ref('')
  const gradesLoading = ref(false)
  const refreshing = ref(false)
  const refreshTimedOut = ref(false)
  const feedbackState = ref({})

  let seq = 0
  let gradesSeq = 0
  let pollSeq = 0
  let disposed = false

  const context = () => ({
    studentNo: String(unref(studentNo) || '').trim(),
    courseCode: String(unref(courseCode) || '').trim()
  })

  const updateFocus = focus => {
    if (!home.value || !focus) return
    home.value = { ...home.value, focus: normalizeFocus(focus) }
  }

  async function loadHome() {
    const { studentNo: s, courseCode: c } = context()
    if (!s || !c) {
      home.value = null
      latestRun.value = null
      homeError.value = '请重新选择课程后再试'
      latestRunError.value = '请重新选择课程后再试'
      return
    }
    const token = ++seq
    pollSeq++
    loading.value = true
    homeError.value = ''
    latestRunError.value = ''
    // 两个区块独立落盘、各自降级：首页慢或失败不再拖住闯关数据，也不阻塞首页雷达独立渲染
    const runPromise = getLatestTowerRun(s, c)
      .then(res => {
        if (disposed || token !== seq) return
        if (res?.data?.code === 200) {
          latestRun.value = res.data.data || null
          latestRunError.value = ''
        } else {
          latestRun.value = null
          latestRunError.value = extractErrorMessage({ status: 'fulfilled', value: res }, '闯关进度暂未获取')
        }
      })
      .catch(error => {
        if (disposed || token !== seq) return
        latestRun.value = null
        latestRunError.value = extractErrorMessage({ status: 'rejected', reason: error }, '闯关进度暂未获取')
      })
    const homePromise = getGuideHome(c)
      .then(res => {
        if (disposed || token !== seq) return
        if (res?.data?.code === 200) {
          const data = res.data.data || {}
          home.value = { ...data, focus: normalizeFocus(data.focus) }
          homeError.value = ''
          refreshTimedOut.value = false
          if (home.value.focus?.modelStatus === 'pending' && home.value.focus?.recId) {
            // 不阻塞页面：后台轮询，超时保留规则建议
            pollRecommendation(home.value.focus.recId, token, home.value.version?.key)
          }
        } else {
          home.value = null
          homeError.value = extractErrorMessage({ status: 'fulfilled', value: res }, '暂时读不到学习进度，请刷新重试')
        }
      })
      .catch(error => {
        if (disposed || token !== seq) return
        home.value = null
        homeError.value = extractErrorMessage({ status: 'rejected', reason: error }, '暂时读不到学习进度，请刷新重试')
      })
      .finally(() => {
        if (!disposed && token === seq) loading.value = false
      })
    await Promise.all([runPromise, homePromise])
  }

  function reset() {
    seq++
    gradesSeq++
    pollSeq++
    loading.value = false
    home.value = null
    homeError.value = ''
    latestRun.value = null
    latestRunError.value = ''
    grades.value = null
    gradesError.value = ''
    gradesLoading.value = false
    refreshing.value = false
    refreshTimedOut.value = false
    feedbackState.value = {}
  }

  async function loadGrades(taskNo) {
    const { studentNo: s, courseCode: c } = context()
    if (!s || !c) {
      grades.value = null
      gradesError.value = '请重新选择课程后再试'
      return
    }
    const token = ++gradesSeq
    gradesLoading.value = true
    gradesError.value = ''
    try {
      const res = await getGuideGrades(c, taskNo || undefined)
      if (disposed || token !== gradesSeq) return
      if (res?.data?.code === 200) {
        grades.value = res.data.data || null
        gradesError.value = ''
      } else {
        grades.value = null
        gradesError.value = res?.data?.msg || '成绩暂未获取'
      }
    } catch (error) {
      if (disposed || token !== gradesSeq) return
      grades.value = null
      gradesError.value = extractErrorMessage({ status: 'rejected', reason: error }, '暂时读不到成绩，请稍后重试。')
    } finally {
      if (!disposed && token === gradesSeq) gradesLoading.value = false
    }
  }

  async function pollRecommendation(recId, homeToken, expectedVersion) {
    const pollToken = ++pollSeq
    const versionKey = expectedVersion || home.value?.version?.key || ''
    const deadline = Date.now() + pollTimeoutMs
    while (!disposed && pollToken === pollSeq && homeToken === seq && Date.now() <= deadline) {
      await sleep(pollIntervalMs)
      if (disposed || pollToken !== pollSeq || homeToken !== seq) return
      try {
        const res = await getGuideRecommendation(recId)
        if (disposed || pollToken !== pollSeq || homeToken !== seq) return
        if (res?.data?.code === 200) {
          const payload = res.data.data || {}
          if (payload.status === 'replaced') {
            // 其他标签页/请求已生成新版本：不再应用旧推荐，立即重新加载首页
            if (!disposed && pollToken === pollSeq && homeToken === seq) {
              await loadHome()
            }
            return
          }
          const rec = normalizeFocus(payload.rec || payload.focus)
          if ((payload.recId || rec?.recId) !== recId) return
          if (versionKey && payload.version?.key !== versionKey) return
          if (home.value?.version?.key && home.value.version.key !== versionKey) return
          if (home.value?.focus?.recId && home.value.focus.recId !== recId) return
          if (rec?.recId && rec.recId !== recId) return
          if (rec) {
            rec.recId = rec.recId || recId
            updateFocus(rec)
          }
          if (payload.status === 'ready' || ['succeeded', 'failed'].includes(payload.modelStatus)) {
            return
          }
        }
      } catch {
        // 短时断线时，在本次等待时间内继续查询
      }
    }
    if (!disposed && pollToken === pollSeq && homeToken === seq) {
      refreshTimedOut.value = true
    }
  }

  async function refresh(actionId) {
    const { courseCode: c } = context()
    if (!c || !home.value) return null
    const homeToken = seq
    refreshing.value = true
    refreshTimedOut.value = false
    try {
      const res = await refreshGuide(c, home.value.version?.key, actionId)
      if (disposed || homeToken !== seq) return null
      if (res?.data?.code === 200) {
        const data = res.data.data || {}
        if (data.focus) updateFocus(data.focus)
        if (data.status === 'pending' && data.recId) {
          // 不阻塞页面：后台轮询，超时保留规则建议
          pollRecommendation(data.recId, homeToken, data.version?.key || home.value.version?.key)
        }
        return data
      }
      if (Number(res?.data?.code) === 409) {
        refreshing.value = false
        await loadHome()
        return null
      }
      return null
    } catch (error) {
      if (error?.response?.status === 409 || Number(error?.response?.data?.code) === 409) {
        refreshing.value = false
        await loadHome()
        return null
      }
      return null
    } finally {
      if (!disposed && homeToken === seq) refreshing.value = false
    }
  }

  async function sendFeedback(recId, actionId, event, stepId) {
    if (!recId || !actionId) return null
    try {
      const payload = { actionId, event }
      if (stepId) payload.stepId = stepId
      const res = await postGuideFeedback(recId, payload)
      if (res?.data?.code === 200) {
        const key = `${recId}:${actionId}`
        feedbackState.value = { ...feedbackState.value, [key]: event }
        return res.data.data
      }
      return null
    } catch {
      return null
    }
  }

  function dispose() {
    disposed = true
    seq++
    gradesSeq++
    pollSeq++
  }

  return {
    loading,
    home,
    homeError,
    latestRun,
    latestRunError,
    grades,
    gradesError,
    gradesLoading,
    refreshing,
    refreshTimedOut,
    feedbackState,
    loadHome,
    loadGrades,
    refresh,
    sendFeedback,
    updateFocus,
    reset,
    dispose
  }
}

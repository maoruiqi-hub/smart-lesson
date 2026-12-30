import { onBeforeUnmount, ref, watch, type ComputedRef } from 'vue'
import type { LearningRecommendation } from '../../api/grades'

type Target = { classId: number; studentId: number }
type Response = Promise<{ data: Partial<LearningRecommendation> }>

// Opening a record is always a read. Only the explicit action can create a suggestion.
export function useRecommendation(
  target: ComputedRef<Target | null>,
  read: (scope: Target) => Response,
  create: (scope: Target, regenerate: boolean, signal: AbortSignal) => Response,
  normalize: (data: Partial<LearningRecommendation>) => LearningRecommendation,
) {
  const result = ref<LearningRecommendation | null>(null)
  const busy = ref(false)
  const error = ref('')
  let active: AbortController | undefined
  let revision = 0
  function cancel() {
    revision++
    active?.abort()
    active = undefined
    busy.value = false
  }
  onBeforeUnmount(cancel)
  watch(target, async scope => {
    cancel()
    error.value = ''
    result.value = null
    if (!scope) return
    const ticket = revision
    busy.value = true
    try {
      const { data } = await read(scope)
      if (ticket === revision && data?.summary) result.value = normalize(data)
    } catch {
      if (ticket === revision) error.value = '暂时无法读取已有建议。'
    } finally {
      if (ticket === revision) busy.value = false
    }
  }, { immediate: true })
  async function generate() {
    const scope = target.value
    if (!scope || busy.value) return
    const ticket = ++revision
    active = new AbortController()
    busy.value = true
    error.value = ''
    try {
      const { data } = await create(scope, !!result.value, active.signal)
      if (ticket === revision) result.value = normalize(data)
    } catch (e) {
      if (ticket === revision) {
        const message = (e as {response?: {data?: {message?: string}}}).response?.data?.message
        error.value = message || (e instanceof Error && /[一-龥]/.test(e.message) ? e.message : '暂时无法生成建议，请稍后再试。')
      }
    } finally {
      if (ticket === revision) { busy.value = false; active = undefined }
    }
  }
  return { result, busy, error, generate }
}

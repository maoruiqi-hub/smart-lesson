import { computed, onBeforeUnmount, ref, watch, type Ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { QuestionDto } from '../../api/questions'
import { runGeneration } from '../../api/papers'
import type { GenerationResult, PaperRules } from '../../api/paperRules'
import { defaultRules, mapSelection, ruleStats, type PaperRow } from './paperEditor'

export function usePaperGeneration(auto: boolean, loaded: Ref<boolean>, questions: Ref<Map<number,QuestionDto>>, rows: Ref<PaperRow[]>) {
  const rule = ref<PaperRules>(defaultRules())
  const result = ref<GenerationResult>()
  const configuring = ref(auto)
  const problem = ref('')
  const busy = ref(false)
  const checking = ref(false)
  const stats = computed(() => ruleStats(rule.value))
  let epoch = 0
  let timer: ReturnType<typeof setTimeout> | undefined

  function request(action: PaperRules['action'], replaceId?: number) {
    return {
      ...rule.value, action, replaceId, seed: action === 'GENERATE' ? undefined : rule.value.seed,
      questions: rows.value.map(({id,questionScore}) => ({id,questionScore})),
    }
  }
  async function check() {
    const ticket = ++epoch
    checking.value = true
    problem.value = ''
    try {
      const { data } = await runGeneration(request(configuring.value ? 'CHECK' : 'VALIDATE'))
      if (ticket === epoch) result.value = data
    } catch {
      if (ticket === epoch) problem.value = '规则检查失败，请重新检查。'
    } finally { if (ticket === epoch) checking.value = false }
  }
  function scheduleCheck() {
    if (!auto || !loaded.value || busy.value) return
    clearTimeout(timer)
    epoch++
    result.value = undefined
    problem.value = ''
    checking.value = true
    timer = setTimeout(check, 300)
  }
  watch([loaded, rule, rows, configuring], scheduleCheck, {deep:true,flush:'sync'})
  onBeforeUnmount(() => { clearTimeout(timer); epoch++ })

  async function generate(replaceId?: number) {
    if (busy.value) return
    if (stats.value.errors.length) {
      problem.value = stats.value.errors.join(' ')
      return
    }
    clearTimeout(timer)
    const ticket = ++epoch
    busy.value = true
    checking.value = false
    problem.value = ''
    try {
      const { data } = await runGeneration(request(replaceId == null ? 'GENERATE' : 'REPLACE', replaceId))
      if (ticket !== epoch) return
      if (!data.feasible) {
        problem.value = data.messages.join(' ') || '当前条件没有产生可用试卷。'
        if (configuring.value) result.value = data
        return
      }
      const selected = mapSelection(data.questions, questions.value)
      rows.value = selected
      rule.value.seed = data.seed
      result.value = data
      configuring.value = false
      if (replaceId != null) ElMessage.success('已换题，分值和覆盖情况已更新。')
    } catch (e) { problem.value = e instanceof Error ? e.message : '请求失败，请重试。' }
    finally { busy.value = false }
  }
  function toggleLock(id: number) {
    const chosen = rule.value.lockedQuestionIds ?? []
    rule.value.lockedQuestionIds = chosen.includes(id) ? chosen.filter(i => i !== id) : [...chosen,id]
  }
  return { rule, result, configuring, checking, busy, problem, generate, toggleLock, scheduleCheck }
}

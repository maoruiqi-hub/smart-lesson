import { nextTick, ref, shallowRef, watch } from 'vue'
import type { TeachingClass } from '../../../api/classes'
import { getMastery } from '../../../api/mastery'
import request from '../../../api/request'
import { studio, type Row } from '../../../api/teaching'
import type { ClassContext } from './recommendations'

// The original workbench already loads its primary class. Query only the
// remaining open classes in the teacher's scope, once per workbench session.
export function useClassSignals(rooms: () => TeachingClass[]) {
  const others = shallowRef<ClassContext[]>([])
  const pending = ref(false)
  const partial = ref(false)
  watch(rooms, async (list, _, onCleanup) => {
    others.value = []
    pending.value = partial.value = false
    if (list.length < 2) return
    const controller = new AbortController()
    const { signal } = controller
    onCleanup(() => controller.abort())
    const groups = list.slice(1).map(({ id, className, semester }): ClassContext =>
      ({ room:{ id, className, semester } }))
    const jobs = groups.flatMap(group => {
      const classId = group.room.id
      return [
        async () => {
          const { data } = await request.get<unknown,{ data:Row[] }>(studio+'/lessons',
            { params:{ classId }, signal, skipGlobalErrorMessage:true })
          group.lessons = data.filter(row => row.lesson.classId === classId)
        },
        async () => {
          const { data } = await getMastery({ classId })
          if (data.classId !== classId) throw new Error('学情班级不匹配')
          group.nodes = data.nodes
        },
      ]
    })
    let cursor = 0
    async function worker() {
      while (!signal.aborted && cursor < jobs.length) {
        const job = jobs[cursor++]!
        try { await job() } catch { if (!signal.aborted) partial.value = true }
        if (!signal.aborted) others.value = groups.slice()
      }
    }
    pending.value = true
    // Let the initial dashboard, questions and primary class requests start first.
    await nextTick()
    await Promise.all([worker(), worker()])
    if (!signal.aborted) pending.value = false
  }, { immediate:true })
  return { others, pending, partial }
}

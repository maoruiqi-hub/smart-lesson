import { computed, ref, watch } from 'vue'

/** Paginate a filtered list locally. Keep server-paged results out of this slice. */
export function useTablePage<T>(source: () => readonly T[], initialSize = 10) {
  const rows = computed(source)
  const page = ref(1)
  const pageSize = ref(initialSize)
  const visibleRows = computed(() => {
    const start = (page.value - 1) * pageSize.value
    return rows.value.slice(start, start + pageSize.value)
  })
  watch(rows, () => { page.value = 1 })
  return { page, pageSize, visibleRows }
}

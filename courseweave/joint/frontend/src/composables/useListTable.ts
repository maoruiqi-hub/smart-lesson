import { ref, useTemplateRef, watch, type WatchSource } from 'vue'
import type { TableInstance } from 'element-plus'

/** Return to the first row after paging or applying a new filter, without clearing selection. */
export function useListTable(...sources: WatchSource[]) {
  const table = useTemplateRef<TableInstance>('listTable')
  watch(sources, () => table.value?.setScrollTop(0), { flush: 'post' })
  return table
}

/** Follow the available space, including sidebar and split-pane changes. */
export function useTableWidth(table: Readonly<{ value: TableInstance | null }>) {
  const width = ref(Infinity)
  watch(() => table.value, (instance, _, cleanup) => {
    const el = instance?.$el
    if (!(el instanceof HTMLElement) || typeof ResizeObserver === 'undefined') return
    if (el.clientWidth) width.value = el.clientWidth
    const observer = new ResizeObserver(([entry]) => {
      if (entry && entry.contentRect.width > 0) width.value = entry.contentRect.width
    })
    observer.observe(el)
    cleanup(() => observer.disconnect())
  }, { flush: 'post' })
  return width
}

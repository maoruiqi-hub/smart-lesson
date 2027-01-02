import { ref, useTemplateRef, watch } from 'vue'

/** Measure the available content, including changes caused by the collapsible sidebar. */
export function useContentWidth(name: string) {
  const host = useTemplateRef<HTMLElement>(name)
  const width = ref(0)
  watch(host, (el, _, cleanup) => {
    if (!el || typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(([entry]) => {
      if (entry) width.value = Math.round(entry.contentRect.width)
    })
    observer.observe(el)
    cleanup(() => observer.disconnect())
  }, { flush: 'post' })
  return width
}

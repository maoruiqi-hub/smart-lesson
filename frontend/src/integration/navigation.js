// 整页同标签跳转（文枢固定路径或重新加载当前营地页），测试中可替换。
export function redirectFullPage(url) {
  if (!url) return
  window.location.assign(url)
}

export function reloadPage() {
  window.location.reload()
}

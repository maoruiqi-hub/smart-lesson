/** Extract trusted text nodes only. Rich-text records stay unchanged in storage. */
export type Fragment = { kind: 'text' | 'code' | 'image'; text: string }
export function richStem(stem: string) {
  return /^\s*<(p|div|pre|h[1-6]|ul|ol|blockquote|span|code|img|br)(?:\s|\/?>)/i.test(stem)
}
function fragments(raw: string) {
  const parts: Fragment[] = []
  const lines = raw.replace(/\r\n?/g, '\n').split('\n')
  let code = false
  let block: string[] = []
  function flush() {
    if (block.length && block.some(Boolean)) parts.push({ kind: code ? 'code' : 'text', text: block.join('\n') })
    block = []
  }
  for (const line of lines) {
    if (/^\s*~~~(?:py|python|python3)?\s*$/i.test(line) || /^\s*\x60{3}(?:py|python|python3)?\s*$/i.test(line)) {
      flush()
      code = !code
    } else block.push(line)
  }
  flush()
  if (parts.length === 1 && parts[0]?.kind === 'text' && lines.length > 1) {
    const begin = lines.findIndex(s => /^\s*(?:[a-zA-Z_]\w*\s*(?:[.\[(]|=)|if |for |try:|while |def |import |from |class |# )/.test(s))
    if (begin >= 0) {
      const opening = lines.slice(0, begin).join('\n')
      return [...(opening ? [{ kind: 'text' as const, text: opening }] : []),
        { kind: 'code' as const, text: lines.slice(begin).join('\n') }]
    }
  }
  return parts
}

export function statementParts(raw: string): Fragment[] {
  if (!raw) return []
  if (!richStem(raw)) return fragments(raw)
  const template = document.createElement('template')
  template.innerHTML = raw
  const parts: Fragment[] = []
  let text = ''
  function flush() {
    parts.push(...fragments(text.replace(/\n$/, '')))
    text = ''
  }
  function visit(node: Node) {
    if (node.nodeType === Node.TEXT_NODE) { text += node.textContent ?? ''; return }
    const tag = node.nodeName
    if (['STYLE', 'SCRIPT', 'OBJECT', 'TEMPLATE', 'IFRAME', 'SVG', 'MATH'].includes(tag)) return
    if (tag === 'BR') { text += '\n'; return }
    if (tag === 'PRE') {
      flush()
      parts.push({kind: 'code', text: node.textContent ?? ''})
      return
    }
    if (tag === 'IMG') {
      const data = (node as Element).getAttribute('src') ?? ''
      if (/^data:image\/(?:png|jpeg|gif|webp);base64,/i.test(data)) {
        flush()
        parts.push({kind:'image', text:data})
      } else text += '[图片]'
      return
    }
    if (tag === 'LI') text += '• '
    node.childNodes.forEach(visit)
    if (/^(P|DIV|H[1-6]|LI|BLOCKQUOTE)$/.test(tag)) text += '\n'
  }
  template.content.childNodes.forEach(visit)
  flush()
  return parts
}

export function stemText(raw: string) {
  return statementParts(raw).map(part => part.kind === 'image' ? '[图片]' : part.text).join('\n')
}

export function stripOption(text: string, index: number) {
  return text.replace(new RegExp('^' + String.fromCharCode(65 + index) + '[.、．]\\s*'), '')
}

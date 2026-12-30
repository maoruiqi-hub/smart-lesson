// Inspect a bounded prefix locally. Never run code or extract archives.
export function attachmentWarning(name:string, bytes:Uint8Array, partial=false):string {
  const ext=name.split('.').pop()?.toLowerCase()
  if(!ext || !name.includes('.'))return '文件名缺少扩展名，请确认老师可以打开。'
  const starts=(prefix:number[])=>prefix.every((v,i)=>bytes[i]===v)
  if(ext==='py'){
    try{
      const text=new TextDecoder('utf-8',{fatal:true}).decode(bytes,{stream:partial})
      if(!text.trim() && !partial)return '脚本中没有可见内容。'
      if(text.includes('\0'))return '脚本中含有二进制内容，请确认选择了源代码。'
      if(/(?:[A-Za-z]:[\\/]|\/(?:Users|home)\/)/.test(text))return '脚本可能使用了本机绝对路径，请检查老师能否读取数据文件。'
      if(/(?:api[_-]?key|password|access[_-]?token)\s*=\s*["'][^"'\s]+/i.test(text))return '脚本可能含有明文凭据，请移除敏感信息后再上传。'
      return ''
    }catch{return '脚本无法按 UTF-8 读取，请检查文件编码。'}
  }
  if(ext==='pdf' && new TextDecoder().decode(bytes.subarray(0,1024)).includes('%PDF-'))return ''
  if(['zip','docx','xlsx','pptx'].includes(ext) && starts([80,75]))return ''
  if(['doc','xls','ppt'].includes(ext) && starts([208,207,17,224]))return ''
  if(ext==='png' && starts([137,80,78,71,13,10,26,10]))return ''
  if(['jpg','jpeg'].includes(ext) && starts([255,216,255]))return ''
  return '无法确认文件格式与扩展名一致，请先在本机打开核对。'
}

// Limit the hint to explicit, short submission instructions. The teacher's wording stays visible.
export function formatHint(name:string, description:string):string {
  const match=description.match(/(?:提交|上传|交付)\s*((?:PDF|Word|DOCX?|ZIP|PY)(?:\s*(?:或|、|\/)\s*(?:PDF|Word|DOCX?|ZIP|PY))*)\s*(?:格式|文件|文档|附件)?\s*(?=[。；！\n]|$)/i)
  if(!match?.[1])return ''
  const types=match[1].toLowerCase().split(/\s*(?:或|、|\/)\s*/).flatMap(t=>t==='word'?['doc','docx']:[t])
  return types.some(t=>name.toLowerCase().endsWith('.'+t))?'':'任务说明写明“'+match[0].trim()+'”，请核对附件类型。'
}

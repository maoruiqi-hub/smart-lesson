// Illustrate a single operation, never evaluate the learner's program.
export function removalTrace(text:string){
  if(!/(?:原地|遍历|迭代|for\s+\w+\s+in)/.test(text) ||
     !/(?:删|移除|\.remove\()/.test(text) || !/(?:偶数|删偶|%\s*2\s*==\s*0)/.test(text))return
  const literals=text.match(/\[\s*-?\d{1,6}(?:\s*,\s*-?\d{1,6}){0,11}\s*\]/g)
  if(literals?.length!==1)return
  const list=literals[0]!.slice(1,-1).split(',').map(Number)
  const rows=['规则核对 · 假设正向遍历同一个列表，遇偶数调用 remove(当前值)']
  for(let index=0;index<list.length;index++){
    const value=list[index]!
    const remove=value%2===0
    if(remove)list.splice(list.indexOf(value),1)
    rows.push('索引 '+index+' 读到 '+value+(remove?'，删除首个等值元素':'，保留')+' → ['+list.join(', ')+']')
  }
  rows.push('按此规则最终为 ['+list.join(', ')+']。每轮索引加一，删除后左移的元素可能被跳过。若下方回答不同，请核对遍历方式。')
  return rows.join('\n')
}

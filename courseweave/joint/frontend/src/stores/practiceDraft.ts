import type { Router } from 'vue-router'

interface Draft {classId:number; ids:number[]; title:string; description:string}
let pending:Draft|undefined

// In-memory handoff only. A copied URL never carries a question or creates a task.
export async function editPractice(router:Router, draft:Draft){
  pending=draft
  try {
    if(await router.push({path:'/teacher/tasks',query:{classId:draft.classId,action:'practice'}})) pending=undefined
  } catch(e) { pending=undefined; throw e }
}

export function takePractice(classId:number){
  const draft=pending
  pending=undefined
  return draft?.classId===classId ? draft : undefined
}

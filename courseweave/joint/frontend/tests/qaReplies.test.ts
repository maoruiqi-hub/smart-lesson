import { it, expect } from 'vitest'
import type { QaDetail } from '../src/api/qa'
import { qaReplies } from '../src/components/shared/qaReplies'

it('removes only the original question and preserves identical follow-ups', () => {
  const first = {id:1, questionId:1, senderId:3, senderType:'STUDENT' as const, content:'为什么？'}
  const detail: QaDetail = {
    question:{id:1, classId:1, teacherId:2, studentId:3, title:'提问', content:first.content, status:'OPEN'},
    messages:[first, {...first,id:2}], meeting:null,
  }
  expect(qaReplies(detail).map(m => m.id)).toEqual([2])
  expect(detail.messages).toHaveLength(2)
  expect(qaReplies({...detail, messages:[{...first, senderType:'TEACHER'}]})).toHaveLength(1)
})

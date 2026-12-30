import { expect, it } from 'vitest'
import { taskStatus } from '../src/components/teacher/taskProgress'

const past = '2001-01-01 00:00:00'
const future = '2099-01-01 00:00:00'
const done = {type:'homework', total:30, completed:30, pendingReview:0}

it('separates missing students from pending answers when reconciling list and grading status', () => {
  expect(taskStatus('PUBLISHED', null, past, done)).toBe('reviewed')
  const exam = {...done, type:'exam', completed:1, pendingReview:1}
  expect(taskStatus('PUBLISHED', null, past, exam)).toBe('grading')
  expect(taskStatus('PUBLISHED', null, past, {...exam,pendingReview:0})).toBe('reviewed')
  expect(taskStatus('PUBLISHED', null, future, {...exam,pendingReview:0})).toBe('published')
  expect(taskStatus('PUBLISHED', null, past, {...done,statsUnavailable:true})).not.toBe('reviewed')
  expect(taskStatus('GRADED', null, past, exam)).toBe('ended')
  expect(taskStatus('DRAFT', null, past, done)).toBe('draft')
})

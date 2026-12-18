import { describe, expect, it } from 'vitest'
import { buildQuizContent, isAnswered, unansweredQuestionIds } from '../quizAnswers'

describe('测验答案有效性', () => {
  it.each([null, undefined, '', '   ', [], [' ', ''], 0, false, {}])('将无效答案 %j 判定为未作答', value => {
    expect(isAnswered(value)).toBe(false)
  })

  it.each(['A', ' 代码 ', ['A'], [' ', 'B']])('将有效答案 %j 判定为已作答', value => {
    expect(isAnswered(value)).toBe(true)
  })

  it('构造提交内容并准确统计未答题', () => {
    const content = buildQuizContent(
      [{ questionId: 'q1' }, { questionId: 'q2' }, { questionId: 'q3' }],
      { q1: ' A ', q2: [], q3: ['B', ' ', 'C'] }
    )

    expect(content).toEqual([
      { no: 'q1', response: ' A ' },
      { no: 'q2', response: '' },
      { no: 'q3', response: 'B,C' }
    ])
    expect(unansweredQuestionIds(content)).toEqual(['q2'])
  })
})

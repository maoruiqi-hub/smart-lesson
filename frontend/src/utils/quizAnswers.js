export const isAnswered = response => {
  if (Array.isArray(response)) return response.some(isAnswered)
  if (typeof response === 'string') return response.trim().length > 0
  return false
}

export const buildQuizContent = (questions, answers) =>
  questions.map(question => ({
    no: question.questionId,
    response: Array.isArray(answers[question.questionId])
      ? answers[question.questionId].filter(isAnswered).join(',')
      : (answers[question.questionId] ?? '')
  }))

export const unansweredQuestionIds = content =>
  content.filter(answer => !isAnswered(answer.response)).map(answer => answer.no)

import type { Book, GradeRecord, QuestionMark } from '../api/gradebook'
const states:Record<GradeRecord['status'],string>={
  READY:'成绩暂未发布',PENDING:'待批改',UPCOMING:'未开始',ONGOING:'进行中',NOT_SUBMITTED:'未提交',
  CORRECTED:'成绩已更正',IN_PROGRESS:'作答中',ABSENT:'缺考',MISSING:'未提交',EXEMPT:'免计入',PUBLISHED:'已发布',UNKNOWN:'暂无记录',
}
export const labelFor=(status:GradeRecord['status'])=>states[status]??'暂无记录'
export const gradeText=(v:number|null|undefined,suffix='')=>v==null?'—':String(v)+suffix

export function publishedRecords(records: GradeRecord[]) {
  return records.filter(r => r.published).sort((a, b) =>
    (a.publishedAt ?? '').localeCompare(b.publishedAt ?? '') || a.taskId - b.taskId)
}

export function scoreSeries(records: GradeRecord[], trend: Book['trend']) {
  const averages = new Map(trend.map(row => [row.taskId, row.average]))
  return publishedRecords(records).flatMap(row => row.percent == null || row.status === 'EXEMPT' ? [] : [{
    id: row.taskId, title: row.taskTitle, date: row.publishedAt, counted: row.counted,
    score: row.percent, average: averages.get(row.taskId) ?? null,
  }])
}

export function markedQuestions(questions: QuestionMark[], onlyLost: boolean) {
  return questions.map((question, i) => ({ ...question, number: i + 1 }))
    .filter(q => !onlyLost || (q.score != null && q.score < q.maxScore))
}

export function answerText(q:QuestionMark) {
  if(q.questionType==='FILL' && q.answer?.startsWith('[')){
    try { const values=JSON.parse(q.answer)
      if(Array.isArray(values))return values.map((v,i)=>'第 '+(i+1)+' 空　'+(v||'未作答')).join('\n')
    } catch { /* Older single blanks can be literal brackets. */ }
  }
  return q.answer || '未作答'
}

import type { KnowledgeAssociations } from '../../../api/knowledge'
import type { MasteryMetric } from '../../../api/mastery'

// Fill opposite branches in pairs, including a partial last page.
const positions = [2, 5, 1, 6, 3, 4, 0, 7]
export const pageSize = positions.length

export function orderedPoints(nodes: MasteryMetric[]) {
  // Show measured points first. Keep the course order within each group.
  return [...nodes].sort((a,b) => Number(!a.stats.valid) - Number(!b.stats.valid))
}

export function branchesForPage(nodes: MasteryMetric[], page: number) {
  return positions.map((_, i) => nodes[page * pageSize + positions.indexOf(i)])
}

export function bloomFor(node?: MasteryMetric) {
  if (!node?.stats.valid || node.stats.average == null) return 0
  return Math.max(0, Math.min(1, node.stats.average / 100))
}

export function classLinks(data: KnowledgeAssociations, classId: number): KnowledgeAssociations {
  // The graph endpoint returns all classes taught by the teacher. Questions and
  // papers may also belong to the course itself and have no class ID.
  const shared = (item: KnowledgeAssociations['questions'][number]) =>
    item.classId == null || item.classId === classId
  return {
    resources: data.resources.filter(item => item.classId === classId),
    tasks: data.tasks.filter(item => item.classId === classId),
    questions: data.questions.filter(shared),
    papers: data.papers.filter(shared),
  }
}

export type Difficulty = 'EASY' | 'MEDIUM' | 'HARD'
export type RuleType = 'SINGLE' | 'MULTIPLE' | 'JUDGE' | 'FILL' | 'SHORT' | 'CODING'
export interface PaperRules {
  action: 'CHECK' | 'GENERATE' | 'REPLACE' | 'VALIDATE'
  totalScore: number
  types: Partial<Record<RuleType, { count: number; score: number }>>
  difficultyRatios: Record<Difficulty, number>
  catalogNodeIds?: number[]
  knowledgeNodeIds?: number[]
  requiredNodeIds?: number[]
  source?: 'PUBLIC' | 'PRIVATE' | 'ALL'
  excludedPaperIds?: number[]
  excludedQuestionIds?: number[]
  lockedQuestionIds?: number[]
  balance?: boolean
  preferLessUsed?: boolean
  seed?: number
  // REPLACE / VALIDATE or regenerate with locked rows kept at their original positions
  questions?: { id: number; questionScore: number }[]
  replaceId?: number
}
export interface GenerationSummary {
  questionCount: number
  totalScore: number
  typeCounts: Record<RuleType, number>
  typeScores: Record<RuleType, number>
  difficultyCounts: Record<Difficulty, number>
  chapterIds: number[]
  coveredNodeIds: number[]
  targetNodeIds: number[]
  missingNodeIds: number[]
  coverageRate: number | null // 0–100. Numerator only counts covered target IDs.
}
export interface GenerationResult {
  feasible: boolean
  reason: 'OK' | 'INVALID' | 'INSUFFICIENT' | 'CONFLICT' | 'LIMIT' | 'TIMEOUT'
  messages: string[]
  available: Record<RuleType, number>
  difficultyTargets: Record<Difficulty, number>
  seed: number
  questions: { id: number; questionScore: number }[]
  summary: GenerationSummary | null
}

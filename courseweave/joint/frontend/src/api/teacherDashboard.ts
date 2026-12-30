import request from './request'

export interface KpiCard {
  label: string
  value: string
  unit: string
  icon?: string
  submitted?: number
  expected?: number
}

export interface RecentTask {
  id:number
  className:string
  semester:string
  title: string
  status: string
  deadline: string
  submitted: number
  rate: number | null
  total?: number
}

export interface DashboardOverview {
  kpiCards: KpiCard[]
  recentTasks: RecentTask[]
  todoCount: number
  readyCount: number
}

export function getDashboardOverview(params?: {classId?: number; semester?: string}) {
  return request.get<any, { code: number; data: DashboardOverview }>('/api/teacher/dashboard/overview', ...(params ? [{params}] : []))
}

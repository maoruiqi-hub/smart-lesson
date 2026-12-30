import request from './request'

export interface FoundationOptions {
  schools: string[]
  colleges: string[]
  majors: string[]
  classNames: string[]
  teacherDepartments: string[]
}

export function getFoundationOptions() {
  return request.get<any, { code: number; data: FoundationOptions }>('/api/foundation/options')
}
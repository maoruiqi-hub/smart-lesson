import request from './request'

export interface LoginParams {
  username: string
  password: string
}

export interface SendVerificationCodeParams {
  email: string
  purpose: 'REGISTER' | 'RESET_PASSWORD' | 'UPDATE_EMAIL'
}
export interface ResetPasswordParams {
  email: string
  code: string
  password: string
  confirmPassword: string
}

export interface RegisterParams {
  userType: 'STUDENT' | 'TEACHER'
  school: string
  studentNo?: string
  teacherNo?: string
  email: string
  code: string
  password: string
  confirmPassword: string
  realName?: string
}

export interface UserInfo {
  id: number
  username: string
  realName: string
  userType: 'STUDENT' | 'TEACHER'
  email: string
  avatarUrl: string
  profile: Record<string, unknown>
}

export interface LoginData {
  token: string
  user: UserInfo
}

export function login(data: LoginParams) {
  return request.post<any, { code: number; data: LoginData }>('/api/auth/login', data)
}

export function register(data: RegisterParams) {
  return request.post<any, { code: number; data: LoginData }>('/api/auth/register', data)
}

export function sendVerificationCode(data: SendVerificationCodeParams) {
  return request.post<any, { code: number }>('/api/auth/verification-code', data)
}
export function resetPassword(data: ResetPasswordParams) {
  return request.post<any, { code: number }>('/api/auth/reset-password', data)
}

export function getMe() {
  return request.get<any, { code: number; data: UserInfo }>('/api/auth/me')
}

export function changePassword(data: { oldPassword: string; newPassword: string; confirmPassword: string }) {
  return request.put<any, { code: number }>('/api/auth/users/me/password', data)
}

export function updateProfile(data: {
  realName?: string
  email?: string
  emailCode?: string
  avatarUrl?: string
  school?: string
  department?: string
  title?: string
}) {
  return request.put<any, { code: number; data: UserInfo }>('/api/auth/users/me', data)
}

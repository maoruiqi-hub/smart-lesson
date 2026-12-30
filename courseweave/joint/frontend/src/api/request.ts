import axios from 'axios'
import type { AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { authState, expireSession, storedToken } from '../stores/authStorage'

declare module 'axios' {
  export interface AxiosRequestConfig {
    skipGlobalErrorMessage?: boolean
  }
}

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 30000,
})

request.interceptors.request.use(
  (config) => {
    const token = storedToken()
    if (token !== authState.token && config.url !== '/api/auth/login') {
      return Promise.reject(new Error('账号已切换，请重新进入页面'))
    }
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error),
)

request.interceptors.response.use(
  (response) => {
    if (response.config.responseType === 'blob') {
      return response
    }
    const data = response.data
    if (data.code !== 0 && data.code !== 200) {
      const config = response.config as AxiosRequestConfig
      if (data.code === 401 && config.url !== '/api/auth/login') {
        expireSession(config.headers?.Authorization)
      }
      if (!config.skipGlobalErrorMessage) {
        ElMessage.error(data.message || '请求失败')
      }
      return Promise.reject(new Error(data.message))
    }
    return data
  },
  (error) => {
    const config = error.config as AxiosRequestConfig | undefined
    const status = error.response?.status
    const message = error.response?.data?.message

    if (status === 401 && config?.url !== '/api/auth/login') {
      expireSession(config?.headers?.Authorization)
      return Promise.reject(error)
    }
    if (config?.skipGlobalErrorMessage) {
      return Promise.reject(error)
    }

    if (status === 400) {
      ElMessage.error(message || '参数错误')
    } else if (status === 403) {
      ElMessage.error(message || '无权限访问')
    } else if (status === 404) {
      ElMessage.error(message || '数据不存在')
    } else if (status === 500) {
      ElMessage.error(message || '服务器异常')
    } else if (status === 502) {
      ElMessage.error(message || '后端服务不可用，请确认后端已启动')
    } else if (!status) {
      ElMessage.error(message || '无法连接服务器，请检查网络或后端服务')
    } else {
      ElMessage.error(message || '网络错误')
    }

    return Promise.reject(error)
  },
)

export default request


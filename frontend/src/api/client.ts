import axios, { AxiosError } from 'axios'
import { clearAccessToken, getAccessToken } from '../auth/tokenStore'
import type { ApiEnvelope } from './types'

/** 后端 API 基地址，构建期由环境变量注入，同源默认 /api。 */
export const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL || '/api'

export interface ApiError {
  code: string
  message: string
  status?: number
  details?: Record<string, unknown> | null
  isNetworkError: boolean
}

const client = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

// 请求拦截器：受保护接口自动附带 Bearer accessToken。
client.interceptors.request.use((config) => {
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/** 将任意异常统一归一化为 ApiError，供页面按错误码分支展示。 */
export function toApiError(error: unknown): ApiError {
  if (axios.isAxiosError(error)) {
    const axiosErr = error as AxiosError
    if (axiosErr.response) {
      const data = axiosErr.response.data as Partial<ApiEnvelope<unknown>> | undefined
      return {
        code: (data?.code as string) ?? 'INTERNAL_ERROR',
        message: (data?.message as string) ?? '请求失败，请稍后再试',
        status: axiosErr.response.status,
        details: data?.details ?? null,
        isNetworkError: false,
      }
    }
    return {
      code: 'NETWORK_ERROR',
      message: '网络异常，请检查网络后重试',
      isNetworkError: true,
    }
  }
  return {
    code: 'UNKNOWN_ERROR',
    message: '请求失败，请稍后再试',
    isNetworkError: true,
  }
}

// 响应拦截器：统一处理 401 UNAUTHORIZED（令牌无效/过期/已拉黑）。
// 登录/找回密码等认证接口的 401（如 INVALID_CREDENTIALS）不在此触发全局跳转。
client.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const data = error.response?.data as Partial<ApiEnvelope<unknown>> | undefined
    const url = error.config?.url ?? ''
    if (error.response?.status === 401 && data?.code === 'UNAUTHORIZED' && !url.includes('/auth/refresh')) {
      clearAccessToken()
      if (window.location.pathname !== '/login') {
        const redirect = window.location.pathname + window.location.search
        window.location.assign(`/login?redirect=${encodeURIComponent(redirect)}`)
      }
    }
    return Promise.reject(error)
  },
)

export default client

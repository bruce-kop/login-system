import client from './client'
import type { ApiEnvelope, CaptchaData, LoginSuccessData, RegisterParams, User } from './types'

/** GET /api/auth/captcha — 获取图形验证码 */
export async function fetchCaptcha(): Promise<CaptchaData> {
  const res = await client.get<ApiEnvelope<CaptchaData>>('/auth/captcha')
  if (!res.data.data) {
    throw new Error(res.data.message || '获取验证码失败')
  }
  return res.data.data
}

export interface LoginParams {
  username: string
  password: string
  captchaId: string
  captchaCode: string
  rememberMe: boolean
}

/** POST /api/auth/login — 账号密码登录 */
export async function login(params: LoginParams): Promise<LoginSuccessData> {
  const res = await client.post<ApiEnvelope<LoginSuccessData>>('/auth/login', params)
  if (res.data.code !== 'OK' || !res.data.data) {
    throw new Error(res.data.message || '登录失败')
  }
  return res.data.data
}

/** POST /api/auth/register — 用户注册（成功不签发令牌、不自动登录，返回后端提示文案）。 */
export async function register(params: RegisterParams): Promise<string> {
  const res = await client.post<ApiEnvelope<null>>('/auth/register', params)
  if (res.data.code !== 'OK') {
    throw new Error(res.data.message || '注册失败')
  }
  return res.data.message
}

/** POST /api/auth/refresh — 通过 refresh_token Cookie 恢复会话 */
export async function refreshSession(): Promise<LoginSuccessData> {
  const res = await client.post<ApiEnvelope<LoginSuccessData>>('/auth/refresh')
  if (res.data.code !== 'OK' || !res.data.data) {
    throw new Error(res.data.message || '会话恢复失败')
  }
  return res.data.data
}

/** POST /api/auth/logout — 退出登录（尽力而为，后端恒返回 200） */
export async function logout(): Promise<void> {
  await client.post<ApiEnvelope<null>>('/auth/logout')
}

/** GET /api/auth/me — 当前用户信息（受保护） */
export async function fetchMe(): Promise<User> {
  const res = await client.get<ApiEnvelope<User>>('/auth/me')
  if (res.data.code !== 'OK' || !res.data.data) {
    throw new Error(res.data.message || '获取用户信息失败')
  }
  return res.data.data
}

/** POST /api/password/forgot — 发送找回密码验证码（防枚举，恒返回通用话术） */
export async function forgotPassword(username: string): Promise<string> {
  const res = await client.post<ApiEnvelope<null>>('/password/forgot', { username })
  return res.data.message
}

export interface ResetPasswordParams {
  username: string
  code: string
  newPassword: string
  confirmPassword: string
}

/** POST /api/password/reset — 重置密码 */
export async function resetPassword(params: ResetPasswordParams): Promise<string> {
  const res = await client.post<ApiEnvelope<null>>('/password/reset', params)
  return res.data.message
}

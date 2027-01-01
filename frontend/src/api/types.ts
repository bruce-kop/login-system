export interface User {
  username: string
  /** 注册用户不收集邮箱，此处为 null（见 docs/register/architecture-addendum.md §2.3）。 */
  email: string | null
}

export interface CaptchaData {
  captchaId: string
  /** base64 编码的 PNG（data:image/png;base64,...） */
  image: string
  expiresIn: number
}

export interface LoginSuccessData {
  accessToken: string
  tokenType: string
  expiresIn: number
  user: User
}

/** POST /api/auth/register 请求体（字段名定稿，见 docs/register/architecture-addendum.md §4.1）。 */
export interface RegisterParams {
  username: string
  password: string
  confirmPassword: string
  captchaId: string
  captchaCode: string
}

/** 统一响应信封（见 docs/architecture.md 第 5 章） */
export interface ApiEnvelope<T> {
  code: string
  message: string
  data: T | null
  details?: Record<string, unknown> | null
}

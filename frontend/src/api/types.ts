export interface User {
  username: string
  email: string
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

/** 统一响应信封（见 docs/architecture.md 第 5 章） */
export interface ApiEnvelope<T> {
  code: string
  message: string
  data: T | null
  details?: Record<string, unknown> | null
}

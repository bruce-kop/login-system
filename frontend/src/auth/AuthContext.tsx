import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import * as api from '../api/auth'
import type { LoginSuccessData, User } from '../api/types'
import { clearAccessToken, setAccessToken } from './tokenStore'

interface AuthContextValue {
  user: User | null
  isRestoring: boolean
  login: (params: api.LoginParams) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

/**
 * 应用启动时调用一次 /api/auth/refresh 尝试恢复会话（记住我）。
 * 用模块级 in-flight 标志去重，避免 React StrictMode 开发环境下
 * 并发触发多次 refresh 导致刷新令牌被一次性轮换后第二次请求被判重放。
 */
let refreshInFlight: Promise<LoginSuccessData> | null = null

function refreshOnce(): Promise<LoginSuccessData> {
  if (!refreshInFlight) {
    refreshInFlight = api.refreshSession().finally(() => {
      refreshInFlight = null
    })
  }
  return refreshInFlight
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [isRestoring, setIsRestoring] = useState(true)

  useEffect(() => {
    let cancelled = false
    async function restore() {
      try {
        const data = await refreshOnce()
        if (!cancelled) {
          setAccessToken(data.accessToken)
          setUser(data.user)
        }
      } catch {
        if (!cancelled) {
          clearAccessToken()
          setUser(null)
        }
      } finally {
        if (!cancelled) {
          setIsRestoring(false)
        }
      }
    }
    void restore()
    return () => {
      cancelled = true
    }
  }, [])

  const login = useCallback(async (params: api.LoginParams) => {
    const data = await api.login(params)
    setAccessToken(data.accessToken)
    setUser(data.user)
  }, [])

  const logout = useCallback(async () => {
    try {
      await api.logout()
    } finally {
      clearAccessToken()
      setUser(null)
    }
  }, [])

  const value = useMemo(
    () => ({ user, isRestoring, login, logout }),
    [user, isRestoring, login, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error('useAuth 必须在 AuthProvider 内使用')
  }
  return ctx
}

import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from './AuthContext'

/** 路由守卫：未登录跳转 /login?redirect=<当前路径>。 */
export default function RequireAuth({ children }: { children: ReactNode }) {
  const { user, isRestoring } = useAuth()
  const location = useLocation()

  if (isRestoring) {
    return (
      <div className="auth-loading" role="status">
        正在加载…
      </div>
    )
  }

  if (!user) {
    const redirect = location.pathname + location.search
    return <Navigate to={`/login?redirect=${encodeURIComponent(redirect)}`} replace />
  }

  return <>{children}</>
}

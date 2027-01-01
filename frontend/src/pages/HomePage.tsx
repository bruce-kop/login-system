import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { fetchMe } from '../api/auth'
import { toApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import type { User } from '../api/types'

export default function HomePage() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [me, setMe] = useState<User | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loggingOut, setLoggingOut] = useState(false)

  useEffect(() => {
    let cancelled = false
    fetchMe()
      .then((u) => {
        if (!cancelled) setMe(u)
      })
      .catch((err) => {
        if (!cancelled) setError(toApiError(err).message)
      })
    return () => {
      cancelled = true
    }
  }, [])

  const displayUser = me ?? user

  const handleLogout = async () => {
    if (loggingOut) return
    setLoggingOut(true)
    try {
      await logout()
    } finally {
      navigate('/login', { replace: true })
    }
  }

  return (
    <div className="home-page">
      <header className="home-header">
        <h1>登录页面系统</h1>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={handleLogout}
          disabled={loggingOut}
        >
          {loggingOut ? '退出中…' : '退出登录'}
        </button>
      </header>
      <main className="home-content">
        {displayUser ? (
          <>
            <h2>欢迎，{displayUser.username}</h2>
            {displayUser.email && <p className="home-email">邮箱：{displayUser.email}</p>}
            <p>这是首页占位内容，业务功能将在后续迭代中补充。</p>
          </>
        ) : (
          <p>正在加载用户信息…</p>
        )}
        {error && (
          <p className="alert alert-error" role="alert">
            {error}
          </p>
        )}
      </main>
    </div>
  )
}

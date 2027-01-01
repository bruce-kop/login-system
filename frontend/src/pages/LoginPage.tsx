import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import FormField from '../components/FormField'
import { fetchCaptcha } from '../api/auth'
import { toApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { safeRedirect } from '../utils/redirect'
import type { CaptchaData } from '../api/types'

function formatDuration(totalSeconds: number): string {
  const minutes = Math.floor(totalSeconds / 60)
  const seconds = totalSeconds % 60
  if (minutes > 0) return `${minutes} 分 ${seconds} 秒`
  return `${seconds} 秒`
}

export default function LoginPage() {
  const { login, user, isRestoring } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams] = useSearchParams()
  const redirect = safeRedirect(searchParams.get('redirect'))
  // 注册成功后经 navigate('/login', { state: { registered: true } }) 引导至此（AC-R06）。
  const registered = (location.state as { registered?: boolean } | null)?.registered === true

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [captchaCode, setCaptchaCode] = useState('')
  const [rememberMe, setRememberMe] = useState(false)

  const [captcha, setCaptcha] = useState<CaptchaData | null>(null)
  const [captchaLoading, setCaptchaLoading] = useState(false)

  const [submitting, setSubmitting] = useState(false)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [lockRemaining, setLockRemaining] = useState<number | null>(null)

  const loadCaptcha = useCallback(async () => {
    setCaptchaLoading(true)
    try {
      const data = await fetchCaptcha()
      setCaptcha(data)
    } catch (err) {
      setFormError(toApiError(err).message)
    } finally {
      setCaptchaLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadCaptcha()
  }, [loadCaptcha])

  // 已登录（会话恢复完成）直接进入回跳目标，避免已登录用户停留在登录页。
  useEffect(() => {
    if (!isRestoring && user) {
      navigate(redirect, { replace: true })
    }
  }, [isRestoring, user, redirect, navigate])

  // 锁定倒计时：剩余秒数递减到 0 后解锁。
  useEffect(() => {
    if (lockRemaining === null) return
    const timer = window.setInterval(() => {
      setLockRemaining((prev) => (prev !== null && prev <= 1 ? null : (prev ?? 1) - 1))
    }, 1000)
    return () => window.clearInterval(timer)
  }, [lockRemaining])

  const refreshCaptcha = useCallback(() => {
    setCaptchaCode('')
    void loadCaptcha()
  }, [loadCaptcha])

  const validate = (): boolean => {
    const errors: Record<string, string> = {}
    if (!username.trim()) errors.username = '请输入用户名'
    if (!password) errors.password = '请输入密码'
    if (!captchaCode.trim()) errors.captchaCode = '请输入验证码'
    setFieldErrors(errors)
    return Object.keys(errors).length === 0
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (submitting || lockRemaining !== null) return
    setFormError(null)
    if (!validate()) return
    if (!captcha) {
      setFormError('验证码尚未加载，请点击「换一张」重试')
      return
    }
    setSubmitting(true)
    try {
      await login({
        username: username.trim(),
        password,
        captchaId: captcha.captchaId,
        captchaCode: captchaCode.trim(),
        rememberMe,
      })
      navigate(redirect, { replace: true })
    } catch (err) {
      const apiErr = toApiError(err)
      if (apiErr.code === 'CAPTCHA_INVALID' || apiErr.code === 'CAPTCHA_EXPIRED') {
        setFormError(apiErr.message)
        setCaptchaCode('')
        void loadCaptcha()
      } else if (apiErr.code === 'ACCOUNT_LOCKED') {
        const secs =
          typeof apiErr.details?.lockRemainingSeconds === 'number' &&
          apiErr.details.lockRemainingSeconds > 0
            ? apiErr.details.lockRemainingSeconds
            : 900
        setLockRemaining(secs)
        setFormError(null)
        setCaptchaCode('')
        void loadCaptcha()
      } else {
        setFormError(apiErr.message)
      }
    } finally {
      setSubmitting(false)
    }
  }

  const locked = lockRemaining !== null

  return (
    <div className="auth-page">
      <main className="auth-card">
        <h1 className="auth-title">登录</h1>
        <p className="auth-subtitle">登录页面系统</p>

        {registered && (
          <div className="alert alert-info" role="status">
            注册成功，请登录
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate>
          <FormField
            id="username"
            label="用户名"
            type="text"
            autoComplete="username"
            placeholder="请输入用户名"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            error={fieldErrors.username}
          />
          <FormField
            id="password"
            label="密码"
            type="password"
            autoComplete="current-password"
            placeholder="请输入密码"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            error={fieldErrors.password}
          />

          <div className="form-field">
            <label htmlFor="captchaCode" className="form-label">
              验证码
            </label>
            <div className="captcha-row">
              <input
                id="captchaCode"
                className={`form-input${fieldErrors.captchaCode ? ' form-input-error' : ''}`}
                type="text"
                autoComplete="off"
                placeholder="请输入验证码"
                value={captchaCode}
                onChange={(e) => setCaptchaCode(e.target.value)}
                aria-invalid={fieldErrors.captchaCode ? true : undefined}
                aria-describedby={fieldErrors.captchaCode ? 'captchaCode-error' : undefined}
              />
              <button
                type="button"
                className="captcha-image-button"
                onClick={refreshCaptcha}
                disabled={captchaLoading}
                aria-label="换一张验证码"
                title="换一张"
              >
                {captcha ? (
                  <img src={captcha.image} alt="图形验证码" className="captcha-image" />
                ) : (
                  <span className="captcha-placeholder">
                    {captchaLoading ? '加载中…' : '加载验证码'}
                  </span>
                )}
              </button>
            </div>
            <div className="captcha-hint">
              <button type="button" className="link-button" onClick={refreshCaptcha}>
                换一张
              </button>
              {captcha && <span>（{captcha.expiresIn} 秒内有效，不区分大小写）</span>}
            </div>
            {fieldErrors.captchaCode && (
              <p id="captchaCode-error" className="form-error" role="alert">
                {fieldErrors.captchaCode}
              </p>
            )}
          </div>

          <label className="form-checkbox">
            <input
              type="checkbox"
              checked={rememberMe}
              onChange={(e) => setRememberMe(e.target.checked)}
            />
            <span>记住我（7 天内免登录）</span>
          </label>

          {formError && (
            <div className="alert alert-error" role="alert">
              {formError}
            </div>
          )}
          {locked && (
            <div className="alert alert-error" role="alert">
              账号已锁定，请 {lockRemaining > 0 ? formatDuration(lockRemaining) : '稍后'} 再试
            </div>
          )}

          <button
            type="submit"
            className="btn btn-primary"
            disabled={submitting || captchaLoading || locked}
          >
            {submitting ? '登录中…' : '登录'}
          </button>
        </form>

        <div className="auth-footer">
          <Link to="/forgot-password" className="link">
            忘记密码？
          </Link>
          <span className="auth-footer-divider">·</span>
          <Link to="/register" className="link">
            注册账号
          </Link>
        </div>
      </main>
    </div>
  )
}

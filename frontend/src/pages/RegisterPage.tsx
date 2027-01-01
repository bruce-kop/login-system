import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import FormField from '../components/FormField'
import { fetchCaptcha, register } from '../api/auth'
import { toApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { validateConfirmPassword, validatePassword, validateUsername } from '../utils/validation'
import type { CaptchaData } from '../api/types'

/**
 * 将后端 VALIDATION_ERROR 的 details.fieldErrors 归一化为 { 字段名: 提示 }。
 * 兼容「对象 map」与「[{field, message}] 数组」两种常见形态。
 */
function toFieldErrors(value: unknown): Record<string, string> {
  if (!value) return {}
  if (Array.isArray(value)) {
    const result: Record<string, string> = {}
    for (const item of value) {
      if (item && typeof item === 'object') {
        const field = (item as { field?: unknown }).field
        const message = (item as { message?: unknown }).message
        if (typeof field === 'string' && typeof message === 'string') {
          result[field] = message
        }
      }
    }
    return result
  }
  if (typeof value === 'object') {
    const result: Record<string, string> = {}
    for (const [key, v] of Object.entries(value as Record<string, unknown>)) {
      if (typeof v === 'string') result[key] = v
    }
    return result
  }
  return {}
}

export default function RegisterPage() {
  const { user, isRestoring } = useAuth()
  const navigate = useNavigate()

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [captchaCode, setCaptchaCode] = useState('')

  const [captcha, setCaptcha] = useState<CaptchaData | null>(null)
  const [captchaLoading, setCaptchaLoading] = useState(false)

  const [submitting, setSubmitting] = useState(false)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)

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

  // 已登录（会话恢复完成）引导至首页，避免重复注册（FR-R07 / AC-R01）。
  useEffect(() => {
    if (!isRestoring && user) {
      navigate('/', { replace: true })
    }
  }, [isRestoring, user, navigate])

  const refreshCaptcha = useCallback(() => {
    setCaptchaCode('')
    void loadCaptcha()
  }, [loadCaptcha])

  const validate = (): boolean => {
    const errors: Record<string, string> = {}
    const usernameError = validateUsername(username)
    if (usernameError) errors.username = usernameError
    if (!password) {
      errors.password = '请输入密码'
    } else {
      const passwordError = validatePassword(password)
      if (passwordError) errors.password = passwordError
    }
    const confirmError = validateConfirmPassword(password, confirmPassword)
    if (confirmError) errors.confirmPassword = confirmError
    if (!captchaCode.trim()) errors.captchaCode = '请输入验证码'
    setFieldErrors(errors)
    return Object.keys(errors).length === 0
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (submitting) return
    setFormError(null)
    if (!validate()) return
    if (!captcha) {
      setFormError('验证码尚未加载，请点击「换一张」重试')
      return
    }
    setSubmitting(true)
    try {
      await register({
        username: username.trim(),
        password,
        confirmPassword,
        captchaId: captcha.captchaId,
        captchaCode: captchaCode.trim(),
      })
      navigate('/login', { state: { registered: true }, replace: true })
    } catch (err) {
      const apiErr = toApiError(err)
      if (apiErr.code === 'VALIDATION_ERROR') {
        setFieldErrors(toFieldErrors(apiErr.details?.fieldErrors))
        setFormError(apiErr.message)
      } else if (apiErr.code === 'TOO_MANY_REQUESTS') {
        setFormError('请求过于频繁，请稍后再试')
      } else {
        // CAPTCHA_INVALID / CAPTCHA_EXPIRED / USERNAME_TAKEN / INTERNAL_ERROR / 网络异常等。
        setFormError(apiErr.message)
      }
      // 注册限流在校验验证码之前触发，此时验证码仍有效；其余错误路径后端均已执行
      // 一次性验证码校验（校验即删无论对错），自动刷新验证码以便重试。
      if (apiErr.code !== 'TOO_MANY_REQUESTS') {
        setCaptchaCode('')
        void loadCaptcha()
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="auth-page">
      <main className="auth-card">
        <h1 className="auth-title">注册</h1>
        <p className="auth-subtitle">创建新账号</p>

        <form onSubmit={handleSubmit} noValidate>
          <FormField
            id="username"
            label="用户名"
            type="text"
            autoComplete="username"
            placeholder="3–32 位字母、数字、下划线、点或连字符"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            error={fieldErrors.username}
          />
          <FormField
            id="password"
            label="密码"
            type="password"
            autoComplete="new-password"
            placeholder="8–64 位，含字母和数字"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            error={fieldErrors.password}
          />
          <FormField
            id="confirmPassword"
            label="确认密码"
            type="password"
            autoComplete="new-password"
            placeholder="再次输入密码"
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            error={fieldErrors.confirmPassword}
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

          {formError && (
            <div className="alert alert-error" role="alert">
              {formError}
            </div>
          )}

          <button
            type="submit"
            className="btn btn-primary"
            disabled={submitting || captchaLoading}
          >
            {submitting ? '注册中…' : '注册'}
          </button>
        </form>

        <div className="auth-footer">
          已有账号？
          <Link to="/login" className="link">
            返回登录
          </Link>
        </div>
      </main>
    </div>
  )
}

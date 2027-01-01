import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import FormField from '../components/FormField'
import { forgotPassword, resetPassword } from '../api/auth'
import { toApiError } from '../api/client'
import { validatePassword } from '../utils/validation'

type Step = 'request' | 'reset' | 'done'

export default function ForgotPasswordPage() {
  const [step, setStep] = useState<Step>('request')

  const [username, setUsername] = useState('')
  const [code, setCode] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')

  const [sending, setSending] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [info, setInfo] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})

  const handleSend = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (sending) return
    setError(null)
    setFieldErrors({})
    if (!username.trim()) {
      setFieldErrors({ username: '请输入用户名' })
      return
    }
    setSending(true)
    try {
      const message = await forgotPassword(username.trim())
      setInfo(message)
      setStep('reset')
    } catch (err) {
      const apiErr = toApiError(err)
      setError(apiErr.code === 'TOO_MANY_REQUESTS' ? '请求过于频繁，请稍后再试' : apiErr.message)
    } finally {
      setSending(false)
    }
  }

  const handleReset = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (submitting) return
    setError(null)
    const errors: Record<string, string> = {}
    if (!username.trim()) errors.username = '请输入用户名'
    if (!code.trim()) errors.code = '请输入邮箱验证码'
    const passwordError = validatePassword(newPassword)
    if (passwordError) errors.newPassword = passwordError
    if (newPassword !== confirmPassword) errors.confirmPassword = '两次输入的密码不一致'
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSubmitting(true)
    try {
      const message = await resetPassword({
        username: username.trim(),
        code: code.trim(),
        newPassword,
        confirmPassword,
      })
      setInfo(message)
      setStep('done')
    } catch (err) {
      const apiErr = toApiError(err)
      setError(apiErr.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="auth-page">
      <main className="auth-card">
        <h1 className="auth-title">找回密码</h1>
        <p className="auth-subtitle">通过邮箱验证码重置密码</p>

        {step === 'request' && (
          <form onSubmit={handleSend} noValidate>
            <FormField
              id="forgot-username"
              label="用户名"
              type="text"
              autoComplete="username"
              placeholder="请输入用户名"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              error={fieldErrors.username}
            />
            {error && (
              <div className="alert alert-error" role="alert">
                {error}
              </div>
            )}
            <button type="submit" className="btn btn-primary" disabled={sending}>
              {sending ? '发送中…' : '发送验证码'}
            </button>
          </form>
        )}

        {step === 'reset' && (
          <form onSubmit={handleReset} noValidate>
            {info && (
              <div className="alert alert-info" role="status">
                {info}
              </div>
            )}
            <p className="form-hint">账号：{username}</p>
            <FormField
              id="reset-code"
              label="邮箱验证码"
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              placeholder="请输入 6 位验证码"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              error={fieldErrors.code}
            />
            <FormField
              id="new-password"
              label="新密码"
              type="password"
              autoComplete="new-password"
              placeholder="8–64 位，含字母和数字"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              error={fieldErrors.newPassword}
            />
            <FormField
              id="confirm-password"
              label="确认新密码"
              type="password"
              autoComplete="new-password"
              placeholder="再次输入新密码"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              error={fieldErrors.confirmPassword}
            />
            {error && (
              <div className="alert alert-error" role="alert">
                {error}
              </div>
            )}
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? '提交中…' : '重置密码'}
            </button>
            <div className="auth-footer">
              <button
                type="button"
                className="link-button"
                onClick={() => {
                  setStep('request')
                  setCode('')
                  setNewPassword('')
                  setConfirmPassword('')
                  setError(null)
                  setFieldErrors({})
                }}
              >
                重新发送验证码
              </button>
            </div>
          </form>
        )}

        {step === 'done' && (
          <div>
            <div className="alert alert-info" role="status">
              {info || '密码已重置'}
            </div>
            <p>密码已重置成功，请使用新密码登录。</p>
            <Link to="/login" className="btn btn-primary btn-link">
              返回登录
            </Link>
          </div>
        )}

        <div className="auth-footer">
          <Link to="/login" className="link">
            返回登录
          </Link>
        </div>
      </main>
    </div>
  )
}

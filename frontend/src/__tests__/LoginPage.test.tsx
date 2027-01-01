import { beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import LoginPage from '../pages/LoginPage'
import { AuthProvider } from '../auth/AuthContext'
import * as authApi from '../api/auth'

vi.mock('../api/auth', () => ({
  fetchCaptcha: vi.fn(),
  login: vi.fn(),
  refreshSession: vi.fn().mockRejectedValue(new Error('no session')),
  logout: vi.fn(),
  fetchMe: vi.fn(),
  forgotPassword: vi.fn(),
  resetPassword: vi.fn(),
}))

const fetchCaptchaMock = vi.mocked(authApi.fetchCaptcha)
const loginMock = vi.mocked(authApi.login)

/** 构造一个 axios.isAxiosError() 判定为 true 的错误对象，用于测试错误码分支。 */
function apiError(code: string, message: string, status: number) {
  return {
    isAxiosError: true,
    response: {
      data: { code, message, data: null, details: null },
      status,
      statusText: '',
      headers: {},
      config: {},
    },
  }
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/login']}>
      <AuthProvider>
        <LoginPage />
      </AuthProvider>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  fetchCaptchaMock.mockResolvedValue({
    captchaId: 'captcha-1',
    image: 'data:image/png;base64,AAAA',
    expiresIn: 300,
  })
  loginMock.mockResolvedValue({
    accessToken: 'token-1',
    tokenType: 'Bearer',
    expiresIn: 900,
    user: { username: 'alice', email: 'alice@example.com' },
  })
})

describe('LoginPage', () => {
  it('渲染账号、密码、验证码与记住我表单元素', async () => {
    renderPage()
    expect(screen.getByLabelText(/用户名/)).toBeInTheDocument()
    expect(screen.getByLabelText(/密码/)).toBeInTheDocument()
    expect(screen.getByLabelText('验证码')).toBeInTheDocument()
    expect(screen.getByLabelText(/记住我/)).toBeInTheDocument()
    expect(await screen.findByAltText(/图形验证码/)).toBeInTheDocument()
    expect(fetchCaptchaMock).toHaveBeenCalledTimes(1)
  })

  it('空表单提交时提示必填错误且不调用登录接口', async () => {
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await userEvent.click(screen.getByRole('button', { name: '登录' }))
    expect(await screen.findByText('请输入用户名')).toBeInTheDocument()
    expect(screen.getByText('请输入密码')).toBeInTheDocument()
    expect(screen.getByText('请输入验证码')).toBeInTheDocument()
    expect(loginMock).not.toHaveBeenCalled()
  })

  it('校验通过后以正确参数调用登录接口', async () => {
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await userEvent.type(screen.getByLabelText(/用户名/), 'alice')
    await userEvent.type(screen.getByLabelText(/密码/), 'S3cret!Pass')
    await userEvent.type(screen.getByLabelText('验证码'), 'a3f9')
    await userEvent.click(screen.getByRole('button', { name: '登录' }))
    await waitFor(() => {
      expect(loginMock).toHaveBeenCalledWith({
        username: 'alice',
        password: 'S3cret!Pass',
        captchaId: 'captcha-1',
        captchaCode: 'a3f9',
        rememberMe: false,
      })
    })
  })

  it('登录失败展示后端返回的错误提示', async () => {
    loginMock.mockRejectedValueOnce(apiError('INVALID_CREDENTIALS', '用户名或密码错误', 401))
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await userEvent.type(screen.getByLabelText(/用户名/), 'alice')
    await userEvent.type(screen.getByLabelText(/密码/), 'wrong')
    await userEvent.type(screen.getByLabelText('验证码'), 'a3f9')
    await userEvent.click(screen.getByRole('button', { name: '登录' }))
    expect(await screen.findByText('用户名或密码错误')).toBeInTheDocument()
  })

  it('验证码错误时提示并自动刷新验证码', async () => {
    loginMock.mockRejectedValueOnce(apiError('CAPTCHA_INVALID', '验证码错误', 400))
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await userEvent.type(screen.getByLabelText(/用户名/), 'alice')
    await userEvent.type(screen.getByLabelText(/密码/), 'S3cret!Pass')
    await userEvent.type(screen.getByLabelText('验证码'), 'xxxx')
    await userEvent.click(screen.getByRole('button', { name: '登录' }))
    expect(await screen.findByText('验证码错误')).toBeInTheDocument()
    await waitFor(() => {
      expect(fetchCaptchaMock).toHaveBeenCalledTimes(2)
    })
  })
})

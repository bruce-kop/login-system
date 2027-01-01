import { beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import RegisterPage from '../pages/RegisterPage'
import { AuthProvider } from '../auth/AuthContext'
import * as authApi from '../api/auth'

vi.mock('../api/auth', () => ({
  fetchCaptcha: vi.fn(),
  register: vi.fn(),
  refreshSession: vi.fn().mockRejectedValue(new Error('no session')),
  login: vi.fn(),
  logout: vi.fn(),
  fetchMe: vi.fn(),
  forgotPassword: vi.fn(),
  resetPassword: vi.fn(),
}))

const fetchCaptchaMock = vi.mocked(authApi.fetchCaptcha)
const registerMock = vi.mocked(authApi.register)
const refreshSessionMock = vi.mocked(authApi.refreshSession)

/** 构造一个 axios.isAxiosError() 判定为 true 的错误对象，用于测试错误码分支。 */
function apiError(code: string, message: string, status: number, details?: Record<string, unknown>) {
  return {
    isAxiosError: true,
    response: {
      data: { code, message, data: null, details: details ?? null },
      status,
      statusText: '',
      headers: {},
      config: {},
    },
  }
}

function renderPage(initialEntry = '/register') {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <AuthProvider>
        <Routes>
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/login" element={<div>登录页占位</div>} />
          <Route path="/" element={<div>首页占位</div>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function fillValidForm() {
  await userEvent.type(screen.getByLabelText(/用户名/), 'alice')
  await userEvent.type(screen.getByLabelText('密码'), 'Secret123')
  await userEvent.type(screen.getByLabelText('确认密码'), 'Secret123')
  await userEvent.type(screen.getByLabelText('验证码'), 'a3f9')
}

beforeEach(() => {
  vi.clearAllMocks()
  refreshSessionMock.mockRejectedValue(new Error('no session'))
  fetchCaptchaMock.mockResolvedValue({
    captchaId: 'captcha-1',
    image: 'data:image/png;base64,AAAA',
    expiresIn: 300,
  })
  registerMock.mockResolvedValue('注册成功，请登录')
})

describe('RegisterPage', () => {
  it('渲染用户名、密码、确认密码、验证码与注册入口', async () => {
    renderPage()
    expect(screen.getByLabelText(/用户名/)).toBeInTheDocument()
    expect(screen.getByLabelText('密码')).toBeInTheDocument()
    expect(screen.getByLabelText('确认密码')).toBeInTheDocument()
    expect(screen.getByLabelText('验证码')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '注册' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '返回登录' })).toBeInTheDocument()
    expect(await screen.findByAltText(/图形验证码/)).toBeInTheDocument()
    expect(fetchCaptchaMock).toHaveBeenCalledTimes(1)
  })

  it('空表单提交提示必填错误且不调用注册接口', async () => {
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    expect(await screen.findByText('请输入用户名')).toBeInTheDocument()
    expect(screen.getByText('请输入密码')).toBeInTheDocument()
    expect(screen.getByText('请再次输入密码')).toBeInTheDocument()
    expect(screen.getByText('请输入验证码')).toBeInTheDocument()
    expect(registerMock).not.toHaveBeenCalled()
  })

  it('密码策略与确认密码不一致时给出明确提示', async () => {
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await userEvent.type(screen.getByLabelText(/用户名/), 'alice')
    await userEvent.type(screen.getByLabelText('密码'), 'short')
    await userEvent.type(screen.getByLabelText('确认密码'), 'different1')
    await userEvent.type(screen.getByLabelText('验证码'), 'a3f9')
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    expect(await screen.findByText('密码长度需为 8–64 位')).toBeInTheDocument()
    expect(screen.getByText('两次输入的密码不一致')).toBeInTheDocument()
    expect(registerMock).not.toHaveBeenCalled()
  })

  it('校验通过后以正确参数调用注册接口', async () => {
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await fillValidForm()
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    await waitFor(() => {
      expect(registerMock).toHaveBeenCalledWith({
        username: 'alice',
        password: 'Secret123',
        confirmPassword: 'Secret123',
        captchaId: 'captcha-1',
        captchaCode: 'a3f9',
      })
    })
  })

  it('注册成功跳转登录页', async () => {
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await fillValidForm()
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    expect(await screen.findByText('登录页占位')).toBeInTheDocument()
  })

  it('用户名已被使用时展示后端提示并刷新验证码', async () => {
    registerMock.mockRejectedValueOnce(apiError('USERNAME_TAKEN', '用户名已被使用', 409))
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await fillValidForm()
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    expect(await screen.findByText('用户名已被使用')).toBeInTheDocument()
    await waitFor(() => {
      expect(fetchCaptchaMock).toHaveBeenCalledTimes(2)
    })
  })

  it('验证码错误时提示并自动刷新验证码', async () => {
    registerMock.mockRejectedValueOnce(apiError('CAPTCHA_INVALID', '验证码错误', 400))
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await fillValidForm()
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    expect(await screen.findByText('验证码错误')).toBeInTheDocument()
    await waitFor(() => {
      expect(fetchCaptchaMock).toHaveBeenCalledTimes(2)
    })
  })

  it('字段级校验错误映射到对应字段', async () => {
    registerMock.mockRejectedValueOnce(
      apiError('VALIDATION_ERROR', '参数校验失败', 400, {
        fieldErrors: { confirmPassword: '两次输入的密码不一致' },
      }),
    )
    renderPage()
    await screen.findByAltText(/图形验证码/)
    await fillValidForm()
    await userEvent.click(screen.getByRole('button', { name: '注册' }))
    expect(await screen.findByText('参数校验失败')).toBeInTheDocument()
    expect(screen.getByText('两次输入的密码不一致')).toBeInTheDocument()
  })

  it('已登录用户访问注册页引导至首页', async () => {
    refreshSessionMock.mockResolvedValue({
      accessToken: 'token-1',
      tokenType: 'Bearer',
      expiresIn: 900,
      user: { username: 'alice', email: null },
    })
    renderPage()
    expect(await screen.findByText('首页占位')).toBeInTheDocument()
  })
})

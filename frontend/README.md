# 登录页面系统 — 前端

React 18 + TypeScript + Vite 实现的登录页面系统前端，与 `docs/architecture.md` 定稿的 API 契约严格对齐。

## 技术栈

- React 18 / TypeScript 5 / Vite 5
- React Router 6（路由守卫 + 回跳）
- Axios（请求层，统一信封与 401 处理）
- Vitest + Testing Library（基础组件/交互测试）

## 功能清单

- **登录页**（`/login`）：账号、密码、图形验证码、记住我、忘记密码、登录按钮。
  - 前端即时校验（必填） + 后端错误按错误码分支展示。
  - 提交中状态与防重复提交；密码全程掩码。
  - 验证码局部加载与「换一张」刷新；验证码错误/过期自动刷新。
  - 账号锁定倒计时提示（`ACCOUNT_LOCKED` → `lockRemainingSeconds`）。
  - 通用「用户名或密码错误」（`INVALID_CREDENTIALS`）防枚举语义。
  - 记住我：勾选后随登录请求携带 `rememberMe: true`（后端据此签发 refresh Cookie）。
  - 登录成功回跳 `redirect`（仅接受以 `/` 开头且非 `//` 的同源路径，否则回 `/`）。
- **注册页**（`/register`）：用户名、密码、确认密码、图形验证码、注册按钮、返回登录入口。
  - 前端即时校验：用户名 3–32 字符 `[a-zA-Z0-9_.-]`、密码 8–64 位含字母与数字、确认密码一致、验证码必填。
  - 提交中禁用按钮防重复提交；密码/确认密码全程掩码。
  - 错误按错误码分支：`VALIDATION_ERROR`（`details.fieldErrors` 定位字段）、`CAPTCHA_INVALID`/`CAPTCHA_EXPIRED`（自动刷新验证码）、`USERNAME_TAKEN`（用户名已被使用）、`TOO_MANY_REQUESTS`（限流）。
  - 注册成功不自动登录，跳转 `/login` 并提示「注册成功，请登录」；已登录访问注册页引导至首页。
  - 不收集邮箱（`User.email` 为 `string | null`），接口字段严格按 `docs/register/architecture-addendum.md` §4。
- **找回密码页**（`/forgot-password`）：用户名 → 发送邮箱验证码（通用话术防枚举）→ 输入验证码 + 新密码 + 确认密码 → 重置成功返回登录。
- **首页占位页**（`/`，受保护）：调用 `/api/auth/me` 展示当前用户名与邮箱、退出登录入口。
- **认证状态**：accessToken 仅存内存（模块变量，不落 localStorage/sessionStorage）；应用启动调 `/api/auth/refresh` 恢复会话（记住我）；路由守卫未登录跳 `/login?redirect=...`。
- **请求层**：Axios `baseURL` 取 `VITE_API_BASE_URL`（默认 `/api`）；请求拦截器附 Bearer；响应拦截器统一处理 `401 UNAUTHORIZED`。
- **响应式布局**：适配桌面与移动端；label 关联、键盘可操作、错误提示可读。

## 环境变量

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `VITE_API_BASE_URL` | `/api` | 后端 API 基地址（构建期变量，同源默认） |

该变量由运维统一维护的根目录 `.env.example` 提供；如需本地覆盖，可在 `frontend/.env` 中设置 `VITE_API_BASE_URL=...`（`.env` 已被 `.gitignore` 忽略）。

## 本地开发

```bash
# 需要 Node.js 18+（建议 20/22）
npm install
npm run dev          # 启动 Vite 开发服务器，/api 代理到 http://localhost:8080
```

打开 `http://localhost:5173`。

## 构建

```bash
npm run build        # 先 tsc --noEmit 类型检查，再 vite build 产出 dist/
```

构建产物为 `frontend/dist/`。

## 测试

```bash
npm test             # 运行 Vitest（组件/交互测试，jsdom 环境）
npm run test:watch   # 监听模式
```

## 目录结构

```
frontend/
├── index.html
├── vite.config.ts          # Vite 配置 + /api 开发代理 + Vitest 配置
├── tsconfig.json
├── .env.example
└── src/
    ├── main.tsx            # 入口
    ├── App.tsx             # 路由与 AuthProvider
    ├── index.css           # 全局样式（含响应式）
    ├── api/
    │   ├── client.ts       # Axios 实例、拦截器、toApiError
    │   ├── auth.ts         # 认证相关 API 封装
    │   └── types.ts        # 类型与统一信封
    ├── auth/
    │   ├── tokenStore.ts   # accessToken 内存存储
    │   ├── AuthContext.tsx # 登录态、会话恢复、退出
    │   └── RequireAuth.tsx # 路由守卫
    ├── components/
    │   └── FormField.tsx   # 带 label 与错误提示的输入字段
    ├── pages/
    │   ├── LoginPage.tsx
    │   ├── RegisterPage.tsx
    │   ├── ForgotPasswordPage.tsx
    │   └── HomePage.tsx
    ├── utils/
    │   ├── redirect.ts     # 回跳目标安全校验
    │   └── validation.ts   # 新密码策略校验
    ├── test/setup.ts       # 测试初始化
    └── __tests__/          # 测试
```

## 说明与约定

- 接口字段、状态码、错误码均以 `docs/architecture.md` 第 5 章为准，前端不新增字段。
- 注册增量（`/register`、`POST /api/auth/register`、`USERNAME_TAKEN`）以 `docs/register/architecture-addendum.md` 为契约；注册不收集邮箱、不签发令牌、不自动登录。
- 敏感信息（密码、验证码、令牌）不出现在 URL 查询参数、浏览器历史或日志中。
- refresh_token 由后端以 `HttpOnly + Secure + SameSite=Strict` Cookie 下发，前端不直接读写。
